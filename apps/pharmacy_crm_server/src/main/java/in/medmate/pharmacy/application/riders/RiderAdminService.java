package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.riders.ports.DeliveredOrders;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.riders.RiderBonusStage;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Copy;
import in.medmate.pharmacy.domain.riders.RiderRules.Decision;
import in.medmate.pharmacy.domain.riders.RiderRules.Page;
import in.medmate.pharmacy.domain.riders.RiderRules.Work;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderBonusStageRepository;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderAdminService {

  public record Summary(
      UUID accountId,
      String phone,
      String name,
      String partnerType,
      String verificationStatus,
      Instant submittedAt,
      int completedOrders) {}

  public record RiderPage(List<Summary> riders, int page, int size, long total) {}

  public record PhotoLink(UUID id, double latitude, double longitude, String url) {}

  public record Approval(
      UUID accountId,
      String phone,
      String partnerType,
      String name,
      String whatsappNumber,
      String email,
      String drivingLicenceNumber,
      String registrationCertificateNumber,
      Map<String, String> documents,
      List<PhotoLink> photos,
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
      boolean payoutAccepted,
      String aadhaarNumber,
      String panNumber,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId) {}

  public record ReviewResult(
      UUID accountId, String verificationStatus, String reviewComment, boolean online) {}

  public record Bonus(int orderCount, String bonusRupees) {}

  public record Rates(String perOrderRupees, String perKmRupees, List<Bonus> dailyBonuses) {}

  private static final Comparator<Summary> ORDER =
      Comparator.comparingInt(Summary::completedOrders)
          .reversed()
          .thenComparing(Summary::submittedAt, Comparator.nullsLast(Comparator.reverseOrder()))
          .thenComparing(Summary::accountId);

  private final AccountRepository accounts;
  private final RiderProfileRepository profiles;
  private final RiderDocumentRepository documents;
  private final RiderPhotoRepository photos;
  private final RiderLocationRepository locations;
  private final RiderWorkRatesRepository rates;
  private final RiderBonusStageRepository stages;
  private final DocumentStore store;
  private final DeliveredOrders delivered;
  private final Notices notices;
  private final AppClock clock;

  public RiderAdminService(
      AccountRepository accounts,
      RiderProfileRepository profiles,
      RiderDocumentRepository documents,
      RiderPhotoRepository photos,
      RiderLocationRepository locations,
      RiderWorkRatesRepository rates,
      RiderBonusStageRepository stages,
      DocumentStore store,
      DeliveredOrders delivered,
      Notices notices,
      AppClock clock) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.documents = documents;
    this.photos = photos;
    this.locations = locations;
    this.rates = rates;
    this.stages = stages;
    this.store = store;
    this.delivered = delivered;
    this.notices = notices;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public RiderPage list(String status, String page, String size) {
    Page query = RiderHttp.get(() -> RiderRules.page(page, size));
    String filter = RiderHttp.get(() -> RiderRules.listStatus(status));
    compliance();
    List<Summary> rows = new ArrayList<>();
    for (Account account : accounts.findByAccountTypeOrderByDisplayNameAscPhoneAsc("rider")) {
      RiderProfile profile = profiles.findById(account.getId()).orElse(null);
      String verification = profile == null ? "incomplete" : profile.getVerificationStatus();
      if (filter != null && !filter.equals(verification)) {
        continue;
      }
      rows.add(
          new Summary(
              account.getId(),
              account.getPhone(),
              profile == null ? null : profile.getName(),
              profile == null ? null : profile.getPartnerType(),
              verification,
              profile == null ? null : profile.getSubmittedAt(),
              delivered.count(account.getId())));
    }
    rows.sort(ORDER);
    int from = (query.page() - 1) * query.size();
    if (from >= rows.size()) {
      return new RiderPage(List.of(), query.page(), query.size(), rows.size());
    }
    return new RiderPage(
        List.copyOf(rows.subList(from, Math.min(from + query.size(), rows.size()))),
        query.page(),
        query.size(),
        rows.size());
  }

  @Transactional(readOnly = true)
  public Approval detail(UUID accountId) {
    compliance();
    Account account = riderAccount(accountId);
    RiderProfile profile = profiles.findById(accountId).orElse(null);
    if (profile == null) {
      return blank(account);
    }
    return approval(account, profile);
  }

  @Transactional
  public ReviewResult review(UUID accountId, JsonNode body) {
    Principal actor = compliance();
    RiderProfile profile =
        profiles.lock(accountId).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
    if (!"rider".equals(accountType(accountId))) {
      throw ApiException.notFound(RiderRules.NOT_FOUND);
    }
    Decision decision =
        RiderHttp.get(
            () ->
                RiderRules.review(
                    profile.getVerificationStatus(),
                    RiderRules.text(body, "decision"),
                    RiderRules.text(body, "comment")));
    profile.review(
        decision.reject() ? "rejected" : "approved",
        decision.comment(),
        actor.accountId(),
        clock.instant(),
        decision.reject());
    if (decision.reject()) {
      locations.deleteById(accountId);
    }
    Copy copy = RiderRules.notice(decision.reject(), decision.comment());
    notices.send(
        new Notice(
            accountId,
            Audience.RIDER,
            "rider_verification",
            copy.title(),
            copy.body(),
            accountId.toString()));
    return new ReviewResult(
        accountId, profile.getVerificationStatus(), profile.getReviewComment(), profile.isOnline());
  }

  @Transactional(readOnly = true)
  public RiderFile document(UUID accountId, String slot) {
    compliance();
    requireProfile(accountId);
    String parsed = RiderHttp.get(() -> RiderRules.slot(slot));
    RiderDocument row =
        documents
            .findByAccountIdAndSlot(accountId, parsed)
            .orElseThrow(() -> ApiException.notFound(RiderRules.DOCUMENT));
    return bytes(row.getObjectKey(), row.getContentType());
  }

  @Transactional(readOnly = true)
  public RiderFile photo(UUID accountId, UUID photoId) {
    compliance();
    requireProfile(accountId);
    RiderPhoto row =
        photos
            .findByIdAndAccountId(photoId, accountId)
            .orElseThrow(() -> ApiException.notFound(RiderRules.PHOTO));
    return bytes(row.getObjectKey(), row.getContentType());
  }

  @Transactional(readOnly = true)
  public Rates riderRates() {
    rider();
    return readRates();
  }

  @Transactional(readOnly = true)
  public Rates adminRates() {
    compliance();
    return readRates();
  }

  @Transactional
  public Rates saveRates(JsonNode body) {
    compliance();
    Work work = RiderHttp.get(() -> RiderRules.rates(body));
    RiderWorkRates row =
        rates.findById((short) 1).orElseGet(() -> rates.save(RiderWorkRates.open(clock.instant())));
    row.replace(work.perOrderRupees(), work.perKmRupees(), clock.instant());
    rates.save(row);
    stages.deleteAllInBatch();
    for (RiderRules.Stage stage : work.dailyBonuses()) {
      stages.save(RiderBonusStage.create(stage.orderCount(), stage.bonusRupees()));
    }
    return readRates();
  }

  private Rates readRates() {
    RiderWorkRates row = rates.findById((short) 1).orElse(null);
    List<Bonus> bonuses = new ArrayList<>();
    for (RiderBonusStage stage : stages.findAllByOrderByOrderCountAsc()) {
      bonuses.add(new Bonus(stage.getOrderCount(), RiderRules.rupees(stage.getBonusRupees())));
    }
    if (row == null) {
      return new Rates(null, null, bonuses);
    }
    return new Rates(money(row.getPerOrderRupees()), money(row.getPerKmRupees()), bonuses);
  }

  private Approval approval(Account account, RiderProfile profile) {
    Map<String, String> links = new LinkedHashMap<>();
    for (RiderDocument document : documents.findByAccountId(account.getId())) {
      links.put(
          document.getSlot(),
          "/api/v1/admin/riders/" + account.getId() + "/documents/" + document.getSlot());
    }
    List<PhotoLink> shots = new ArrayList<>();
    for (RiderPhoto photo : photos.findByAccountIdOrderByCreatedAtAscIdAsc(account.getId())) {
      shots.add(
          new PhotoLink(
              photo.getId(),
              photo.getLatitude(),
              photo.getLongitude(),
              "/api/v1/admin/riders/" + account.getId() + "/photos/" + photo.getId()));
    }
    return new Approval(
        account.getId(),
        account.getPhone(),
        profile.getPartnerType(),
        profile.getName(),
        profile.getWhatsappNumber(),
        profile.getEmail(),
        profile.getDrivingLicenceNumber(),
        profile.getRegistrationCertificateNumber(),
        links,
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
        profile.isPayoutAccepted(),
        RiderRules.maskedAadhaar(profile.getAadhaarNumber()),
        profile.getPanNumber(),
        profile.getAccountHolder(),
        profile.getAccountNumber(),
        profile.getIfsc(),
        profile.getUpiId());
  }

  private static Approval blank(Account account) {
    return new Approval(
        account.getId(),
        account.getPhone(),
        null,
        null,
        null,
        null,
        null,
        null,
        Map.of(),
        List.of(),
        "incomplete",
        false,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        null,
        false,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private void requireProfile(UUID accountId) {
    riderAccount(accountId);
    if (profiles.findById(accountId).isEmpty()) {
      throw ApiException.notFound(RiderRules.NOT_FOUND);
    }
  }

  private Account riderAccount(UUID accountId) {
    Account account =
        accounts.findById(accountId).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
    if (!"rider".equals(account.getAccountType())) {
      throw ApiException.notFound(RiderRules.NOT_FOUND);
    }
    return account;
  }

  private String accountType(UUID accountId) {
    return accounts
        .findById(accountId)
        .map(Account::getAccountType)
        .orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
  }

  private RiderFile bytes(String objectKey, String contentType) {
    byte[] body =
        store.get(objectKey).orElseThrow(() -> ApiException.notFound(RiderRules.DOCUMENT));
    return new RiderFile(body, contentType);
  }

  private static String money(Integer rupees) {
    if (rupees == null) {
      return null;
    }
    return RiderRules.rupees(rupees);
  }

  private static void rider() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.rider(actor, RiderRules.RIDER_ACCOUNT);
          return Boolean.TRUE;
        });
  }

  private static Principal compliance() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.compliance(actor);
          return Boolean.TRUE;
        });
    return actor;
  }
}
