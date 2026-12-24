package in.medmate.pharmacy.application.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.riders.ports.DeliveredOrders;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderBonusStageRepository;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class RiderAdminServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);
  private final HealthAccessRepository views = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(views, new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))));

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final RiderProfileRepository profiles = mock(RiderProfileRepository.class);
  private final RiderDocumentRepository documents = mock(RiderDocumentRepository.class);
  private final RiderPhotoRepository photos = mock(RiderPhotoRepository.class);
  private final RiderLocationRepository locations = mock(RiderLocationRepository.class);
  private final RiderWorkRatesRepository rates = mock(RiderWorkRatesRepository.class);
  private final RiderBonusStageRepository stages = mock(RiderBonusStageRepository.class);
  private final DocumentStore store = mock(DocumentStore.class);
  private final DeliveredOrders delivered = mock(DeliveredOrders.class);
  private final Notices notices = mock(Notices.class);
  private final RiderAdminService service =
      new RiderAdminService(
          accounts,
          profiles,
          documents,
          photos,
          locations,
          new RiderRates(rates, stages),
          mock(RiderBankChangeRepository.class),
          mock(RiderBankHold.class),
          mock(Approvals.class),
          store,
          delivered,
          notices,
          new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))),
          access,
          audit);

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void listSortsAndPagesWithoutIdentityNumbers() {
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> service.list(null, "0", null))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> service.list("nope", null, null))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> service.list(null, null, null))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    UUID admin = UUID.randomUUID();
    CurrentPrincipal.set(new Principal(admin, AccountKind.ADMIN, null));
    UUID first = UUID.fromString("00000000-0000-4000-8000-000000000001");
    UUID second = UUID.fromString("00000000-0000-4000-8000-000000000002");
    UUID third = UUID.fromString("00000000-0000-4000-8000-000000000003");
    Account a = new Account(first, "+919800000001", "rider", null, NOW);
    Account b = new Account(second, "+919800000002", "rider", null, NOW);
    Account c = new Account(third, "+919800000003", "rider", null, NOW);
    RiderProfile early = profile(first, "pending", NOW.minusSeconds(10));
    RiderProfile later = profile(second, "pending", NOW);
    when(accounts.findByAccountTypeOrderByDisplayNameAscPhoneAsc("rider"))
        .thenReturn(List.of(a, b, c));
    when(profiles.findById(first)).thenReturn(Optional.of(early));
    when(profiles.findById(second)).thenReturn(Optional.of(later));
    when(profiles.findById(third)).thenReturn(Optional.empty());
    when(delivered.count(first)).thenReturn(2);
    when(delivered.count(second)).thenReturn(2);
    when(delivered.count(third)).thenReturn(0);
    RiderAdminService.RiderPage page = service.list(null, "1", "1");
    assertThat(page.total()).isEqualTo(3);
    assertThat(page.riders()).hasSize(1);
    assertThat(page.riders().get(0).accountId()).isEqualTo(second);
    assertThat(page.riders().get(0).completedOrders()).isEqualTo(2);
    assertThat(page.page()).isEqualTo(1);
    assertThat(page.size()).isEqualTo(1);
    // Waiting applications are oldest first, so the earlier one leads.
    assertThat(service.list("pending", null, null).riders())
        .extracting(RiderAdminService.Summary::accountId)
        .containsExactly(first, second);
    assertThat(service.list(null, "9", "25").riders()).isEmpty();
    RiderAdminService.Summary blank = service.list("incomplete", null, null).riders().get(0);
    assertThat(blank.name()).isNull();
    assertThat(blank.partnerType()).isNull();
    assertThat(blank.submittedAt()).isNull();
    assertThat(blank.phone()).isEqualTo("+919800000003");
    assertThat(blank.verificationStatus()).isEqualTo("incomplete");
  }

  @Test
  void detailOmitsIdentityNumbersAndReviewClearsLocation() throws Exception {
    UUID admin = UUID.randomUUID();
    CurrentPrincipal.set(new Principal(admin, AccountKind.ADMIN, null));
    UUID id = UUID.randomUUID();
    when(accounts.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.detail(id)).hasMessage(RiderRules.NOT_FOUND);
    Account customer = new Account(id, "+919800000000", "customer", null, NOW);
    when(accounts.findById(id)).thenReturn(Optional.of(customer));
    assertThatThrownBy(() -> service.detail(id)).hasMessage(RiderRules.NOT_FOUND);
    Account rider = new Account(id, "+919800000000", "rider", null, NOW);
    when(accounts.findById(id)).thenReturn(Optional.of(rider));
    when(profiles.findById(id)).thenReturn(Optional.empty());
    RiderAdminService.Approval empty = service.detail(id);
    assertThat(empty.verificationStatus()).isEqualTo("incomplete");
    assertThat(empty.documents()).isEmpty();
    assertThat(empty.photos()).isEmpty();
    assertThat(empty.online()).isFalse();
    assertThat(empty.policeConsent()).isFalse();
    assertThat(empty.payoutAccepted()).isFalse();
    assertThat(empty.phone()).isEqualTo("+919800000000");
    RiderProfile profile = profile(id, "pending", NOW);
    profile.setOnline(true);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(profiles.lock(id)).thenReturn(Optional.of(profile));
    when(documents.findByAccountId(id))
        .thenReturn(List.of(RiderDocument.create(id, "pan", "doc", "image/jpeg", "pan.jpg")));
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id))
        .thenReturn(List.of(RiderPhoto.create(id, id, "pic", "image/png", 1, 2, NOW)));
    RiderAdminService.Approval detail = service.detail(id);
    assertThat(detail.name()).isEqualTo("Asha");
    assertThat(detail.documents()).containsKey("pan");
    assertThat(detail.photos()).hasSize(1);
    assertThat(detail.email()).isEqualTo("asha@example.com");
    assertThat(detail.whatsappNumber()).isEqualTo("+919800000009");
    assertThat(detail.partnerType()).isEqualTo("DELIVERY_PARTNER");
    assertThat(detail.drivingLicenceNumber()).isEqualTo("••••");
    assertThat(detail.registrationCertificateNumber()).isEqualTo("••••");
    assertThat(detail.dateOfBirth()).isNotNull();
    assertThat(detail.emergencyPhone()).isEqualTo("+919800000001");
    assertThat(detail.referralCode()).isEqualTo("ASHA");
    assertThat(detail.payoutKind()).isEqualTo("upi");
    assertThat(detail.reviewComment()).isNull();
    assertThat(detail.reviewedAt()).isNull();
    assertThat(detail.submittedAt()).isEqualTo(NOW);
    assertThat(detail.policeConsent()).isTrue();
    assertThat(detail.payoutAccepted()).isTrue();
    // Finance pays the rider, so it gets the bank details and not the private ones.
    staff("finance");
    RiderAdminService.Approval bank = service.detail(id);
    assertThat(bank.name()).isEqualTo("Asha");
    assertThat(bank.payoutKind()).isEqualTo("upi");
    assertThat(bank.upiId()).isEqualTo("as•••@okaxis");
    assertThat(bank.payoutAccepted()).isTrue();
    assertThat(bank.email()).isNull();
    assertThat(bank.dateOfBirth()).isNull();
    assertThat(bank.drivingLicenceNumber()).isNull();
    assertThat(bank.emergencyPhone()).isNull();
    assertThat(bank.documents()).isEmpty();
    assertThat(bank.photos()).isEmpty();
    assertThatThrownBy(() -> service.review(id, JSON.readTree("{\"decision\":\"approve\"}")))
        .hasMessage(RiderRules.STAFF_ACCESS);
    assertThatThrownBy(() -> service.document(id, "pan")).hasMessage(RiderRules.STAFF_ACCESS);
    staff("support");
    assertThatThrownBy(() -> service.detail(id)).hasMessage(RiderRules.STAFF_ACCESS);
    CurrentPrincipal.set(new Principal(admin, AccountKind.ADMIN, null));
    RiderAdminService.ReviewResult approved =
        service.review(id, JSON.readTree("{\"decision\":\"approve\"}"));
    assertThat(approved.verificationStatus()).isEqualTo("approved");
    assertThat(approved.online()).isTrue();
    assertThat(profile.getReviewerId()).isEqualTo(admin);
    RiderAdminService.ReviewResult rejected =
        service.review(
            id,
            JSON.readTree(
                "{\"decision\":\"reject\",\"reasonCode\":\"complaints\",\"comment\":\"blurry\"}"));
    assertThat(rejected.verificationStatus()).isEqualTo("rejected");
    assertThat(rejected.online()).isFalse();
    assertThat(rejected.reviewComment()).isEqualTo(ReasonCodes.RIDER_STOPPED);
    verify(locations).deleteById(id);
    ArgumentCaptor<in.medmate.pharmacy.application.notifications.Notice> notice =
        ArgumentCaptor.forClass(in.medmate.pharmacy.application.notifications.Notice.class);
    verify(notices, org.mockito.Mockito.atLeastOnce()).send(notice.capture());
    assertThat(notice.getValue().audience()).isEqualTo(Audience.RIDER);
    when(accounts.findById(id)).thenReturn(Optional.of(customer));
    assertThatThrownBy(
            () -> service.review(id, JSON.readTree("{\"decision\":\"reject\",\"comment\":\"x\"}")))
        .hasMessage(RiderRules.NOT_FOUND);
    when(profiles.lock(id)).thenReturn(Optional.of(profile));
    when(accounts.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.review(id, JSON.readTree("{\"decision\":\"approve\"}")))
        .hasMessage(RiderRules.NOT_FOUND);
    when(profiles.lock(id)).thenReturn(Optional.empty());
    when(accounts.findById(id)).thenReturn(Optional.of(rider));
    assertThatThrownBy(() -> service.review(id, JSON.readTree("{\"decision\":\"approve\"}")))
        .hasMessage(RiderRules.NOT_FOUND);
  }

  @Test
  void filesAndRates() throws Exception {
    UUID admin = UUID.randomUUID();
    CurrentPrincipal.set(new Principal(admin, AccountKind.ADMIN, null));
    UUID id = UUID.randomUUID();
    Account rider = new Account(id, "+919800000000", "rider", null, NOW);
    when(accounts.findById(id)).thenReturn(Optional.of(rider));
    when(profiles.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.document(id, "pan")).hasMessage(RiderRules.NOT_FOUND);
    when(profiles.findById(id)).thenReturn(Optional.of(profile(id, "pending", NOW)));
    when(documents.findByAccountIdAndSlot(id, "aadhaar")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.document(id, "aadhaar")).hasMessage(RiderRules.DOCUMENT);
    when(documents.findByAccountIdAndSlot(id, "pan"))
        .thenReturn(Optional.of(RiderDocument.create(id, "pan", "doc", "image/jpeg", "pan.jpg")));
    when(store.get("doc")).thenReturn(Optional.of(new byte[] {1}), Optional.empty());
    assertThat(service.document(id, "pan").body()).containsExactly(1);
    assertThatThrownBy(() -> service.document(id, "pan")).hasMessage(RiderRules.DOCUMENT);
    when(photos.findByIdAndAccountId(id, id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.photo(id, id)).hasMessage(RiderRules.PHOTO);
    when(photos.findByIdAndAccountId(id, id))
        .thenReturn(Optional.of(RiderPhoto.create(id, id, "pic", "image/png", 1, 2, NOW)));
    when(store.get("pic")).thenReturn(Optional.of(new byte[] {2}));
    assertThat(service.photo(id, id).contentType()).isEqualTo("image/png");
    when(rates.findById((short) 1)).thenReturn(Optional.empty());
    when(stages.findAllByOrderByOrderCountAsc()).thenReturn(List.of());
    assertThat(service.adminRates().perOrderRupees()).isNull();
    assertThat(service.adminRates().dailyBonuses()).isEmpty();
    RiderWorkRates existing = RiderWorkRates.open(NOW);
    CurrentPrincipal.set(new Principal(id, AccountKind.RIDER, null));
    when(rates.findById((short) 1)).thenReturn(Optional.of(existing));
    existing.replace(9, null, NOW);
    assertThat(service.riderRates().perOrderRupees()).isEqualTo("9.00");
    assertThat(service.riderRates().perKmRupees()).isNull();
    CurrentPrincipal.set(new Principal(id, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> service.riderRates())
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  private static void staff(String role) {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of(role)));
  }

  private static RiderProfile profile(UUID id, String status, Instant submitted) {
    RiderProfile profile = RiderProfile.open(id, NOW);
    profile.apply(
        new in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft(
            "DELIVERY_PARTNER",
            "Asha",
            "+919800000009",
            "asha@example.com",
            "123412341234",
            "ABCDE1234F",
            "DL12345",
            "RC12345",
            java.time.LocalDate.of(1990, 1, 1),
            "+919800000001",
            "ASHA",
            true,
            "upi",
            null,
            null,
            null,
            "asha@okaxis",
            true,
            status,
            true,
            List.of(),
            List.of()),
        submitted);
    return profile;
  }
}
