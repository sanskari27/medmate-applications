package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Input;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Named;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Fix;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderProfileService {

  public record Documents(
      boolean aadhaar,
      boolean pan,
      boolean drivingLicence,
      boolean registrationCertificate,
      boolean insurance) {}

  public record PhotoView(UUID id, double latitude, double longitude, String url) {}

  public record Profile(
      UUID accountId,
      String phone,
      String partnerType,
      String name,
      String whatsappNumber,
      String email,
      String aadhaarNumber,
      String panNumber,
      String drivingLicenceNumber,
      String registrationCertificateNumber,
      Documents documents,
      List<PhotoView> photos,
      String verificationStatus,
      boolean online,
      Instant submittedAt,
      Instant reviewedAt,
      String reviewComment,
      LocalDate dateOfBirth,
      String emergencyPhone,
      String referralCode,
      boolean policeConsent,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId,
      boolean payoutAccepted) {}

  public record Presence(boolean online, String verificationStatus) {}

  public record Ping(int nextPingSeconds) {}

  private final RiderProfileRepository profiles;
  private final RiderDocumentRepository documents;
  private final RiderPhotoRepository photos;
  private final RiderLocationRepository locations;
  private final AccountRepository accounts;
  private final DocumentStore store;
  private final UploadSwap swap;
  private final RiderProfileWrites writes;
  private final RiderBusy busy;
  private final AppClock clock;

  public RiderProfileService(
      RiderProfileRepository profiles,
      RiderDocumentRepository documents,
      RiderPhotoRepository photos,
      RiderLocationRepository locations,
      AccountRepository accounts,
      DocumentStore store,
      UploadSwap swap,
      RiderProfileWrites writes,
      RiderBusy busy,
      AppClock clock) {
    this.profiles = profiles;
    this.documents = documents;
    this.photos = photos;
    this.locations = locations;
    this.accounts = accounts;
    this.store = store;
    this.swap = swap;
    this.writes = writes;
    this.busy = busy;
    this.clock = clock;
  }

  @Transactional
  public Profile view() {
    return present(ensure(rider(RiderRules.RIDER_ACCESS)));
  }

  public Profile save(RiderForm form) {
    UUID accountId = rider(RiderRules.RIDER_ACCESS);
    ensure(accountId);
    Input input = input(form);
    swap.deletePrevious(RiderHttp.get(() -> writes.apply(accountId, input)));
    return present(profiles.findById(accountId).orElseThrow());
  }

  @Transactional
  public Presence presence(JsonNode body) {
    RiderProfile profile = ensure(rider(RiderRules.RIDER_ACCESS));
    boolean requested = RiderHttp.get(() -> RiderRules.presence(body));
    boolean online =
        RiderHttp.get(
            () ->
                RiderRules.online(
                    profile.getVerificationStatus(), busy.busy(profile.getAccountId()), requested));
    profile.setOnline(online);
    return new Presence(profile.isOnline(), profile.getVerificationStatus());
  }

  @Transactional
  public Ping locate(JsonNode body) {
    UUID accountId = rider(RiderRules.RIDER_ACCESS);
    RiderProfile profile = profiles.findById(accountId).orElse(null);
    if (profile == null || !"approved".equals(profile.getVerificationStatus())) {
      throw ApiException.forbidden(RiderRules.NOT_APPROVED);
    }
    if (!profile.isOnline()) {
      throw ApiException.conflict(RiderRules.GO_ONLINE);
    }
    Fix fix = RiderHttp.get(() -> RiderRules.location(body));
    Instant now = clock.instant();
    RiderLocation existing = locations.findById(accountId).orElse(null);
    RiderHttp.get(
        () -> {
          RiderRules.gap(existing == null ? null : existing.getRecordedAt(), now);
          return Boolean.TRUE;
        });
    if (existing == null) {
      locations.save(RiderLocation.open(accountId, fix, now));
    } else {
      existing.record(fix, now);
    }
    return new Ping(RiderRules.NEXT_PING_SECONDS);
  }

  @Transactional(readOnly = true)
  public RiderFile document(String slot) {
    UUID accountId = rider(RiderRules.RIDER_ACCESS);
    String parsed = RiderHttp.get(() -> RiderRules.slot(slot));
    RiderDocument row =
        documents
            .findByAccountIdAndSlot(accountId, parsed)
            .orElseThrow(() -> ApiException.notFound(RiderRules.DOCUMENT));
    return open(row.getObjectKey(), row.getContentType());
  }

  @Transactional(readOnly = true)
  public RiderFile photo(UUID photoId) {
    UUID accountId = rider(RiderRules.RIDER_ACCESS);
    RiderPhoto row =
        photos
            .findByIdAndAccountId(photoId, accountId)
            .orElseThrow(() -> ApiException.notFound(RiderRules.PHOTO));
    return open(row.getObjectKey(), row.getContentType());
  }

  private static Input input(RiderForm form) {
    Map<String, Named> documents = new LinkedHashMap<>();
    if (form.documents() != null) {
      for (Map.Entry<String, RiderForm.Named> entry : form.documents().entrySet()) {
        documents.put(
            entry.getKey(), new Named(entry.getValue().fileName(), entry.getValue().body()));
      }
    }
    List<Named> photos = new ArrayList<>();
    if (form.photos() != null) {
      for (RiderForm.Named photo : form.photos()) {
        photos.add(photo == null ? null : new Named(photo.fileName(), photo.body()));
      }
    }
    return new Input(form.text(), documents, photos, form.latitudes(), form.longitudes());
  }

  private RiderFile open(String objectKey, String contentType) {
    byte[] body =
        store.get(objectKey).orElseThrow(() -> ApiException.notFound(RiderRules.DOCUMENT));
    return new RiderFile(body, contentType);
  }

  private Profile present(RiderProfile profile) {
    Account account = accounts.findById(profile.getAccountId()).orElse(null);
    List<RiderDocument> rows = documents.findByAccountId(profile.getAccountId());
    List<PhotoView> shots = new ArrayList<>();
    for (RiderPhoto photo :
        photos.findByAccountIdOrderByCreatedAtAscIdAsc(profile.getAccountId())) {
      shots.add(
          new PhotoView(
              photo.getId(),
              photo.getLatitude(),
              photo.getLongitude(),
              "/api/v1/rider/photos/" + photo.getId()));
    }
    return new Profile(
        profile.getAccountId(),
        account == null ? null : account.getPhone(),
        profile.getPartnerType(),
        profile.getName(),
        profile.getWhatsappNumber(),
        profile.getEmail(),
        profile.getAadhaarNumber(),
        profile.getPanNumber(),
        profile.getDrivingLicenceNumber(),
        profile.getRegistrationCertificateNumber(),
        new Documents(
            has(rows, "aadhaar"),
            has(rows, "pan"),
            has(rows, "driving_licence"),
            has(rows, "registration_certificate"),
            has(rows, "insurance")),
        shots,
        profile.getVerificationStatus(),
        profile.isOnline(),
        profile.getSubmittedAt(),
        profile.getReviewedAt(),
        profile.getReviewComment(),
        profile.getDateOfBirth(),
        profile.getEmergencyPhone(),
        profile.getReferralCode(),
        profile.isPoliceConsent(),
        profile.getPayoutKind(),
        profile.getAccountHolder(),
        profile.getAccountNumber(),
        profile.getIfsc(),
        profile.getUpiId(),
        profile.isPayoutAccepted());
  }

  private RiderProfile ensure(UUID accountId) {
    return profiles
        .findById(accountId)
        .orElseGet(
            () -> {
              try {
                return profiles.saveAndFlush(RiderProfile.open(accountId, clock.instant()));
              } catch (DataIntegrityViolationException ex) {
                return profiles.findById(accountId).orElseThrow(() -> ex);
              }
            });
  }

  private static boolean has(List<RiderDocument> rows, String slot) {
    for (RiderDocument row : rows) {
      if (slot.equals(row.getSlot())) {
        return true;
      }
    }
    return false;
  }

  private static UUID rider(String denied) {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.rider(actor, denied);
          return Boolean.TRUE;
        });
    return actor.accountId();
  }
}
