package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.OutletService.ApplicationDetail;
import in.medmate.pharmacy.application.identity.OutletService.Verification;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.EmailAddresses;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyMails;
import in.medmate.pharmacy.domain.identity.PharmacyMails.Text;
import in.medmate.pharmacy.domain.identity.ReviewDecision;
import in.medmate.pharmacy.domain.identity.ReviewRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.messages.MessageRules;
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

  /** Without a receiver when the pharmacy has no address that works. */
  public record Email(String to, String subject, String body) {}

  /** The email is null when the owner hears nothing at this stage. */
  public record Preview(Email email) {}

  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final ReviewDecisionRepository reviews;
  private final OutletService outlets;
  private final PharmacyMail mail;
  private final AppClock clock;
  private final StaffAudit audit;

  public ReviewService(
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      ReviewDecisionRepository reviews,
      OutletService outlets,
      PharmacyMail mail,
      AppClock clock,
      StaffAudit audit) {
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.reviews = reviews;
    this.outlets = outlets;
    this.mail = mail;
    this.clock = clock;
    this.audit = audit;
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
    return outlets.application(ownerPrincipal(pharmacy)).forStaff(pharmacy.reviewStatus());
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
    if (!StaffRight.APPLICATIONS_FINAL_ACT.allows(principal)) {
      throw ApiException.forbidden("Admin review is not allowed");
    }
    return decide(principal, pharmacyId, decisionRaw, comment, false);
  }

  /** The email that this decision would send now. Nothing is changed or sent. */
  @Transactional(readOnly = true)
  public Preview preview(Principal principal, UUID pharmacyId, String decisionRaw, String comment) {
    reader(principal);
    String decision = checked(decisionRaw, comment);
    Pharmacy pharmacy = load(pharmacyId);
    String stage =
        switch (pharmacy.reviewStatus()) {
          case "pending_compliance" -> "compliance";
          case "pending_admin" -> "admin";
          default -> throw ApiException.conflict("The application is not waiting for a decision");
        };
    Text text =
        PharmacyMails.decision(pharmacy.getName(), trades(pharmacy), stage, decision, comment);
    if (text == null) {
      return new Preview(null);
    }
    String address = EmailAddresses.clean(pharmacy.getEmail());
    return new Preview(
        new Email(
            address == null ? null : MessageRules.masked(address), text.subject(), text.body()));
  }

  private static String checked(String decisionRaw, String comment) {
    String decision = ReviewRules.decision(decisionRaw);
    String problem = ReviewRules.commentProblem(decision, comment);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    return decision;
  }

  private static boolean trades(Pharmacy pharmacy) {
    return "approved".equals(pharmacy.getVerificationStatus());
  }

  private Verification decide(
      Principal principal,
      UUID pharmacyId,
      String decisionRaw,
      String comment,
      boolean compliance) {
    String decision = checked(decisionRaw, comment);
    Pharmacy pharmacy =
        pharmacies
            .lockById(pharmacyId)
            .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
    String before = pharmacy.reviewStatus();
    String next =
        compliance ? ReviewRules.compliance(before, decision) : ReviewRules.admin(before, decision);
    if (next == null) {
      throw ApiException.conflict("The application is not waiting for this decision");
    }
    boolean change = trades(pharmacy);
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
    audit.write(
        AuditEntry.of(ReviewRules.action(change, compliance, decision), "pharmacy", pharmacyId)
            .change("reviewStatus", before, next)
            .reason(comment));
    Text text = PharmacyMails.decision(pharmacy.getName(), change, stage, decision, comment);
    if (text != null) {
      mail.send(pharmacy, text);
    }
    return new Verification(
        pharmacy.getId(),
        pharmacy.reviewStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        !change && trades(pharmacy));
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
    if (!StaffRight.APPLICATIONS_ACT.allows(principal)) {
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
