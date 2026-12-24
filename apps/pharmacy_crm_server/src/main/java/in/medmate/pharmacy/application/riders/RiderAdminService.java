package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.riders.ports.DeliveredOrders;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderBankChange;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Copy;
import in.medmate.pharmacy.domain.riders.RiderRules.Decision;
import in.medmate.pharmacy.domain.riders.RiderRules.Page;
import in.medmate.pharmacy.domain.riders.RiderRules.Work;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Masked;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderAdminService {

  /**
   * @param bankChangedAt when the bank details on hold were typed, only in the list of those riders
   */
  public record Summary(
      UUID accountId,
      String phone,
      String name,
      String partnerType,
      String verificationStatus,
      Instant submittedAt,
      int completedOrders,
      Instant bankChangedAt) {}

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
      String upiId,
      BankChange bankChange) {}

  /**
   * New details that nobody has confirmed. The details beside it are then the ones in use.
   *
   * @param phone on file before the change, the only number to call
   * @param first true when there were no details before, so nothing can be paid yet
   * @param sameLook true when the new number is another one but looks like the old one here
   */
  public record BankChange(
      UUID id,
      Instant changedAt,
      String phone,
      boolean first,
      boolean sameLook,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId) {}

  public record FullNumber(String value) {}

  public record ReviewResult(
      UUID accountId, String verificationStatus, String reviewComment, boolean online) {}

  public record Bonus(int orderCount, String bonusRupees) {}

  public record Rates(String perOrderRupees, String perKmRupees, List<Bonus> dailyBonuses) {}

  /**
   * @param approvalId the new rates that wait for a second person, or null
   * @param mine true when the reader asked for them
   */
  public record StaffRates(
      String perOrderRupees,
      String perKmRupees,
      List<Bonus> dailyBonuses,
      UUID approvalId,
      boolean mine) {}

  private static final Comparator<Summary> ORDER =
      Comparator.comparingInt(Summary::completedOrders)
          .reversed()
          .thenComparing(Summary::submittedAt, Comparator.nullsLast(Comparator.reverseOrder()))
          .thenComparing(Summary::accountId);

  /** Waiting applications are oldest first. */
  private static final Comparator<Summary> WAITING =
      Comparator.comparing(Summary::submittedAt, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(Summary::accountId);

  /** The rider who waits longest for a call is first. */
  private static final Comparator<Summary> HELD =
      Comparator.comparing(Summary::bankChangedAt).thenComparing(Summary::accountId);

  private static final Target ALL_RATES = new Target("rider_rates", "all");

  private final AccountRepository accounts;
  private final RiderProfileRepository profiles;
  private final RiderDocumentRepository documents;
  private final RiderPhotoRepository photos;
  private final RiderLocationRepository locations;
  private final RiderRates rates;
  private final RiderBankChangeRepository changes;
  private final RiderBankHold hold;
  private final Approvals approvals;
  private final DocumentStore store;
  private final DeliveredOrders delivered;
  private final Notices notices;
  private final AppClock clock;
  private final HealthAccessLog access;
  private final StaffAudit audit;

  public RiderAdminService(
      AccountRepository accounts,
      RiderProfileRepository profiles,
      RiderDocumentRepository documents,
      RiderPhotoRepository photos,
      RiderLocationRepository locations,
      RiderRates rates,
      RiderBankChangeRepository changes,
      RiderBankHold hold,
      Approvals approvals,
      DocumentStore store,
      DeliveredOrders delivered,
      Notices notices,
      AppClock clock,
      HealthAccessLog access,
      StaffAudit audit) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.documents = documents;
    this.photos = photos;
    this.locations = locations;
    this.rates = rates;
    this.changes = changes;
    this.hold = hold;
    this.approvals = approvals;
    this.store = store;
    this.delivered = delivered;
    this.notices = notices;
    this.clock = clock;
    this.access = access;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public RiderPage list(String status, String page, String size) {
    Page query = RiderHttp.get(() -> RiderRules.page(page, size));
    String filter = RiderHttp.get(() -> RiderRules.listStatus(status));
    RiderHttp.staff(StaffRight.RIDER_BANK_READ);
    boolean held = RiderRules.BANK_HOLD.equals(filter);
    Map<UUID, Instant> onHold = new HashMap<>();
    if (held) {
      changes.onHold().forEach(row -> onHold.put(row.getAccountId(), row.getChangedAt()));
    }
    List<Summary> rows = new ArrayList<>();
    for (Account account : accounts.findByAccountTypeOrderByDisplayNameAscPhoneAsc("rider")) {
      RiderProfile profile = profiles.findById(account.getId()).orElse(null);
      String verification = profile == null ? "incomplete" : profile.getVerificationStatus();
      if (held) {
        // A rider who is not approved yet cannot be paid, so nobody has to call now.
        if (!"approved".equals(verification) || !onHold.containsKey(account.getId())) {
          continue;
        }
      } else if (filter != null && !filter.equals(verification)) {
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
              delivered.count(account.getId()),
              onHold.get(account.getId())));
    }
    rows.sort(held ? HELD : "pending".equals(filter) ? WAITING : ORDER);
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
    Principal actor = RiderHttp.staff(StaffRight.RIDER_BANK_READ);
    Account account = riderAccount(accountId);
    RiderProfile profile = profiles.findById(accountId).orElse(null);
    if (profile == null) {
      return blank(account);
    }
    return StaffRight.RIDERS_ACT.allows(actor)
        ? approval(account, profile)
        : bank(account, profile);
  }

  @Transactional
  public ReviewResult review(UUID accountId, JsonNode body) {
    Principal actor = RiderHttp.staff(StaffRight.RIDERS_ACT);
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
    String before = profile.getVerificationStatus();
    // An approved rider who is stopped reads a fixed sentence. The code and the note are ours.
    Reason stop =
        "approved".equals(before)
            ? Reasons.require(
                ReasonCodes.RIDER_STOP, RiderRules.text(body, "reasonCode"), decision.comment())
            : null;
    String told = stop == null ? decision.comment() : ReasonCodes.RIDER_STOPPED;
    profile.review(
        decision.reject() ? "rejected" : "approved",
        told,
        actor.accountId(),
        clock.instant(),
        decision.reject());
    audit.write(
        AuditEntry.of(decision.reject() ? "rider.reject" : "rider.approve", "rider", accountId)
            .change("status", before, profile.getVerificationStatus())
            .reason(stop == null ? null : stop.code(), decision.comment()));
    if (decision.reject()) {
      locations.deleteById(accountId);
    }
    Copy copy = RiderRules.notice(decision.reject(), told);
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

  // No transaction: the file store can be slow and must not hold a database connection.
  public RiderFile document(UUID accountId, String slot) {
    scans(accountId, slot);
    requireProfile(accountId);
    String parsed = RiderHttp.get(() -> RiderRules.slot(slot));
    RiderDocument row =
        documents
            .findByAccountIdAndSlot(accountId, parsed)
            .orElseThrow(() -> ApiException.notFound(RiderRules.DOCUMENT));
    RiderFile file = bytes(row.getObjectKey(), row.getContentType());
    access.viewed(HealthAccess.RIDER_DOCUMENT, accountId, accountId.toString(), parsed, null);
    return file;
  }

  public RiderFile photo(UUID accountId, UUID photoId) {
    scans(accountId, "photo " + photoId);
    requireProfile(accountId);
    RiderPhoto row =
        photos
            .findByIdAndAccountId(photoId, accountId)
            .orElseThrow(() -> ApiException.notFound(RiderRules.PHOTO));
    RiderFile file = bytes(row.getObjectKey(), row.getContentType());
    access.viewed(
        HealthAccess.RIDER_DOCUMENT, accountId, accountId.toString(), "photo " + photoId, null);
    return file;
  }

  /** One full number. Every other answer to staff holds the last characters only. */
  @Transactional
  public FullNumber number(UUID accountId, String field, String reasonRaw) {
    access.guard(
        HealthAccess.RIDER_NUMBER,
        accountId,
        accountId.toString(),
        HealthAccess.asked(field),
        () -> {
          Principal staff = RiderHttp.staff(StaffRight.RIDER_BANK_READ);
          if (RiderRules.identityField(field) && !StaffRight.RIDERS_ACT.allows(staff)) {
            throw ApiException.forbidden(RiderRules.STAFF_ACCESS);
          }
          return staff;
        });
    String reason = RiderHttp.viewReason(reasonRaw);
    riderAccount(accountId);
    RiderProfile profile =
        profiles.findById(accountId).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
    String value =
        switch (field == null ? "" : field) {
          case "accountNumber" -> inUse(profile).accountNumber();
          case "upiId" -> inUse(profile).upiId();
          case "newAccountNumber" -> fresh(accountId).map(RiderBank::accountNumber).orElse(null);
          case "newUpiId" -> fresh(accountId).map(RiderBank::upiId).orElse(null);
          case "aadhaarNumber" -> profile.getAadhaarNumber();
          case "panNumber" -> profile.getPanNumber();
          case "drivingLicenceNumber" -> profile.getDrivingLicenceNumber();
          case "registrationCertificateNumber" -> profile.getRegistrationCertificateNumber();
          default -> throw ApiException.badRequest("Field is not recognised.");
        };
    if (value == null) {
      throw ApiException.notFound("This number is not stored.");
    }
    access.viewed(HealthAccess.RIDER_NUMBER, accountId, accountId.toString(), field, reason);
    return new FullNumber(value);
  }

  private void scans(UUID accountId, String detail) {
    access.guard(
        HealthAccess.RIDER_DOCUMENT,
        accountId,
        accountId.toString(),
        detail,
        () -> RiderHttp.staff(StaffRight.RIDERS_ACT));
  }

  @Transactional(readOnly = true)
  public Rates riderRates() {
    rider();
    return rates.read();
  }

  @Transactional(readOnly = true)
  public StaffRates adminRates() {
    RiderHttp.staff(StaffRight.RIDER_RATES_READ);
    Rates now = rates.read();
    UUID waiting = approvals.waitingFor(RiderRates.TYPE, ALL_RATES).orElse(null);
    return new StaffRates(
        now.perOrderRupees(),
        now.perKmRupees(),
        now.dailyBonuses(),
        waiting,
        waiting != null && approvals.askedByMe(List.of(waiting)).contains(waiting));
  }

  /** Sends new rates to a second person. Nothing changes before the approval. */
  @Transactional
  public Receipt askForRates(JsonNode body) {
    RiderHttp.staff(StaffRight.RIDER_RATES_PREPARE);
    Work work = RiderHttp.get(() -> RiderRules.rates(body));
    if (RiderRates.of(work).equals(rates.read())) {
      throw ApiException.conflict("These are the present rates already.");
    }
    return approvals.ask(
        new Ask(RiderRates.TYPE, ALL_RATES, null, work, RiderRules.text(body, "reason")));
  }

  /** While a change waits, the details from before it. Otherwise all that the rider typed. */
  private RiderBank inUse(RiderProfile profile) {
    return hold.waiting(profile.getAccountId())
        .map(RiderBankChange::old)
        .orElseGet(
            () ->
                new RiderBank(
                    profile.getPayoutKind(),
                    profile.getAccountHolder(),
                    profile.getAccountNumber(),
                    profile.getIfsc(),
                    profile.getUpiId()));
  }

  private Optional<RiderBank> fresh(UUID accountId) {
    return hold.waiting(accountId).map(RiderBankChange::fresh);
  }

  private BankChange bankChange(UUID accountId) {
    return hold.waiting(accountId)
        .map(
            change -> {
              RiderBank bank = change.fresh();
              RiderBank old = change.old();
              return new BankChange(
                  change.getId(),
                  change.getChangedAt(),
                  change.getPhone(),
                  old == null,
                  old != null
                      && !bank.number().equals(old.number())
                      && masked(bank).equals(masked(old)),
                  bank.kind(),
                  bank.holder(),
                  Masked.tail(bank.accountNumber()),
                  bank.ifsc(),
                  Masked.upi(bank.upiId()));
            })
        .orElse(null);
  }

  private static String masked(RiderBank bank) {
    return RiderBank.BANK.equals(bank.kind())
        ? Masked.tail(bank.number())
        : Masked.upi(bank.number());
  }

  private Approval approval(Account account, RiderProfile profile) {
    RiderBank bank = inUse(profile);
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
        Masked.tail(profile.getDrivingLicenceNumber()),
        Masked.tail(profile.getRegistrationCertificateNumber()),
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
        bank.kind(),
        profile.isPayoutAccepted(),
        RiderRules.maskedAadhaar(profile.getAadhaarNumber()),
        Masked.tail(profile.getPanNumber()),
        bank.holder(),
        Masked.tail(bank.accountNumber()),
        bank.ifsc(),
        Masked.upi(bank.upiId()),
        bankChange(account.getId()));
  }

  /** Finance pays the rider, so it reads who the rider is and where the money goes. */
  private Approval bank(Account account, RiderProfile profile) {
    RiderBank bank = inUse(profile);
    return new Approval(
        account.getId(),
        account.getPhone(),
        null,
        profile.getName(),
        null,
        null,
        null,
        null,
        Map.of(),
        List.of(),
        profile.getVerificationStatus(),
        false,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        bank.kind(),
        profile.isPayoutAccepted(),
        null,
        null,
        bank.holder(),
        Masked.tail(bank.accountNumber()),
        bank.ifsc(),
        Masked.upi(bank.upiId()),
        bankChange(account.getId()));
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

  private static void rider() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.rider(actor, RiderRules.RIDER_ACCOUNT);
          return Boolean.TRUE;
        });
  }
}
