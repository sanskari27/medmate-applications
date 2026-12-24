package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RecoveryCode;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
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
  private final SmsSender sms = mock(SmsSender.class);
  private final RecoveryCodeRepository recoveryCodes = mock(RecoveryCodeRepository.class);
  private PharmacyRepository pharmacies;
  private PharmacyPermissionRepository permissions;
  private StaffSubtypeRepository subtypes;
  private AuthService auth;

  @BeforeEach
  void setUp() {
    pharmacies = mock(PharmacyRepository.class);
    permissions = mock(PharmacyPermissionRepository.class);
    subtypes = mock(StaffSubtypeRepository.class);
    when(secrets.hash(any())).thenReturn("hash");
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
            new OutboundNotes(sms, mock(in.medmate.pharmacy.application.messages.SendLog.class)),
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            recoveryCodes,
            30);
    when(secrets.otpCode()).thenReturn("123456");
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
        .hasMessageStartingWith("PIN reset is not available. Staff: ask");
    when(accounts.existsByPhoneAndAccountType("+919800000001", "admin")).thenReturn(false);
    assertThat(auth.send("9800000001", "admin", "login", null).mode()).isEqualTo("otp");
  }

  @Test
  void aLoginWithANewPharmacyNumberSendsASignupCode() {
    assertThat(auth.send("9800000001", "pharmacy", "login", null).mode()).isEqualTo("signup");
    verify(commits)
        .openChallenge(eq("+919800000001"), eq("pharmacy"), eq("signup"), any(), any(), any());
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
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", " ", null))
        .hasMessage("Code was not accepted");
    when(secrets.matches("123456", "hash")).thenReturn(true);
    Account customer = new Account(UUID.randomUUID(), "+919800000001", "customer", null, NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.of(customer));
    when(directory.load(customer.getId()))
        .thenReturn(new Principal(customer.getId(), AccountKind.CUSTOMER, null));
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, customer));
    assertThat(auth.verify("9800000001", "customer", "login", "123456", null).accessToken())
        .isEqualTo("access");
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.empty());
    when(commits.createCustomer(any(), any(), any()))
        .thenThrow(new DataIntegrityViolationException("race"));
    when(accounts.findByPhoneAndAccountType("+919800000001", "customer"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of());
    assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", "123456", null))
        .hasMessage(IdentityCommits.WRONG_CODE);
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456", null))
        .hasMessage("Code was not accepted");
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "12", " ", null))
        .hasMessage("PIN must be 4 digits");
    assertThatThrownBy(() -> auth.pin("9800000001", "nope", "1234", null, null))
        .hasMessage("Account type is required");
    assertThatThrownBy(() -> auth.pin("9800000001", "customer", "1234", null, null))
        .hasMessage("PIN was not accepted.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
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
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
        .hasMessage("This pharmacy is restricted.");
    when(directory.load(owner.getId()))
        .thenReturn(new Principal(owner.getId(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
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
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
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
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
        .hasMessage("PIN was not accepted.");
    PinCredential credential = new PinCredential(owner.getId(), "hash", NOW);
    when(commits.claimPinAttempt(owner.getId(), NOW)).thenReturn(false);
    when(pins.findById(owner.getId())).thenReturn(Optional.of(credential));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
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
  void refreshAndSignOut() {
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
    when(commits.renew(any(), any(), any()))
        .thenThrow(ApiException.unauthorized("Session was not accepted."));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    when(commits.signOut(live.getFamilyId(), NOW)).thenReturn(0);
    assertThatThrownBy(() -> auth.signOut("token")).hasMessage("Session was not accepted.");
    when(commits.signOut(live.getFamilyId(), NOW)).thenReturn(1);
    auth.signOut("token");
    when(sessions.findById("sha")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> auth.signOut("token")).hasMessage("Session was not accepted.");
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
    when(directory.load(owner.getId()))
        .thenReturn(stopped(owner.getId(), AccountKind.PHARMACY_OWNER));
    assertThatThrownBy(() -> auth.send("9800000001", "pharmacy", "pin_reset", null))
        .hasMessageStartingWith("PIN reset is not available. Staff: ask");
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
        .hasMessageStartingWith("PIN reset is not available. Staff: ask");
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
        .hasMessageStartingWith("PIN reset is not available. Staff: ask");

    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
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

    assertThatThrownBy(() -> auth.verify("9800000001", "nope", "login", "123456", null))
        .hasMessage("Account type is required");
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "nope", "123456", null))
        .hasMessage("Purpose is required");
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "signup", "123456", null))
        .hasMessage("Signup is only for a pharmacy owner");
    assertThatThrownBy(() -> auth.verify("9800000001", "staff", "pin_reset", "123456", null))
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
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456", null))
        .hasMessage("Request a new code");
    OtpChallenge expired =
        new OtpChallenge(UUID.randomUUID(), "+919800000001", "customer", "login", "hash", NOW, 0);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "customer", "login"))
        .thenReturn(Optional.of(expired));
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", null, null))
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
    when(commits.openOwner(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    when(subtypes.findByAccountId(owner.getId()))
        .thenReturn(List.of(new StaffSubtypeRow(UUID.randomUUID(), owner.getId(), "compliance")));
    when(permissions.findByAccountId(owner.getId()))
        .thenReturn(
            List.of(new PharmacyPermission(UUID.randomUUID(), owner.getId(), "users:read")));
    assertThat(auth.verify("9800000001", "pharmacy", "signup", "123456", null).accessToken())
        .isEqualTo("access");
    Pharmacy pharmacy = new Pharmacy(pharmacyId, owner.getId(), NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pins.findById(owner.getId())).thenReturn(Optional.empty());
    assertThat(
            auth.verify("9800000001", "pharmacy", "signup", "123456", null).account().pharmacyId())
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
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456", null))
        .hasMessage("This pharmacy is restricted.");
    Account staff = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", null, NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(staff));
    when(directory.load(staff.getId()))
        .thenReturn(stopped(staff.getId(), AccountKind.PHARMACY_STAFF));
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456", null))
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
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "pin_reset", "123456", null))
        .hasMessage("Code was not accepted");
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.verify("9800000001", "pharmacy", "pin_reset", "123456", null).expiresIn())
        .isEqualTo(900);

    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    when(accounts.findByPhoneAndAccountTypeIn(any(), any())).thenReturn(List.of(admin));
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "admin", "login"))
        .thenReturn(Optional.of(login));
    when(accounts.findByPhoneAndAccountType("+919800000001", "admin"))
        .thenReturn(Optional.of(admin));
    when(directory.load(admin.getId()))
        .thenReturn(new Principal(admin.getId(), AccountKind.ADMIN, null));
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, admin));
    assertThat(auth.verify("9800000001", "platform", "login", "123456", null).accessToken())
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
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, rider));
    assertThat(auth.verify("9800000003", "rider", "login", "123456", null).accessToken())
        .isEqualTo("access");
    when(commits.createCustomer(any(), any(), any()))
        .thenThrow(new DataIntegrityViolationException("race"));
    when(accounts.findByPhoneAndAccountType("+919800000003", "rider"))
        .thenReturn(Optional.empty(), Optional.of(rider));
    assertThat(auth.verify("9800000003", "rider", "login", "123456", null).accessToken())
        .isEqualTo("access");

    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.empty());
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(Optional.of(login));
    assertThatThrownBy(() -> auth.verify("9800000001", "pharmacy", "login", "123456", null))
        .hasMessage("Code was not accepted");

    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_STAFF, pharmacyId));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
        .hasMessage("PIN was not accepted.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(staff));
    when(directory.load(staff.getId()))
        .thenReturn(stopped(staff.getId(), AccountKind.PHARMACY_STAFF));
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
        .hasMessage("PIN was not accepted.");
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    PinCredential wrong = new PinCredential(owner.getId(), "hash", NOW);
    when(commits.claimPinAttempt(owner.getId(), NOW)).thenReturn(true);
    when(pins.findById(owner.getId())).thenReturn(Optional.of(wrong));
    when(secrets.matches("1234", "hash")).thenReturn(false);
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", null, null))
        .hasMessage("PIN was not accepted.");
    when(secrets.matches("1234", "hash")).thenReturn(true);
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.pin("9800000001", "pharmacy", "1234", " ", null).accessToken())
        .isEqualTo("access");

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
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(stopped(owner.getId(), AccountKind.PHARMACY_STAFF));
    assertThatThrownBy(() -> auth.refresh("token")).hasMessage("Session was not accepted.");
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(commits.renew(any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("next", "refresh", 900, owner));
    assertThat(auth.refresh("token").accessToken()).isEqualTo("next");

    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(approved(owner.getId(), AccountKind.PHARMACY_OWNER, pharmacyId));
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(Optional.of(login));
    when(commits.issue(any(), any(), any(), any()))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, owner));
    assertThat(auth.verify("9800000001", "pharmacy", "login", "123456", null).accessToken())
        .isEqualTo("access");
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(secrets.matches("1234", "hash")).thenReturn(true);
    assertThat(auth.pin("9800000001", "pharmacy", "1234", null, null).accessToken())
        .isEqualTo("access");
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
    assertThatThrownBy(() -> auth.pin("9800000001", "pharmacy", "1234", "10.0.0.2", null))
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
    assertThatThrownBy(() -> auth.verify("9800000001", "customer", "login", "123456", null))
        .hasMessage("Request a new code");
  }

  /** Nothing changes for a shop: its owner still gets in to read why the account is blocked. */
  @Test
  void aBlockedOwnerStillSignsIn() {
    Account owner = new Account(UUID.randomUUID(), "+919800000001", "pharmacy", "Ada", NOW);
    when(accounts.findByPhoneAndAccountType("+919800000001", "pharmacy"))
        .thenReturn(Optional.of(owner));
    when(accounts.findById(owner.getId())).thenReturn(Optional.of(owner));
    when(directory.load(owner.getId()))
        .thenReturn(stopped(owner.getId(), AccountKind.PHARMACY_OWNER));
    when(pins.findById(owner.getId()))
        .thenReturn(Optional.of(new PinCredential(owner.getId(), "hash", NOW)));
    when(secrets.matches(any(), any())).thenReturn(true);
    when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "pharmacy", "login"))
        .thenReturn(
            Optional.of(
                new OtpChallenge(
                    UUID.randomUUID(),
                    "+919800000001",
                    "pharmacy",
                    "login",
                    "hash",
                    NOW.plusSeconds(60),
                    0)));
    when(sessions.findById("sha"))
        .thenReturn(Optional.of(new RefreshSession("sha", owner.getId(), NOW.plusSeconds(30))));
    IdentityCommits.Issued issued = new IdentityCommits.Issued("access", "refresh", 900, owner);
    when(commits.issue(any(), any(), any(), any())).thenReturn(issued);
    when(commits.renew(any(), any(), any())).thenReturn(issued);
    assertThat(auth.verify("9800000001", "pharmacy", "login", "123456", null).accessToken())
        .isEqualTo("access");
    assertThat(auth.pin("9800000001", "pharmacy", "1234", null, null).accessToken())
        .isEqualTo("access");
    assertThat(auth.refresh("token").accessToken()).isEqualTo("access");
  }

  /** 01 AC-12, and the end of an access: no code leaves for somebody who may not enter. */
  @Test
  void aStoppedPersonGetsTheSameAnswerAndNoCode() {
    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    when(accounts.findByPhoneAndAccountTypeIn("+919800000001", List.of("admin", "staff")))
        .thenReturn(List.of(admin));
    admin.suspend(NOW.plusSeconds(1));
    assertThat(auth.send("9800000001", "platform", "login", null).mode()).isEqualTo("otp");
    admin.enable();
    admin.setDisabled(true);
    assertThat(auth.send("9800000001", "platform", "login", null).mode()).isEqualTo("otp");
    verify(commits, never()).openChallenge(any(), any(), any(), any(), any(), any());
    admin.enable();
    auth.send("9800000001", "platform", "login", null);
    verify(commits).openChallenge(any(), any(), any(), any(), any(), any());
  }

  /** Fix round 1, minor 8: a stranger must not find out which numbers belong to staff. */
  @Test
  void theAnswerToACodeRequestSaysNothingAboutTheNumber() {
    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    List<List<Account>> people = List.of(List.of(), List.of(admin));
    for (List<Account> found : people) {
      when(accounts.findByPhoneAndAccountTypeIn("+919800000001", List.of("admin", "staff")))
          .thenReturn(found);
      when(commits.admit(any(), any())).thenReturn(true);
      assertThat(auth.send("9800000001", "platform", "login", "ip").mode()).isEqualTo("otp");
      // The limits are counted before anybody looks who it is.
      when(commits.admit(any(), any())).thenReturn(false);
      assertThatThrownBy(() -> auth.send("9800000001", "platform", "login", "ip"))
          .hasMessage("Too many codes were sent.");
      when(commits.admit(any(), any())).thenReturn(true, false);
      assertThatThrownBy(() -> auth.send("9800000001", "platform", "login", "ip"))
          .hasMessage("Too many codes were sent.");
    }
    // One slow hash for each request that is not refused, also for the stranger.
    verify(secrets, times(2)).hash("123456");
    // The codes of a customer with the same number are counted apart.
    verify(commits, never()).admit(eq(new SendLimit("phone:+919800000001", 5)), any());
    verify(commits, never()).admit(eq(new SendLimit("ip:ip", 30)), any());

    // When the provider refuses the SMS, only the logs say so.
    when(commits.admit(any(), any())).thenReturn(true);
    doThrow(new IllegalStateException("down")).when(sms).send(any(), any(), any());
    assertThat(auth.send("9800000001", "platform", "login", null).mode()).isEqualTo("otp");
    assertThatThrownBy(() -> auth.send("9800000001", "customer", "login", null))
        .hasMessage("OTP could not be sent.");
  }

  /** Fix round 2: the code, its age, its tries and the number itself are all refused alike. */
  @Test
  void aWrongCodeSaysNothingAboutTheNumber() {
    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    when(accounts.findByPhoneAndAccountTypeIn("+919800000001", List.of("admin", "staff")))
        .thenReturn(List.of(), List.of(admin));
    when(secrets.matches("123456", "stored")).thenReturn(true);
    // Nobody has the number, and then nobody asked for a code.
    for (int at = 0; at < 2; at++) {
      assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", "123456", null))
          .hasMessage(IdentityCommits.WRONG_CODE);
    }
    verify(secrets, times(2)).matches("123456", "hash");
    for (OtpChallenge challenge :
        List.of(
            new OtpChallenge(UUID.randomUUID(), "+91", "admin", "login", "stored", NOW, 0),
            new OtpChallenge(
                UUID.randomUUID(), "+91", "admin", "login", "stored", NOW.plusSeconds(60), 5),
            new OtpChallenge(
                UUID.randomUUID(), "+91", "admin", "login", "other", NOW.plusSeconds(60), 0))) {
      when(challenges.findByPhoneAndAccountTypeAndPurpose("+919800000001", "admin", "login"))
          .thenReturn(Optional.of(challenge));
      assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", "123456", null))
          .hasMessage(IdentityCommits.WRONG_CODE);
      assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", null, null))
          .hasMessage(IdentityCommits.WRONG_CODE);
    }
    when(commits.claimOtpAttempt(any())).thenReturn(false);
    assertThatThrownBy(() -> auth.verify("9800000001", "platform", "login", "123456", null))
        .hasMessage(IdentityCommits.WRONG_CODE);
  }

  /** 01 AC-12: every refusal looks the same and compares one slow hash. */
  @Test
  void aRecoveryCodeSaysNothingAboutTheNumber() {
    Account admin = new Account(UUID.randomUUID(), "+919800000001", "admin", null, NOW);
    RecoveryCode code = new RecoveryCode(admin.getId(), 3, "stored", NOW);
    String typed = "3-K7QF9-XWM2P";
    assertThatThrownBy(() -> auth.recover("9800000001", "nonsense", "ip", null))
        .hasMessage("Code was not accepted");
    assertThatThrownBy(() -> auth.recover("9800000001", typed, "ip", null))
        .hasMessage("Code was not accepted");
    verify(secrets).matches("K7QF9XWM2P", "hash");
    when(accounts.findByPhoneAndAccountType("+919800000001", "admin"))
        .thenReturn(Optional.of(admin));
    assertThatThrownBy(() -> auth.recover("9800000001", typed, "ip", null))
        .hasMessage("Code was not accepted");
    when(recoveryCodes.findByAccountIdAndPosition(admin.getId(), (short) 3))
        .thenReturn(Optional.of(code));
    assertThatThrownBy(() -> auth.recover("9800000001", typed, "ip", null))
        .hasMessage("Code was not accepted");
    verify(secrets).matches("K7QF9XWM2P", "stored");
    when(secrets.matches("K7QF9XWM2P", "stored")).thenReturn(true);
    when(directory.load(admin.getId()))
        .thenReturn(new Principal(admin.getId(), AccountKind.ADMIN, null));
    when(commits.recover(admin, code.getId(), NOW, "Chrome on Windows"))
        .thenReturn(new IdentityCommits.Issued("access", "refresh", 900, admin));
    String agent = "Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/143.0 Safari/537.36";
    assertThat(auth.recover("9800000001", typed, "ip", agent).accessToken()).isEqualTo("access");
  }

  @Test
  void recoveryTriesAreLimitedByAddressAndByNumber() { // 01 ACC-13
    when(commits.admit(any(), any())).thenReturn(false);
    assertThatThrownBy(() -> auth.recover("9800000001", "3-K7QF9-XWM2P", "ip", null))
        .hasMessage("Too many tries. Try again in 15 minutes.");
    when(commits.admit(any(), any())).thenReturn(true, false);
    assertThatThrownBy(() -> auth.recover("9800000001", "3-K7QF9-XWM2P", "ip", null))
        .hasMessage("Too many tries. Try again in 15 minutes.");
    verify(secrets, never()).matches(any(), any());
  }

  /** As the directory answers for somebody who may not act now. */
  private static Principal stopped(UUID accountId, AccountKind kind) {
    return new Principal(
        accountId, kind, UUID.randomUUID(), true, false, "approved", List.of(), List.of());
  }

  private static Principal approved(UUID accountId, AccountKind kind, UUID pharmacyId) {
    return new Principal(
        accountId, kind, pharmacyId, false, false, "approved", List.of(), List.of());
  }
}
