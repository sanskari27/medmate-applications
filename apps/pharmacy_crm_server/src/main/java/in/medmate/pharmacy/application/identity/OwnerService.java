package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.DocumentLink;
import in.medmate.pharmacy.application.identity.AccountViews.ExtraView;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyBlockRequest;
import in.medmate.pharmacy.domain.identity.ReviewDecision;
import in.medmate.pharmacy.domain.identity.ReviewRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyBlockRequestRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.ReviewDecisionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OwnerService {

  public record Summary(
      UUID pharmacyId, String name, String phone, String status, String blockState) {}

  public record Page(List<Summary> owners, int page, int size, long total) {}

  public record ReviewItem(
      String stage, String decision, String comment, String actor, Instant at) {}

  public record BlockItem(
      UUID id,
      String reason,
      String status,
      String requestedBy,
      Instant requestedAt,
      String decidedBy,
      Instant decidedAt) {}

  public record OpenRequest(UUID id, String reason, Instant requestedAt) {}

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
      boolean enableTds,
      boolean enableTcs,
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
  private final DocumentStore store;
  private final AppClock clock;

  public OwnerService(
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      PharmacyBlockRequestRepository blocks,
      ReviewDecisionRepository reviews,
      PharmacyDocumentRepository documents,
      AccountViews views,
      DocumentStore store,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.blocks = blocks;
    this.reviews = reviews;
    this.documents = documents;
    this.views = views;
    this.store = store;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page list(Principal principal, String pageRaw, String sizeRaw) {
    if (!AccessPolicy.ownerReader(principal)) {
      throw ApiException.forbidden("Pharmacy owners are not available");
    }
    PageRules.Page window = page(pageRaw, sizeRaw);
    var result = pharmacies.findOwnerPage(PageRequest.of(window.page() - 1, window.size()));
    return new Page(
        result.stream().map(this::summary).toList(),
        window.page(),
        window.size(),
        result.getTotalElements());
  }

  @Transactional(readOnly = true)
  public Detail detail(Principal principal, UUID pharmacyId) {
    if (!AccessPolicy.ownerReader(principal)) {
      throw ApiException.forbidden("Pharmacy owners are not available");
    }
    return detail(load(pharmacyId));
  }

  @Transactional
  public Detail requestBlock(Principal principal, UUID pharmacyId, String reasonRaw) {
    if (principal.kind() == AccountKind.ADMIN && !principal.disabled()) {
      throw ApiException.forbidden("Platform admin decides a block directly.");
    }
    if (principal.disabled()
        || principal.kind() != AccountKind.PLATFORM_STAFF
        || principal.subtypes().isEmpty()) {
      throw ApiException.forbidden("A block request is not allowed");
    }
    String reason = ReviewRules.blockReason(reasonRaw);
    if (reason == null) {
      throw ApiException.badRequest("A reason is required.");
    }
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = owner(pharmacy);
    if (owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is already blocked.");
    }
    if (blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")) {
      throw ApiException.conflict("A block request is already open.");
    }
    try {
      blocks.saveAndFlush(
          new PharmacyBlockRequest(
              UUID.randomUUID(), pharmacyId, reason, principal.accountId(), clock.instant()));
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A block request is already open.");
    }
    return detail(pharmacy);
  }

  @Transactional
  public Detail decide(Principal principal, UUID pharmacyId, UUID requestId, String decisionRaw) {
    if (!AccessPolicy.enabledAdmin(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    String decision = ReviewRules.decision(decisionRaw);
    if (decision == null) {
      throw ApiException.badRequest("Decision is required");
    }
    Pharmacy pharmacy = load(pharmacyId);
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
      Account owner = owner(pharmacy);
      owner.setDisabled(true);
      accounts.save(owner);
    }
    return detail(pharmacy);
  }

  @Transactional
  public Detail block(Principal principal, UUID pharmacyId) {
    if (!AccessPolicy.enabledAdmin(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = owner(pharmacy);
    if (owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is already blocked.");
    }
    if (blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")) {
      throw ApiException.conflict("A block request is already open.");
    }
    owner.setDisabled(true);
    accounts.save(owner);
    return detail(pharmacy);
  }

  @Transactional
  public Detail unblock(Principal principal, UUID pharmacyId) {
    if (!AccessPolicy.enabledAdmin(principal)) {
      throw ApiException.forbidden("Only platform admin can decide a block");
    }
    Pharmacy pharmacy = load(pharmacyId);
    Account owner = owner(pharmacy);
    if (!owner.isDisabled()) {
      throw ApiException.conflict("This pharmacy is not blocked.");
    }
    owner.setDisabled(false);
    accounts.save(owner);
    return detail(pharmacy);
  }

  private Detail detail(Pharmacy pharmacy) {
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
        pharmacy.getGstin(),
        pharmacy.getPan(),
        pharmacy.getDrugLicenceNo(),
        pharmacy.getFssaiNo(),
        pharmacy.getTradeLicenceNo(),
        pharmacy.isEnableTds(),
        pharmacy.isEnableTcs(),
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
        views.extras(pharmacy.getExtraDetails()),
        reviews.findByPharmacyIdOrderByCreatedAtAsc(pharmacy.getId()).stream()
            .map(this::review)
            .toList(),
        blocks.findByPharmacyIdAndStatusNotOrderByRequestedAtAsc(pharmacy.getId(), "open").stream()
            .map(this::history)
            .toList(),
        documents.findByPharmacyId(pharmacy.getId()).stream()
            .map(
                document ->
                    new DocumentLink(
                        document.getSlot(),
                        document.getContentType(),
                        store.url(document.getObjectKey())))
            .toList(),
        ReviewRules.blockState(owner.isDisabled(), openRequest),
        open == null
            ? null
            : new OpenRequest(open.getId(), open.getReason(), open.getRequestedAt()));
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

  private Summary summary(Pharmacy pharmacy) {
    Account owner = owner(pharmacy);
    boolean open = blocks.existsByPharmacyIdAndStatus(pharmacy.getId(), "open");
    return new Summary(
        pharmacy.getId(),
        pharmacy.getName(),
        owner.getPhone(),
        pharmacy.getVerificationStatus(),
        ReviewRules.blockState(owner.isDisabled(), open));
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
