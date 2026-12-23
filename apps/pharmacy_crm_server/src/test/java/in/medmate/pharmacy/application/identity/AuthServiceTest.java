package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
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

class AuthServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final OtpChallengeRepository challenges = mock(OtpChallengeRepository.class);
  private final PinCredentialRepository pins = mock(PinCredentialRepository.class);
  private final RefreshSessionRepository sessions = mock(RefreshSessionRepository.class);
  private final AccountDirectory directory = mock(AccountDirectory.class);
  private final SecretHasher secrets = mock(SecretHasher.class);
  private final IdentityCommits commits = mock(IdentityCommits.class);
  private PharmacyRepository pharmacies;
  private PharmacyPermissionRepository permissions;
  private StaffSubtypeRepository subtypes;
  private AuthService auth;

  @BeforeEach
  void setUp() {
    pharmacies = mock(PharmacyRepository.class);
    permissions = mock(PharmacyPermissionRepository.class);
    subtypes = mock(StaffSubtypeRepository.class);
    auth =
        new AuthService(
            accounts,
            pharmacies,
            permissions,
            subtypes,
            challenges,
            pins,
            sessions,
            directory,
            secrets,
            commits,
            new AccountViews(),
            new OutboundNotes(
                mock(in.medmate.pharmacy.application.identity.ports.SmsSender.class),
                mock(in.medmate.pharmacy.application.identity.ports.MailSender.class)),
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            "secret",
            30);
    when(secrets.otpCode()).thenReturn("123456");
    when(secrets.hash(any())).thenReturn("hash");
    when(secrets.sha256(any())).thenReturn("sha");
    when(challenges.findByPhoneAndAccountTypeAndPurpose(any(), any(), any()))
        .thenReturn(Optional.empty());
    when(commits.claimOtpAttempt(any())).thenReturn(true);
    when(commits.claimPinAttempt(any(), any())).thenReturn(true);
    when(commits.admit(any(), any())).thenReturn(true);
  }

  @Test
  void sendRejectsBadInputAndHidesUnknownAccounts() {
    assertThatThrownBy(() -> auth.send("12", "customer", "login", null))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> auth.send("9800000001", "nope", "login", " "))
        .hasMessage("Account type is required");
    assertThatThrownBy(() -> auth.send("9800000001", "customer", "nope", null))
        .hasMessage("Purpose is required");
    assertThatThrownBy(() -> auth.send("9800000001", "platform", "signup", null))
        .hasMessage("Signup is only for a pharmacy owner");
    assertThatThrownBy(() -> auth.send("9800000001", "platform", "pin_reset", null))
        .hasMessage("PIN reset is only for a pharmacy owner");
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of());
    assertThat(auth.send("9800000001", "platform", "login", null).mode()).isEqualTo("otp");
    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    Account staff = new Account(UUID.randomUUID(), "+919800000001", "staff", null, NOW);
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of(admin, staff));
    assertThat(auth.send("9800000001", "platform", "login", "").mode()).isEqualTo("otp");
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of(admin));
    assertThat(auth.send("9800000001", "platform", "login", "127.0.0.1").mode()).isEqualTo("otp");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(true);
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "signup", null))
        .hasMessage("A pharmacy account already exists for this phone");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(false);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "pin_reset", null))
        .hasMessage("PIN reset is not available");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "admin")).thenReturn(false);
    assertThat(auth.send("9800000001", "admin", "login", null).mode()).isEqualTo("otp");
  }

  @Test
  void verifyAndPinCoverTheRejections() {
    OtpChallenge challenge =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "customer",
            "login",
            "hash",
            NOW.plusSeconds(60),
            0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "customer", "login"))
        .thenReturn(Optional.of(challenge));
    when(secrets.matches("000000", "hash")).thenReturn(false);
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", " "))
        .hasMessage("Code was not accepted");
    when(secrets.matches("123456", "hash")).thenReturn(true);
    Account customer = new Account(UUID.randomUUID(), "+919800000001", "customer", null, NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.of(customer));
    when(directory.load(customer.getId()))
        .thenReturn(new Principal(customer.getId(), AccountKind.CUSTOMER, null));
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, customer));
    assertThat(auth.verify("9800000001", "customer", "login", "123456").accessToken())
        .isEqualTo("access");
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.empty());
    when(commits.createCustomer(any(), any(), any()))
        .thenThrow(new DataIntegrityViolationException("race"));
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456"))
        .isInstanceOf(DataIntegrityViolationException.class);
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of());
    assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", "123456"))
        .hasMessage("Code was not accepted");
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456"))
        .hasMessage("Code was not accepted");
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "12", " "))
        .hasMessage("PIN must be 4 digits");
    assertThatThrownBy(() -> auth.pin("9800000001", "nope", "1234", null))
        .hasMessage("Account type is required");
    assertThatThrownBy(() -> auth.pin("9800000001", "customer", "1234", null))
        .hasMessage("PIN was not accepted.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    Account owner = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", null, NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_STAFF,
                UUID.randomUUID(),
                false,
                true,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("This pharmacy is restricted.");
    when(directory.load(owner.getId()))
        .thenReturn(new Principal(owner.getId(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                UUID.randomUUID(),
                false,
                false,
                "incomplete",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                UUID.randomUUID(),
                false,
                false,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    PinCredential credential = new PinCredential(owner.getId(), "hash", NOW);
    when(commits.claimPinAttempt(owner.getId(), NOW)).thenReturn(false);
    when(pins.findById(owner.getId())).thenReturn(Optional.of(credential));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    assertThatThrownBy(
            () -> auth.setPin(new Principal(owner.getId(), AccountKind.CUSTOMER, null), "12", null))
        .hasMessage("PIN must be 4 digits");
    assertThatThrownBy(
            () ->
                auth.setPin(
                    new Principal(
                        owner.getId(),
                        AccountKind.PHARMACY_OWNER,
                        UUID.randomUUID(),
                        true,
                        false,
                        "approved",
                        List.of(),
                        List.of()),
                    "1234",
                    null))
        .hasMessage("PIN can be set after the pharmacy is approved");
    when(accounts.findById(owner.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                auth.setPin(
                    new Principal(
                        owner.getId(),
                        AccountKind.PHARMACY_OWNER,
                        UUID.randomUUID(),
                        false,
                        false,
                        "approved",
                        List.of(),
                        List.of()),
                    "1234",
                    null))
        .hasMessage("Session was not accepted.");
  }

  @Test
  void refreshSignOutAndBootstrap() {
    assertThatThrownBy(() -> auth.refresh(" ")).hasMessage("Session was not accepted.");
    when(sessions.findById("sha")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    Account owner = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", null, NOW);
    RefreshSession expired = new RefreshSession("sha", owner.getId(), NOW.minusSeconds(1));
    when(sessions.findById("sha")).thenReturn(Optional.of(expired));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    RefreshSession live = new RefreshSession("sha", owner.getId(), NOW.plusSeconds(30));
    when(sessions.findById("sha")).thenReturn(Optional.of(live));
    when(accounts.findById(owner.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_STAFF,
                UUID.randomUUID(),
                true,
                false,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_STAFF,
                UUID.randomUUID(),
                false,
                true,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("This pharmacy is restricted.");
    when(directory.load(owner.getId()))
        .thenReturn(new Principal(owner.getId(), AccountKind.PHARMACY_OWNER, UUID.randomUUID()));
    when(commits.revoke("sha", NOW)).thenReturn(0);
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    assertThatThrownBy(() -> auth.signOut("token")).hasMessage("Session was not accepted.");
    when(commits.revoke("sha", NOW)).thenReturn(1);
    auth.signOut("token");
    assertThatThrownBy(() -> auth.bootstrap("nope", "9800000001"))
        .hasMessage("Sign in to continue.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "admin"))
        .thenReturn(
            Optional.of(new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW)));
    assertThat(auth.bootstrap("Bearer secret", "9800000001").created()).isFalse();
    when(accounts.findByPhoneAndAccountType("+919800000001", "admin")).thenReturn(Optional.empty());
    when(accounts.existsByPhoneAndAccountType("+919800000001", "staff")).thenReturn(false);
    when(accounts.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("race"));
    assertThatThrownBy(() -> auth.bootstrap("Bearer secret", "9800000001"))
        .hasMessage("A staff account already exists for this phone");
  }

  @Test
  void sendVerifyPinAndSessionSucceed() throws Exception {
    assertThat(auth.send("9800000001", "pharmacy", "signup", null).mode()).isEqualTo("otp");
    assertThat(auth.send("9800000001", "pharmacy", "signup", " ").mode()).isEqualTo("otp");
    OtpChallenge existing =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "pharmacy",
            "signup",
            "hash",
            NOW.plusSeconds(30),
            1);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "signup"))
        .thenReturn(Optional.of(existing));
    assertThat(auth.send("9800000001", "pharmacy", "signup", "10.0.0.2").mode()).isEqualTo("otp");

    Account owner = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", "Ada", NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                UUID.randomUUID(),
                false,
                false,
                "approved",
                List.of(),
                List.of()));
    assertThat(auth.send("9800000001", "pharmacy", "pin-reset", null).mode()).isEqualTo("otp");
    owner.setDisabled(true);
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "pin_reset", null))
        .hasMessage("PIN reset is not available");
    owner.setDisabled(false);
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_STAFF,
                UUID.randomUUID(),
                false,
                false,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "pin_reset", null))
        .hasMessage("PIN reset is not available");
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                UUID.randomUUID(),
                false,
                false,
                "incomplete",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "pin_reset", null))
        .hasMessage("PIN reset is not available");

    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(false);
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "login", null))
        .hasMessage("No account uses this phone number. Sign up to continue.");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(true);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    assertThat(auth.send("9800000001", "pharmacy", "login", null).mode()).isEqualTo("otp");
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(true);
    UUID pharmacyId = UUID.randomUUID();
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    assertThat(auth.send("9800000001", "pharmacy", "login", null).mode()).isEqualTo("pin");
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThat(auth.send("9800000001", "pharmacy", "login", null).mode()).isEqualTo("pin");
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.CUSTOMER,
                pharmacyId,
                false,
                false,
                "approved",
                List.of(),
                List.of()));
    assertThat(auth.send("9800000001", "pharmacy", "login", "10.0.0.8").mode()).isEqualTo("otp");
    assertThat(auth.send("9800000002", "customer", "login", null).mode()).isEqualTo("otp");
    assertThat(auth.send("9800000003", "rider", "login", null).mode()).isEqualTo("otp");

    assertThatThrownBy(() -> auth.verify("9800000001", "nope", "login", "123456"))
        .hasMessage("Account type is required");
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "nope", "123456"))
        .hasMessage("Purpose is required");
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "signup", "123456"))
        .hasMessage("Signup is only for a pharmacy owner");
    assertThatThrownBy(() -> auth.verify("9800000001", "staff", "pin_reset", "123456"))
        .hasMessage("PIN reset is only for a pharmacy owner");

    OtpChallenge tooMany =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "customer",
            "login",
            "hash",
            NOW.plusSeconds(60),
            5);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "customer", "login"))
        .thenReturn(Optional.of(tooMany));
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456"))
        .hasMessage("Request a new code");
    OtpChallenge expired =
        new OtpChallenge(UUID.randomUUID(), "+919800000001", "customer", "login", "hash", NOW, 0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "customer", "login"))
        .thenReturn(Optional.of(expired));
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", null))
        .hasMessage("Code has expired");

    OtpChallenge signup =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "pharmacy",
            "signup",
            "hash",
            NOW.plusSeconds(60),
            0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "signup"))
        .thenReturn(Optional.of(signup));
    when(secrets.matches("123456", "hash")).thenReturn(true);
    when(commits.openOwner(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    when(subtypes.findByAccountId(owner.getId()))
        .thenReturn(List.of(new StaffSubtypeRow(UUID.randomUUID(), owner.getId(), "compliance")));
    when(permissions.findByAccountId(owner.getId()))
        .thenReturn(
            List.of(new PharmacyPermission(UUID.randomUUID(), owner.getId(), "users:read")));
    assertThat(auth.verify("9800000001", "pharmacy", "signup", "123456").accessToken())
        .isEqualTo("access");
    Pharmacy pharmacy = new Pharmacy(pharmacyId, owner.getId(), NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
    assertThat(auth.verify("9800000001", "pharmacy", "signup", "123456").account().pharmacyId())
        .isEqualTo(pharmacyId);

    OtpChallenge login =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "pharmacy",
            "login",
            "hash",
            NOW.plusSeconds(60),
            0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(Optional.of(login));
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                pharmacyId,
                false,
                true,
                "approved",
                List.of(),
                List.of()));
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456"))
        .hasMessage("This pharmacy is restricted.");
    Account staff = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", null, NOW);
    staff.setDisabled(true);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(staff));
    when(directory.load(staff.getId()))
        .thenReturn(approved(staff.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456"))
        .hasMessage("Code was not accepted");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    OtpChallenge reset =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "pharmacy",
            "pin_reset",
            "hash",
            NOW.plusSeconds(60),
            0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "pin_reset"))
        .thenReturn(Optional.of(reset));
    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "pin_reset", "123456"))
        .hasMessage("Code was not accepted");
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.verify("9800000001", "pharmacy", "pin_reset", "123456").expiresIn())
        .isEqualTo(900);

    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of(admin));
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "admin", "login"))
        .thenReturn(Optional.of(login));
    when(accounts.findByPhoneAndAccountType("+919800000001", "admin"))
        .thenReturn(Optional.of(admin));
    when(directory.load(admin.getId()))
        .thenReturn(new Principal(admin.getId(), AccountKind.ADMIN, null));
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, admin));
    assertThat(auth.verify("9800000001", "platform", "login", "123456").accessToken())
        .isEqualTo("access");

    Account rider = new Account(UUID.randomUUID(), "+919800000003", "rider", null, NOW);
    when(accounts.findByPhoneAndAccountType("+919800000003", "rider")).thenReturn(Optional.empty());
    when(commits.createCustomer("+919800000003", "rider", NOW)).thenReturn(rider);
    when(directory.load(rider.getId()))
        .thenReturn(new Principal(rider.getId(), AccountKind.RIDER, null));
    OtpChallenge riderCode =
        new OtpChallenge(
            UUID.randomUUID(), "+919800000003", "rider", "login", "hash", NOW.plusSeconds(60), 0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000003", "rider", "login"))
        .thenReturn(Optional.of(riderCode));
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, rider));
    assertThat(auth.verify("9800000003", "rider", "login", "123456").accessToken())
        .isEqualTo("access");
    when(commits.createCustomer(any(), any(), any()))
        .thenThrow(new DataIntegrityViolationException("race"));
    when(accounts.findByPhoneAndAccountType("+919800000003", "rider"))
        .thenReturn(Optional.empty(), Optional.of(rider));
    assertThat(auth.verify("9800000003", "rider", "login", "123456").accessToken())
        .isEqualTo("access");

    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.empty());
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(Optional.of(login));
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456"))
        .hasMessage("Code was not accepted");

    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    owner.setDisabled(false);
    staff.setDisabled(true);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(staff));
    when(directory.load(staff.getId()))
        .thenReturn(approved(staff.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    PinCredential wrong = new PinCredential(owner.getId(), "hash", NOW);
    when(commits.claimPinAttempt(owner.getId(), NOW)).thenReturn(true);
    when(pins.findById(owner.getId())).thenReturn(Optional.of(wrong));
    when(secrets.matches("1234", "hash")).thenReturn(false);
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null))
        .hasMessage("PIN was not accepted.");
    when(secrets.matches("1234", "hash")).thenReturn(true);
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.pin("9800000001", "pharmacy", "1234", " ").accessToken()).isEqualTo("access");

    assertThatThrownBy(
            () ->
                auth.setPin(new Principal(owner.getId(), AccountKind.CUSTOMER, null), "1234", null))
        .hasMessage("PIN can be set after the pharmacy is approved");
    assertThatThrownBy(
            () ->
                auth.setPin(
                    new Principal(
                        owner.getId(),
                        AccountKind.PHARMACY_OWNER,
                        pharmacyId,
                        false,
                        false,
                        "incomplete",
                        List.of(),
                        List.of()),
                    "1234",
                    null))
        .hasMessage("PIN can be set after the pharmacy is approved");
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    assertThat(
            auth.setPin(
                    approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId), "1234", " ")
                .displayName())
        .isEqualTo("Ada");

    RefreshSession revoked = new RefreshSession("sha", owner.getId(), NOW.plusSeconds(30));
    var revokedField = RefreshSession.class.getDeclaredField("revoked");
    revokedField.setAccessible(true);
    revokedField.set(revoked, true);
    when(sessions.findById("sha")).thenReturn(Optional.of(revoked));
    assertThatThrownBy(() -> auth.refresh(null)).hasMessage("Session was not accepted.");
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    RefreshSession live = new RefreshSession("sha", owner.getId(), NOW.plusSeconds(30));
    when(sessions.findById("sha")).thenReturn(Optional.of(live));
    owner.setDisabled(true);
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(commits.revoke("sha", NOW)).thenReturn(1);
    when(commits.renew(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("next", "refresh", 900, owner));
    assertThat(auth.refresh("token").accessToken()).isEqualTo("next");

    when(accounts.findByPhoneAndAccountType("+919800000004", "admin")).thenReturn(Optional.empty());
    when(accounts.existsByPhoneAndAccountType("+919800000004", "staff")).thenReturn(true);
    assertThatThrownBy(() -> auth.bootstrap("Bearer secret", "9800000004"))
        .hasMessage("A staff account already exists for this phone");
    when(accounts.existsByPhoneAndAccountType("+919800000004", "staff")).thenReturn(false);
    when(accounts.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    assertThat(auth.bootstrap("Bearer secret", "9800000004").created()).isTrue();

    owner.setDisabled(true);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(Optional.of(login));
    when(commits.issue(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.verify("9800000001", "pharmacy", "login", "123456").accessToken())
        .isEqualTo("access");
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(secrets.matches("1234", "hash")).thenReturn(true);
    assertThat(auth.pin("9800000001", "pharmacy", "1234", null).accessToken()).isEqualTo("access");
    when(directory.load(owner.getId()))
        .thenReturn(
            new Principal(
                owner.getId(),
                AccountKind.PHARMACY_OWNER,
                pharmacyId,
                false,
                false,
                "incomplete",
                List.of(),
                List.of()));
    when(accounts.existsByPhoneAndAccountType("+919800000001", "pharmacy")).thenReturn(true);
    assertThat(auth.send("9800000001", "pharmacy", "login", null).mode()).isEqualTo("otp");
  }

  @Test
  void limitsRefuseTheCall() {
    when(commits.admit(any(), any())).thenReturn(false);
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", "10.0.0.2"))
        .hasMessage("Too many PIN attempts. Try again later.");
    OtpChallenge challenge =
        new OtpChallenge(
            UUID.randomUUID(),
            "+919800000001",
            "customer",
            "login",
            "hash",
            NOW.plusSeconds(60),
            4);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "customer", "login"))
        .thenReturn(Optional.of(challenge));
    when(secrets.matches("123456", "hash")).thenReturn(true);
    when(commits.claimOtpAttempt(challenge.getId())).thenReturn(false);
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456"))
        .hasMessage("Request a new code");
  }

  private static Principal approved(UUID accountId, AccountKind kind, UUID pharmacyId) {
    return new Principal(
        accountId, kind, pharmacyId, false, false, "approved", List.of(), List.of());
  }
}
