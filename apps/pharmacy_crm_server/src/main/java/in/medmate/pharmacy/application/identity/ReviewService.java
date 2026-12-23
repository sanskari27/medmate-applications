package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.OutletService.ApplicationDetail;
import in.medmate.pharmacy.application.identity.OutletService.Verification;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.ReviewDecision;
import in.medmate.pharmacy.domain.identity.ReviewRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.ReviewDecisionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

  public record Summary(
      UUID pharmacyId,
      String name,
      String phone,
      String status,
      Instant submittedAt,
      boolean live) {}

  public record Page(List<Summary> applications, int page, int size, long total) {}

  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final ReviewDecisionRepository reviews;
  private final OutletService outlets;
  private final OutboundNotes notes;
  private final AppClock clock;

  public ReviewService(
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      ReviewDecisionRepository reviews,
      OutletService outlets,
      OutboundNotes notes,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.reviews = reviews;
    this.outlets = outlets;
    this.notes = notes;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page list(Principal principal, String status, String pageRaw, String sizeRaw) {
    reader(principal);
    List<String> statuses = AccessPolicy.queueStatuses(status);
    if (statuses.isEmpty()) {
      throw ApiException.badRequest("Status is required");
    }
    PageRules.Page window = page(pageRaw, sizeRaw);
    var result = pharmacies.waiting(statuses, PageRequest.of(window.page() - 1, window.size()));
    return new Page(
        result.stream().map(this::summary).toList(),
        window.page(),
        window.size(),
        result.getTotalElements());
  }

  @Transactional(readOnly = true)
  public ApplicationDetail detail(Principal principal, UUID pharmacyId) {
    reader(principal);
    Pharmacy pharmacy = load(pharmacyId);
    return outlets.application(ownerPrincipal(pharmacy)).withStatus(pharmacy.reviewStatus());
  }

  @Transactional
  public Verification compliance(
      Principal principal, UUID pharmacyId, String decisionRaw, String comment) {
    reader(principal);
    return decide(principal, pharmacyId, decisionRaw, comment, true);
  }

  @Transactional
  public Verification admin(
      Principal principal, UUID pharmacyId, String decisionRaw, String comment) {
    if (!AccessPolicy.enabledAdmin(principal)) {
      throw ApiException.forbidden("Admin review is not allowed");
    }
    return decide(principal, pharmacyId, decisionRaw, comment, false);
  }

  private Verification decide(
      Principal principal,
      UUID pharmacyId,
      String decisionRaw,
      String comment,
      boolean compliance) {
    String decision = ReviewRules.decision(decisionRaw);
    String problem = ReviewRules.commentProblem(decision, comment);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    Pharmacy pharmacy = load(pharmacyId);
    String next =
        compliance
            ? ReviewRules.compliance(pharmacy.reviewStatus(), decision)
            : ReviewRules.admin(pharmacy.reviewStatus(), decision);
    if (next == null) {
      throw ApiException.conflict("The application is not waiting for this decision");
    }
    boolean change = "approved".equals(pharmacy.getVerificationStatus());
    String stage = compliance ? "compliance" : "admin";
    if ("reject".equals(decision)) {
      pharmacy.decide(next, stage, comment.trim());
    } else {
      pharmacy.decide(next, null, null);
    }
    pharmacies.save(pharmacy);
    reviews.save(
        new ReviewDecision(
            UUID.randomUUID(),
            pharmacyId,
            stage,
            decision,
            comment == null ? null : comment.trim(),
            principal.accountId(),
            clock.instant()));
    mail(pharmacy, decision, comment, change);
    return new Verification(
        pharmacy.getId(),
        pharmacy.reviewStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        !change && "approved".equals(pharmacy.getVerificationStatus()));
  }

  private void mail(Pharmacy pharmacy, String decision, String comment, boolean change) {
    if (change && "approve".equals(decision)) {
      if ("approved".equals(pharmacy.reviewStatus())) {
        notes.mail(pharmacy.getEmail(), "Changes approved", "Your pharmacy changes are approved.");
      }
      return;
    }
    if ("approve".equals(decision) && "approved".equals(pharmacy.getVerificationStatus())) {
      notes.mail(
          pharmacy.getEmail(),
          "Application approved",
          "Your pharmacy is approved. Sign in with a code, then set a PIN.");
      return;
    }
    if ("approve".equals(decision)) {
      notes.mail(
          pharmacy.getEmail(), "Application moved on", "Compliance approved your application.");
      return;
    }
    notes.mail(
        pharmacy.getEmail(),
        "Application rejected",
        "Your pharmacy application was rejected. " + comment.trim());
  }

  private Summary summary(Pharmacy pharmacy) {
    String phone =
        accounts.findById(pharmacy.getOwnerAccountId()).map(Account::getPhone).orElse("");
    return new Summary(
        pharmacy.getId(),
        pharmacy.getName(),
        phone,
        pharmacy.reviewStatus(),
        pharmacy.getSubmittedAt(),
        "approved".equals(pharmacy.getVerificationStatus()));
  }

  private Principal ownerPrincipal(Pharmacy pharmacy) {
    return new Principal(
        pharmacy.getOwnerAccountId(),
        in.medmate.pharmacy.shared.security.AccountKind.PHARMACY_OWNER,
        pharmacy.getId());
  }

  private Pharmacy load(UUID id) {
    return pharmacies
        .findById(id)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private static void reader(Principal principal) {
    if (!AccessPolicy.complianceReader(principal)) {
      throw ApiException.forbidden("Compliance review is not allowed");
    }
  }

  private static PageRules.Page page(String pageRaw, String sizeRaw) {
    PageRules.Page window = PageRules.parse(pageRaw, sizeRaw);
    if (window == null) {
      throw ApiException.badRequest("Page is not valid");
    }
    return window;
  }
}
