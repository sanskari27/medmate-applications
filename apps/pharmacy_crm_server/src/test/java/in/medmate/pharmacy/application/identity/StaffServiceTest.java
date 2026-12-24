package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.AccountViews.StaffView;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PharmacyMembership;
import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyMembershipRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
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
import org.springframework.dao.DataIntegrityViolationException;

class StaffServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyMembershipRepository memberships = mock(PharmacyMembershipRepository.class);
  private PharmacyPermissionRepository permissions;
  private PinCredentialRepository pins;
  private IdentityCommits commits;
  private SecretHasher secrets;
  private StaffService staff;

  @BeforeEach
  void setUp() {
    reset(accounts, memberships);
    permissions = mock(PharmacyPermissionRepository.class);
    pins = mock(PinCredentialRepository.class);
    commits = mock(IdentityCommits.class);
    secrets = mock(SecretHasher.class);
    staff =
        new StaffService(
            accounts,
            memberships,
            permissions,
            pins,
            commits,
            secrets,
            new AccountViews(),
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));
  }

  @Test
  void pharmacyRejections() {
    Account pharmacy = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", "Ada", NOW);
    UUID pharmacyId = UUID.randomUUID();
    Principal owner =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            true,
            false,
            "approved",
            List.of(),
            List.of());
    assertThatThrownBy(() -> staff.pharmacyStaff(owner))
        .hasMessage("Only an approved pharmacy owner can manage staff");
    Principal enabled =
        new Principal(
            owner.accountId(),
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of());
    assertThatThrownBy(() -> staff.createPharmacyStaff(enabled, "12", "Ada", "1234", List.of()))
        .hasMessage("Enter an Indian mobile number");
    assertThatThrownBy(
            () -> staff.createPharmacyStaff(enabled, "9800000001", " ", "1234", List.of()))
        .hasMessage("Display name is required");
    assertThatThrownBy(
            () -> staff.createPharmacyStaff(enabled, "9800000001", "Ada", "12", List.of()))
        .hasMessage("PIN must be 4 digits");
    assertThatThrownBy(
            () -> staff.createPharmacyStaff(enabled, "9800000001", "Ada", "1234", List.of("nope")))
        .hasMessage("Permission key is invalid");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(true);
    assertThatThrownBy(
            () -> staff.createPharmacyStaff(enabled, "9800000001", "Ada", "1234", List.of()))
        .hasMessage("A pharmacy account already exists for this phone");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(false);
    doThrow(new DataIntegrityViolationException("race")).when(accounts).saveAndFlush(any());
    assertThatThrownBy(() -> staff.createPharmacyStaff(enabled, "9800000001", "Ada", "1234", null))
        .hasMessage("A pharmacy account already exists for this phone");
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(enabled, UUID.randomUUID(), null, null, null, null, null))
        .hasMessage("Account was not found");
    when(accounts.lockById(pharmacy.getId())).thenReturn(Optional.of(pharmacy));
    when(memberships.findById(pharmacy.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(enabled, pharmacy.getId(), null, null, null, null, null))
        .hasMessage("Pharmacy staff were not found");
    when(memberships.findById(pharmacy.getId()))
        .thenReturn(Optional.of(new PharmacyMembership(pharmacy.getId(), UUID.randomUUID())));
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(enabled, pharmacy.getId(), null, null, null, null, null))
        .hasMessage("Pharmacy staff were not found");
    when(memberships.findById(pharmacy.getId()))
        .thenReturn(Optional.of(new PharmacyMembership(pharmacy.getId(), pharmacyId)));
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(
                    enabled, pharmacy.getId(), "9800000002", null, "12", List.of("nope"), null))
        .hasMessage("PIN must be 4 digits");
    when(accounts.existsByPhoneAndAccountType("+919800000003", "pharmacy")).thenReturn(true);
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(
                    enabled, pharmacy.getId(), "9800000003", null, null, null, true))
        .hasMessage("A pharmacy account already exists for this phone");
  }

  @Test
  void theRoleGuideIsTheMapThatTheServerUses() {
    StaffService.RoleGuide guide = staff.roleGuide(role("sales"));
    assertThat(guide.roles())
        .extracting(StaffService.RoleView::label)
        .containsExactly("Finance", "Support", "Sales", "Compliance", "Pharmacist", "Admin");
    assertThat(guide.rights()).hasSize(StaffRight.values().length);
    assertThat(guide.rights())
        .contains(
            new StaffService.RightView(
                "payouts:act", StaffRight.PAYOUTS_ACT.area(), List.of("finance", "admin")));
    assertThatThrownBy(
            () ->
                staff.roleGuide(new Principal(UUID.randomUUID(), AccountKind.PHARMACY_OWNER, null)))
        .hasMessage("The role guide is for MedMate staff");
  }

  private static Principal role(String key) {
    return new Principal(
        UUID.randomUUID(),
        AccountKind.PLATFORM_STAFF,
        null,
        false,
        false,
        null,
        List.of(),
        List.of(key));
  }

  @Test
  void pharmacyStaffListsAndUpdates() {
    UUID pharmacyId = UUID.randomUUID();
    Principal owner = owner(pharmacyId, false, "approved");
    Principal staffPrincipal =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_STAFF,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of());
    assertThatThrownBy(() -> staff.pharmacyStaff(staffPrincipal))
        .hasMessage("Only an approved pharmacy owner can manage staff");
    assertThatThrownBy(() -> staff.pharmacyStaff(owner(pharmacyId, false, "incomplete")))
        .hasMessage("Only an approved pharmacy owner can manage staff");

    Account ada = new Account(UUID.randomUUID(), "+919800000011", "pharmacy", "Ada", NOW);
    Account also = new Account(UUID.randomUUID(), "+919800000012", "pharmacy", "Ada", NOW);
    Account bea = new Account(UUID.randomUUID(), "+919800000013", "pharmacy", "Bea", NOW);
    Account unnamed = new Account(UUID.randomUUID(), "+919800000014", "pharmacy", null, NOW);
    UUID missing = UUID.randomUUID();
    when(memberships.findByPharmacyId(pharmacyId))
        .thenReturn(
            List.of(
                new PharmacyMembership(bea.getId(), pharmacyId),
                new PharmacyMembership(ada.getId(), pharmacyId),
                new PharmacyMembership(also.getId(), pharmacyId),
                new PharmacyMembership(unnamed.getId(), pharmacyId),
                new PharmacyMembership(missing, pharmacyId)));
    when(accounts.findById(ada.getId())).thenReturn(Optional.of(ada));
    when(accounts.findById(also.getId())).thenReturn(Optional.of(also));
    when(accounts.findById(bea.getId())).thenReturn(Optional.of(bea));
    when(accounts.findById(unnamed.getId())).thenReturn(Optional.of(unnamed));
    when(accounts.findById(missing)).thenReturn(Optional.empty());
    when(permissions.findByAccountId(any()))
        .thenReturn(List.of(new PharmacyPermission(UUID.randomUUID(), ada.getId(), "users:read")));
    when(pins.findById(any())).thenReturn(Optional.empty());
    assertThat(staff.pharmacyStaff(owner)).hasSize(4);

    when(accounts.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(secrets.hash("1234")).thenReturn("hash");
    assertThat(
            staff.createPharmacyStaff(owner, "9800000015", "Cara", "1234", List.of()).displayName())
        .isEqualTo("Cara");
    assertThat(staff.createPharmacyStaff(owner, "9800000016", "Dan", "1234", null).phone())
        .isEqualTo("+919800000016");

    Account wrong = new Account(UUID.randomUUID(), "+919800000021", "staff", "Ada", NOW);
    when(accounts.lockById(wrong.getId())).thenReturn(Optional.of(wrong));
    assertThatThrownBy(
            () -> staff.updatePharmacyStaff(owner, wrong.getId(), null, null, null, null, null))
        .hasMessage("Account was not found");

    when(accounts.lockById(ada.getId())).thenReturn(Optional.of(ada));
    when(memberships.findById(ada.getId()))
        .thenReturn(Optional.of(new PharmacyMembership(ada.getId(), pharmacyId)));
    StaffView samePhone =
        staff.updatePharmacyStaff(owner, ada.getId(), "9800000011", null, null, null, null);
    assertThat(samePhone.phone()).isEqualTo("+919800000011");
    when(accounts.existsByPhoneAndAccountType("+919800000099", "pharmacy")).thenReturn(false);
    StaffView changed =
        staff.updatePharmacyStaff(
            owner, ada.getId(), "9800000099", "Ada", "1234", List.of("users:read"), true);
    assertThat(changed.disabled()).isTrue();
    assertThat(
            staff
                .updatePharmacyStaff(owner, ada.getId(), null, null, null, List.of(), false)
                .disabled())
        .isFalse();
    assertThatThrownBy(
            () ->
                staff.updatePharmacyStaff(
                    owner, ada.getId(), null, null, null, List.of("nope"), null))
        .hasMessage("Permission key is invalid");
  }

  private static Principal owner(UUID pharmacyId, boolean disabled, String status) {
    return new Principal(
        UUID.randomUUID(),
        AccountKind.PHARMACY_OWNER,
        pharmacyId,
        disabled,
        false,
        status,
        List.of(),
        List.of());
  }
}
