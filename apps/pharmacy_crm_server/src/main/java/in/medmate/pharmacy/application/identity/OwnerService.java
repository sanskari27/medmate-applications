package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.AccountViews.DocumentLink;
import in.medmate.pharmacy.application.identity.AccountViews.ExtraView;
import in.medmate.pharmacy.application.payouts.PayoutHolds;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.OwnerRules;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyBlockRequest;
import in.medmate.pharmacy.domain.identity.ReviewDecision;
import in.medmate.pharmacy.domain.identity.ReviewRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyBlockRequestRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.ReviewDecisionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Masked;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OwnerService {

  public record Summary(
      UUID pharmacyId,
      String name,
      String phone,
      String status,
      String blockState,
      String city,
      Instant createdAt) {}

  public record Page(List<Summary> owners, int page, int size, long total) {}

  public record ReviewItem(
      String stage, String decision, String comment, String actor, Instant at) {}

  /**
   * The code is null in a request from before the reason codes, the reason when nobody typed one.
   */
  public record BlockItem(
      UUID id,
      String reasonCode,
      String reasonLabel,
      String reason,
      String status,
      String requestedBy,
      Instant requestedAt,
      String decidedBy,
      Instant decidedAt) {}

  public record FullNumber(String value) {}

  public record OpenRequest(
      UUID id, String reasonCode, String reasonLabel, String reason, Instant requestedAt) {}

  public record Detail(
      UUID pharmacyId,
      String status,
      AccountViews.Rejection rejection,
      String phone,
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String pharmacyType,
      String gstin,
      String pan,
      String drugLicenceNo,
      String fssaiNo,
      String tradeLicenceNo,
      Boolean enableTds,
      Boolean enableTcs,
      String pharmacistName,
      String invoicePrefix,
      String terms,
      boolean acceptOnlineOrders,
      boolean selfOrderKiosk,
      boolean eInvoicing,
      boolean looseSelling,
      boolean lowStockAlerts,
      Instant submittedAt,
      Instant createdAt,
      List<ExtraView> extraDetails,
      List<ReviewItem> reviews,
      List<BlockItem> blockHistory,
      List<DocumentLink> documents,
      String blockState,
      OpenRequest request) {}

  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final PharmacyBlockRequestRepository blocks;
  private final ReviewDecisionRepository reviews;
  private final PharmacyDocumentRepository documents;
  private final AccountViews views;
  private final HealthAccessLog access;
  private final AppClock clock;
  private final StaffAudit audit;
  private final PayoutHolds payouts;

  public OwnerService(
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      PharmacyBlockRequestRepository blocks,
      ReviewDecisionRepository reviews,
      PharmacyDocumentRepository documents,
      AccountViews views,
      HealthAccessLog access,
      AppClock clock,
      StaffAudit audit,
      PayoutHolds payouts) {
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.blocks = blocks;
    this.reviews = reviews;
    this.documents = documents;
    this.views = views;
    this.access = access;
    this.clock = clock;
    this.audit = audit;
    this.payouts = payouts;
  }

  @Transactional(readOnly = true)
  public Page list(
      Principal principal,
      String pageRaw,
      String sizeRaw,
      String q,
      String status,
      String block,
      String sort) {
    if (!StaffRight.PHARMACIES_READ.allows(principal)) {
      throw ApiException.forbidden("Pharmacy owners are not available");
    }
    PageRules.Page window = page(pageRaw, sizeRaw);
    OwnerRules.Query query;
    try {
      query = OwnerRules.query(q, status, block, sort);
    } catch (OwnerRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
    PageRequest request = PageRequest.of(window.page() - 1, window.size());
    var result =
        "newest".equals(query.sort())
            ? pharmacies.ownersByNewest(
                query.text(), query.phone(), query.status(), query.block(), request)
            : pharmacies.ownersByName(
                query.text(), query.phone(), query.status(), query.block(), request);
    return new Page(
        summaries(result.getContent()), window.page(), window.size(), result.getTotalElements());
  }

  @Transactional(readOnly = true)
  public Detail detail(Principal principal, UUID pharmacyId) {
    if (!StaffRight.PHARMACIES_READ.allows(principal)) {
      throw ApiException.forbidden("Pharmacy owners are not available");
    }
    return detail(principal, load(pharmacyId));
  }

  @Transactional
  public Detail requestBlock(Principal principal, UUID pharmacyId, String code, String note) {
    if (StaffRight.PHARMACY_LOCK_ACT.allows(principal)) {
      throw ApiException.forbidden("Platform admin decides a block directly.");
    }
    if (!StaffRight.PHARMACY_LOCK_PREPARE.allows(principal)) {
      throw ApiException.forbidden("A block request is not allowed");
    }
    Reason reason = Reasons.require(ReasonCodes.PHARMACY_STOP, code, note);
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = locked(pharmacy);
    if (owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is already blocked.");
    }
    if (blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")) {
      throw ApiException.conflict("A block request is already open.");
    }
    try {
      blocks.saveAndFlush(
          new PharmacyBlockRequest(
              UUID.randomUUID(),
              pharmacyId,
              reason.code(),
              reason.note(),
              principal.accountId(),
              clock.instant()));
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A block request is already open.");
    }
    audit.write(
        AuditEntry.of("pharmacy.lock_request", "pharmacy", pharmacyId)
            .change("lockRequest", null, "open")
            .reason(reason.code(), reason.note()));
    return detail(principal, pharmacy);
  }

  @Transactional
  public Detail decide(Principal principal, UUID pharmacyId, UUID requestId, String decisionRaw) {
    if (!StaffRight.PHARMACY_LOCK_ACT.allows(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    String decision = ReviewRules.decision(decisionRaw);
    if (decision == null) {
      throw ApiException.badRequest("Decision is required");
    }
    payouts.lock(pharmacyId);
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = locked(pharmacy);
    PharmacyBlockRequest request =
        blocks
            .findById(requestId)
            .orElseThrow(() -> ApiException.notFound("Block request was not found"));
    if (!pharmacyId.equals(request.getPharmacyId())) {
      throw ApiException.notFound("Block request was not found");
    }
    if (!"open".equals(request.getStatus())) {
      throw ApiException.conflict("This block request is not open.");
    }
    request.decide(decision, principal.accountId(), clock.instant());
    blocks.save(request);
    if ("approve".equals(decision)) {
      owner.setDisabled(true);
      accounts.save(owner);
      payouts.locked(pharmacyId, principal);
      audit.write(
          AuditEntry.of("pharmacy.lock", "pharmacy", pharmacyId)
              .change("locked", false, true)
              .reason(request.getReasonCode(), request.getReason())
              .approval(requestId));
    } else {
      audit.write(
          AuditEntry.of("approval.reject", "pharmacy", pharmacyId)
              .change("lockRequest", "open", "rejected")
              .approval(requestId));
    }
    return detail(principal, pharmacy);
  }

  @Transactional
  public Detail block(Principal principal, UUID pharmacyId, String code, String note) {
    if (!StaffRight.PHARMACY_LOCK_ACT.allows(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    Reason reason = Reasons.require(ReasonCodes.PHARMACY_STOP, code, note);
    payouts.lock(pharmacyId);
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = locked(pharmacy);
    if (owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is already blocked.");
    }
    if (blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")) {
      throw ApiException.conflict("A block request is already open.");
    }
    owner.setDisabled(true);
    accounts.save(owner);
    payouts.locked(pharmacyId, principal);
    audit.write(
        AuditEntry.of("pharmacy.lock", "pharmacy", pharmacyId)
            .change("locked", false, true)
            .reason(reason.code(), reason.note()));
    return detail(principal, pharmacy);
  }

  @Transactional
  public Detail unblock(Principal principal, UUID pharmacyId, String reasonRaw) {
    if (!StaffRight.PHARMACY_LOCK_ACT.allows(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    String reason = reason(reasonRaw);
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = locked(pharmacy);
    if (!owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is not blocked.");
    }
    owner.setDisabled(false);
    accounts.save(owner);
    audit.write(
        AuditEntry.of("pharmacy.unlock", "pharmacy", pharmacyId)
            .change("locked", true, false)
            .reason(reason));
    return detail(principal, pharmacy);
  }

  /** One full number. Every other answer to staff holds the last characters only. */
  @Transactional
  public FullNumber number(Principal principal, UUID pharmacyId, String field, String reasonRaw) {
    access.guard(
        HealthAccess.PHARMACY_NUMBER,
        null,
        pharmacyId.toString(),
        HealthAccess.asked(field),
        () -> {
          if (!StaffRight.PHARMACY_TAX_READ.allows(principal)) {
            throw ApiException.forbidden("Pharmacy tax numbers are not available");
          }
          return principal;
        });
    String reason = viewReason(reasonRaw);
    Pharmacy pharmacy = load(pharmacyId);
    String value =
        switch (field == null ? "" : field) {
          case "gstin" -> pharmacy.getGstin();
          case "pan" -> pharmacy.getPan();
          case "drugLicenceNo" -> pharmacy.getDrugLicenceNo();
          case "fssaiNo" -> pharmacy.getFssaiNo();
          case "tradeLicenceNo" -> pharmacy.getTradeLicenceNo();
          default -> throw ApiException.badRequest("Field is not recognised.");
        };
    if (value == null) {
      throw ApiException.notFound("This number is not stored.");
    }
    access.viewed(
        HealthAccess.PHARMACY_NUMBER,
        pharmacy.getOwnerAccountId(),
        pharmacyId.toString(),
        field,
        reason);
    return new FullNumber(value);
  }

  private static String viewReason(String raw) {
    try {
      return AuditRules.reason(raw);
    } catch (AuditRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static String reason(String raw) {
    String reason = ReviewRules.blockReason(raw);
    if (reason == null) {
      throw ApiException.badRequest("A reason is required.");
    }
    return reason;
  }

  private Detail detail(Principal principal, Pharmacy pharmacy) {
    boolean tax = StaffRight.PHARMACY_TAX_READ.allows(principal);
    Account owner = owner(pharmacy);
    var open = blocks.findByPharmacyIdAndStatus(pharmacy.getId(), "open").orElse(null);
    boolean openRequest = open != null;
    return new Detail(
        pharmacy.getId(),
        pharmacy.getVerificationStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        owner.getPhone(),
        pharmacy.getName(),
        pharmacy.getTagline(),
        pharmacy.getEmail(),
        pharmacy.getAddress(),
        pharmacy.getCity(),
        pharmacy.getState(),
        pharmacy.getPincode(),
        pharmacy.getLatitude(),
        pharmacy.getLongitude(),
        views.strings(pharmacy.getBusinessTypes()),
        pharmacy.getIndustry(),
        pharmacy.getRegistrationType(),
        pharmacy.getPharmacyType(),
        tax ? Masked.tail(pharmacy.getGstin()) : null,
        tax ? Masked.tail(pharmacy.getPan()) : null,
        tax ? Masked.tail(pharmacy.getDrugLicenceNo()) : null,
        tax ? Masked.tail(pharmacy.getFssaiNo()) : null,
        tax ? Masked.tail(pharmacy.getTradeLicenceNo()) : null,
        tax ? pharmacy.isEnableTds() : null,
        tax ? pharmacy.isEnableTcs() : null,
        pharmacy.getPharmacistName(),
        pharmacy.getInvoicePrefix(),
        pharmacy.getTerms(),
        pharmacy.isAcceptOnlineOrders(),
        pharmacy.isSelfOrderKiosk(),
        pharmacy.isEInvoicing(),
        pharmacy.isLooseSelling(),
        pharmacy.isLowStockAlerts(),
        pharmacy.getSubmittedAt(),
        views.createdAt(pharmacy),
        tax ? views.extras(pharmacy.getExtraDetails()) : List.of(),
        reviews.findByPharmacyIdOrderByCreatedAtAsc(pharmacy.getId()).stream()
            .map(this::review)
            .toList(),
        blocks.findByPharmacyIdAndStatusNotOrderByRequestedAtAsc(pharmacy.getId(), "open").stream()
            .map(this::history)
            .toList(),
        tax ? documentLinks(pharmacy.getId()) : List.of(),
        ReviewRules.blockState(owner.isDisabled(), openRequest),
        open == null
            ? null
            : new OpenRequest(
                open.getId(),
                open.getReasonCode(),
                ReasonCodes.label("pharmacy", open.getReasonCode()),
                open.getReason(),
                open.getRequestedAt()));
  }

  private List<DocumentLink> documentLinks(UUID pharmacyId) {
    return documents.findByPharmacyId(pharmacyId).stream()
        .map(
            document ->
                new DocumentLink(
                    document.getSlot(),
                    document.getContentType(),
                    "/pharmacies/" + pharmacyId + "/documents/" + document.getSlot()))
        .toList();
  }

  private ReviewItem review(ReviewDecision decision) {
    String actor =
        accounts.findById(decision.getActorAccountId()).map(Account::getDisplayName).orElse("");
    return new ReviewItem(
        decision.getStage(),
        decision.getDecision(),
        decision.getComment(),
        actor,
        decision.getCreatedAt());
  }

  private BlockItem history(PharmacyBlockRequest request) {
    return new BlockItem(
        request.getId(),
        request.getReasonCode(),
        ReasonCodes.label("pharmacy", request.getReasonCode()),
        request.getReason(),
        request.getStatus(),
        actorName(request.getRequestedBy()),
        request.getRequestedAt(),
        request.getDecidedBy() == null ? "" : actorName(request.getDecidedBy()),
        request.getDecidedAt());
  }

  private String actorName(UUID accountId) {
    return accounts.findById(accountId).map(Account::getDisplayName).orElse("");
  }

  private List<Summary> summaries(List<Pharmacy> rows) {
    Map<UUID, Account> owners = new HashMap<>();
    for (Account account :
        accounts.findAllById(rows.stream().map(Pharmacy::getOwnerAccountId).toList())) {
      owners.put(account.getId(), account);
    }
    Set<UUID> requested = new HashSet<>();
    for (PharmacyBlockRequest request :
        blocks.findByPharmacyIdInAndStatus(rows.stream().map(Pharmacy::getId).toList(), "open")) {
      requested.add(request.getPharmacyId());
    }
    return rows.stream()
        .map(
            pharmacy -> {
              Account owner = owners.get(pharmacy.getOwnerAccountId());
              return new Summary(
                  pharmacy.getId(),
                  pharmacy.getName(),
                  owner.getPhone(),
                  pharmacy.getVerificationStatus(),
                  ReviewRules.blockState(owner.isDisabled(), requested.contains(pharmacy.getId())),
                  pharmacy.getCity(),
                  pharmacy.getCreatedAt());
            })
        .toList();
  }

  /** Two people who lock or unlock at the same moment must not both succeed. */
  private Account locked(Pharmacy pharmacy) {
    return accounts
        .lockById(pharmacy.getOwnerAccountId())
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private Account owner(Pharmacy pharmacy) {
    return accounts
        .findById(pharmacy.getOwnerAccountId())
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private Pharmacy load(UUID id) {
    return pharmacies
        .findById(id)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private static PageRules.Page page(String pageRaw, String sizeRaw) {
    PageRules.Page window = PageRules.parse(pageRaw, sizeRaw);
    if (window == null) {
      throw ApiException.badRequest("Page is not valid");
    }
    return window;
  }
}
