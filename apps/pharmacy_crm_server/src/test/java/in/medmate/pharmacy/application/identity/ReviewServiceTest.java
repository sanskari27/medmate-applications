package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.ReviewDecisionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;

@MockitoSettings(strictness = Strictness.LENIENT)
class ReviewServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final UUID ownerId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final ReviewDecisionRepository reviews = mock(ReviewDecisionRepository.class);
  private final OutletService outlets = mock(OutletService.class);
  private final PharmacyMail mail = mock(PharmacyMail.class);
  private Pharmacy pharmacy;
  private ReviewService service;

  @BeforeEach
  void setUp() {
    pharmacy = new Pharmacy(pharmacyId, ownerId, NOW);
    pharmacy.applySubmission(draft(), NOW);
    service =
        new ReviewService(
            pharmacies,
            accounts,
            reviews,
            outlets,
            mail,
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            audit);
    when(pharmacies.lockById(any()))
        .thenAnswer(call -> pharmacies.findById(call.getArgument(0, UUID.class)));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId))
        .thenReturn(Optional.of(new Account(ownerId, "+919800000001", "pharmacy", "Ada", NOW)));
    when(pharmacies.waiting(any(), any())).thenReturn(new PageImpl<>(List.of(pharmacy)));
    when(outlets.application(any())).thenReturn(detail());
  }

  @Test
  void listsAndRejectsABadQueue() {
    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    assertThatThrownBy(() -> service.list(customer, null, null, null))
        .hasMessage("Compliance review is not allowed");
    assertThatThrownBy(() -> service.list(compliance(), "approved", "1", "10"))
        .hasMessage("Status is required");
    assertThatThrownBy(() -> service.list(compliance(), null, "nope", "10"))
        .hasMessage("Page is not valid");
    ReviewService.Page page = service.list(compliance(), null, null, null);
    assertThat(page.total()).isEqualTo(1);
    assertThat(page.applications().get(0).phone()).isEqualTo("+919800000001");
    when(accounts.findById(ownerId)).thenReturn(Optional.empty());
    assertThat(service.list(compliance(), "pending_admin", "2", "10").applications().get(0).phone())
        .isEmpty();
  }

  @Test
  void complianceAndAdminDecide() {
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.detail(compliance(), pharmacyId))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    assertThat(service.detail(compliance(), pharmacyId).status()).isEqualTo("pending_compliance");

    assertThatThrownBy(() -> service.compliance(compliance(), pharmacyId, "nope", null))
        .hasMessage("Decision is required");
    assertThatThrownBy(() -> service.compliance(compliance(), pharmacyId, "reject", " "))
        .hasMessage("A comment is required");
    assertThat(service.compliance(compliance(), pharmacyId, "approve", null).status())
        .isEqualTo("pending_admin");
    verify(mail).send(any(), argThat(text -> "application_moved_on".equals(text.type())));

    pharmacy.decide("pending_compliance", null, null);
    assertThat(service.compliance(compliance(), pharmacyId, "reject", " missing licence ").status())
        .isEqualTo("rejected");
    assertThat(pharmacy.getRejectionComment()).isEqualTo("missing licence");
    verify(mail).send(any(), argThat(text -> "application_rejected".equals(text.type())));

    pharmacy.decide("approved", null, null);
    assertThatThrownBy(() -> service.compliance(compliance(), pharmacyId, "approve", "ok"))
        .hasMessage("The application is not waiting for this decision");

    assertThatThrownBy(() -> service.admin(compliance(), pharmacyId, "approve", null))
        .hasMessage("Admin review is not allowed");
    pharmacy.decide("pending_admin", null, null);
    assertThat(service.admin(admin(), pharmacyId, "approve", " ok ").pinSetupRequired()).isTrue();
    verify(mail).send(any(), argThat(text -> "application_approved".equals(text.type())));
    pharmacy.decide("pending_admin", null, null);
    assertThat(service.admin(admin(), pharmacyId, "reject", "no").status()).isEqualTo("rejected");
  }

  @Test
  void aChangeIsReviewedWhileTheShopStaysOpen() {
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    pharmacy.decide("approved", null, null);
    reopen();
    assertThat(pharmacy.getVerificationStatus()).isEqualTo("approved");
    assertThat(service.compliance(compliance(), pharmacyId, "approve", null).status())
        .isEqualTo("pending_admin");
    assertThat(pharmacy.getVerificationStatus()).isEqualTo("approved");
    assertThat(service.admin(admin(), pharmacyId, "approve", null).status()).isEqualTo("approved");
    verify(mail).send(any(), argThat(text -> "changes_approved".equals(text.type())));
    reopen();
    assertThat(service.compliance(compliance(), pharmacyId, "reject", "wrong licence").status())
        .isEqualTo("rejected");
    assertThat(pharmacy.getVerificationStatus()).isEqualTo("rejected");
  }

  private void reopen() {
    pharmacy.applyInvoice(
        new Pharmacy.InvoiceDraft(
            "classic", "#112233", "TAX INVOICE", "CARE", "Owner", "", false, "", true, false),
        true,
        NOW);
    assertThat(pharmacy.reviewStatus()).isEqualTo("pending_compliance");
  }

  private static OutletService.ApplicationDetail detail() {
    return new OutletService.ApplicationDetail(
        UUID.randomUUID(),
        "pending_compliance",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        false,
        null,
        null,
        null,
        false,
        false,
        false,
        false,
        false,
        null,
        List.of(),
        List.of(),
        List.of());
  }

  private Principal compliance() {
    return new Principal(
        UUID.randomUUID(),
        AccountKind.PLATFORM_STAFF,
        null,
        false,
        false,
        null,
        List.of(),
        List.of("compliance"));
  }

  private static Principal admin() {
    return new Principal(UUID.randomUUID(), AccountKind.ADMIN, null);
  }

  private static OutletDraft draft() {
    return new OutletDraft(
        "Care",
        null,
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[]",
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        "ABCDE1234F",
        "DL",
        "FS",
        "TR",
        false,
        false,
        "Ada",
        "MM",
        null,
        false,
        false,
        false,
        false,
        "[]");
  }
}
