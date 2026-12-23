package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.AccountView;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RefreshSession;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  public record OtpMode(String mode) {}

  public record Session(
      String accessToken, String refreshToken, long expiresIn, AccountView account) {}

  public record BootstrapResult(UUID accountId, boolean created) {}

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final PharmacyPermissionRepository permissions;
  private final StaffSubtypeRepository subtypes;
  private final OtpChallengeRepository challenges;
  private final PinCredentialRepository pins;
  private final RefreshSessionRepository sessions;
  private final AccountDirectory directory;
  private final SecretHasher secrets;
  private final IdentityCommits commits;
  private final AccountViews views;
  private final OutboundNotes notes;
  private final AppClock clock;
  private final String bootstrapToken;
  private final int otpIpSendCap;

  public AuthService(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      PharmacyPermissionRepository permissions,
      StaffSubtypeRepository subtypes,
      OtpChallengeRepository challenges,
      PinCredentialRepository pins,
      RefreshSessionRepository sessions,
      AccountDirectory directory,
      SecretHasher secrets,
      IdentityCommits commits,
      AccountViews views,
      OutboundNotes notes,
      AppClock clock,
      @Value("${app.security.bootstrap-token:}") String bootstrapToken,
      @Value("${app.security.otp-ip-send-cap:30}") int otpIpSendCap) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.permissions = permissions;
    this.subtypes = subtypes;
    this.challenges = challenges;
    this.pins = pins;
    this.sessions = sessions;
    this.directory = directory;
    this.secrets = secrets;
    this.commits = commits;
    this.views = views;
    this.notes = notes;
    this.clock = clock;
    this.bootstrapToken = bootstrapToken;
    this.otpIpSendCap = otpIpSendCap;
  }

  public OtpMode send(String phoneRaw, String typeRaw, String purposeRaw, String clientIp) {
    String phone = phone(phoneRaw);
    String type = AuthRules.accountType(typeRaw);
    if (type == null) {
      throw ApiException.badRequest("Account type is required");
    }
    String purpose = AuthRules.purpose(purposeRaw);
    if (purpose == null) {
      throw ApiException.badRequest("Purpose is required");
    }
    if ("signup".equals(purpose) && !"pharmacy".equals(type)) {
      throw ApiException.badRequest("Signup is only for a pharmacy owner");
    }
    if ("pin_reset".equals(purpose) && !"pharmacy".equals(type)) {
      throw ApiException.badRequest("PIN reset is only for a pharmacy owner");
    }
    if ("platform".equals(type)) {
      List<Account> rows = accounts.findByPhoneAndAccountTypeIn(phone, List.of("admin", "staff"));
      if (rows.size() != 1) {
        return new OtpMode("otp");
      }
      return dispatch(phone, rows.get(0).getAccountType(), "login", clientIp);
    }
    if ("signup".equals(purpose)) {
      if (accounts.existsByPhoneAndAccountType(phone, "pharmacy")) {
        throw ApiException.conflict("A pharmacy account already exists for this phone");
      }
      return dispatch(phone, "pharmacy", purpose, clientIp);
    }
    if ("pin_reset".equals(purpose)) {
      if (!pinResetAllowed(phone)) {
        throw ApiException.badRequest("PIN reset is not available");
      }
      return dispatch(phone, "pharmacy", purpose, clientIp);
    }
    if (pinInstead(phone, type)) {
      return new OtpMode("pin");
    }
    if (!("customer".equals(type) || "rider".equals(type))
        && !accounts.existsByPhoneAndAccountType(phone, type)) {
      if ("pharmacy".equals(type)) {
        throw ApiException.notFound("No account uses this phone number. Sign up to continue.");
      }
      return new OtpMode("otp");
    }
    return dispatch(phone, type, purpose, clientIp);
  }

  public Session verify(String phoneRaw, String typeRaw, String purposeRaw, String code) {
    String phone = phone(phoneRaw);
    String type = AuthRules.accountType(typeRaw);
    if (type == null) {
      throw ApiException.badRequest("Account type is required");
    }
    String purpose = AuthRules.purpose(purposeRaw);
    if (purpose == null) {
      throw ApiException.badRequest("Purpose is required");
    }
    if ("signup".equals(purpose) && !"pharmacy".equals(type)) {
      throw ApiException.badRequest("Signup is only for a pharmacy owner");
    }
    if ("pin_reset".equals(purpose) && !"pharmacy".equals(type)) {
      throw ApiException.badRequest("PIN reset is only for a pharmacy owner");
    }
    String storedType = type;
    if ("platform".equals(type)) {
      List<Account> rows = accounts.findByPhoneAndAccountTypeIn(phone, List.of("admin", "staff"));
      if (rows.size() != 1) {
        throw ApiException.unauthorized("Code was not accepted");
      }
      storedType = rows.get(0).getAccountType();
    }
    OtpChallenge challenge =
        challenges.findByPhoneAndAccountTypeAndPurpose(phone, storedType, purpose).orElse(null);
    if (challenge == null) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    boolean matches =
        code != null && !code.isBlank() && secrets.matches(code.trim(), challenge.getCodeHash());
    AuthRules.Verdict verdict =
        AuthRules.judge(
            challenge.getAttempts(), challenge.getExpiresAt(), matches, clock.instant());
    if (verdict == AuthRules.Verdict.EXPIRED) {
      throw ApiException.unauthorized("Code has expired");
    }
    if (verdict == AuthRules.Verdict.TOO_MANY || !commits.claimOtpAttempt(challenge.getId())) {
      throw ApiException.unauthorized("Request a new code");
    }
    if (verdict == AuthRules.Verdict.MISMATCH) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    if ("signup".equals(purpose)) {
      return session(commits.openOwner(phone, challenge.getId(), clock.instant()));
    }
    Account account = resolve(phone, storedType);
    Principal principal = directory.load(account.getId());
    if (principal.pharmacyRestricted()) {
      throw ApiException.unauthorized("This pharmacy is restricted.");
    }
    if (account.isDisabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    if ("pin_reset".equals(purpose) && !pinResetAllowed(phone)) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    return session(commits.issue(account, challenge.getId(), clock.instant()));
  }

  public Session pin(String phoneRaw, String typeRaw, String pin, String clientIp) {
    String phone = phone(phoneRaw);
    if (clientIp != null
        && !clientIp.isBlank()
        && !commits.admit(
            new SendLimit("ip:pin:" + clientIp, AuthRules.IP_PIN_CAP), clock.instant())) {
      throw ApiException.tooManyRequests("Too many PIN attempts. Try again later.");
    }
    if (!AuthRules.fourDigits(pin)) {
      throw ApiException.badRequest("PIN must be 4 digits");
    }
    String type = AuthRules.accountType(typeRaw);
    if (type == null) {
      throw ApiException.badRequest("Account type is required");
    }
    if (!"pharmacy".equals(type)) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    Account account = accounts.findByPhoneAndAccountType(phone, "pharmacy").orElse(null);
    if (account == null) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    Principal principal = directory.load(account.getId());
    if (principal.pharmacyRestricted()) {
      throw ApiException.unauthorized("This pharmacy is restricted.");
    }
    if (principal.kind() != AccountKind.PHARMACY_OWNER
        && principal.kind() != AccountKind.PHARMACY_STAFF) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    if (!"approved".equals(principal.verificationStatus())) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    if (account.isDisabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    PinCredential credential = pins.findById(account.getId()).orElse(null);
    if (credential == null) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    Instant now = clock.instant();
    if (!commits.claimPinAttempt(account.getId(), now)
        || !secrets.matches(pin, credential.getPinHash())) {
      throw ApiException.unauthorized("PIN was not accepted.");
    }
    commits.clearPinFailures(account.getId());
    return session(commits.issue(account, null, now));
  }

  @Transactional
  public AccountView setPin(Principal principal, String pin, String refreshToken) {
    if (!AuthRules.fourDigits(pin)) {
      throw ApiException.badRequest("PIN must be 4 digits");
    }
    if (principal.kind() != AccountKind.PHARMACY_OWNER
        || !"approved".equals(principal.verificationStatus())
        || principal.disabled()) {
      throw ApiException.forbidden("PIN can be set after the pharmacy is approved");
    }
    Account account =
        accounts
            .findById(principal.accountId())
            .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
    commits.savePin(
        account.getId(), secrets.hash(pin), family(account.getId(), refreshToken), clock.instant());
    return present(account);
  }

  public Session refresh(String refreshToken) {
    RefreshSession row = live(refreshToken);
    Account account =
        accounts
            .findById(row.getAccountId())
            .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
    Principal principal = directory.load(account.getId());
    if (principal.pharmacyRestricted()) {
      throw ApiException.unauthorized("This pharmacy is restricted.");
    }
    if (account.isDisabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    if (commits.revoke(row.getTokenHash(), clock.instant()) != 1) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    return session(commits.renew(account, row.getFamilyId(), clock.instant()));
  }

  public void signOut(String refreshToken) {
    RefreshSession row = live(refreshToken);
    if (commits.revoke(row.getTokenHash(), clock.instant()) != 1) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
  }

  @Transactional
  public BootstrapResult bootstrap(String authorization, String phoneRaw) {
    if (!bootstrapMatches(authorization)) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    String phone = phone(phoneRaw);
    var existing = accounts.findByPhoneAndAccountType(phone, "admin");
    if (existing.isPresent()) {
      return new BootstrapResult(existing.get().getId(), false);
    }
    if (accounts.existsByPhoneAndAccountType(phone, "staff")) {
      throw ApiException.conflict("A staff account already exists for this phone");
    }
    try {
      Account created =
          accounts.saveAndFlush(
              new Account(UUID.randomUUID(), phone, "admin", null, clock.instant()));
      return new BootstrapResult(created.getId(), true);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A staff account already exists for this phone");
    }
  }

  public AccountView present(Account account) {
    Principal principal = directory.load(account.getId());
    Pharmacy pharmacy = pharmacyOf(principal);
    boolean pinSet = pins.findById(account.getId()).isPresent();
    List<String> subtypeNames =
        subtypes.findByAccountId(account.getId()).stream().map(row -> row.getSubtype()).toList();
    List<String> keys =
        permissions.findByAccountId(account.getId()).stream()
            .map(row -> row.getPermissionKey())
            .toList();
    return views.account(account, pharmacy, principal.kind(), subtypeNames, keys, pinSet);
  }

  private Session session(IdentityCommits.Issued issued) {
    return new Session(
        issued.accessToken(), issued.refreshToken(), issued.expiresIn(), present(issued.account()));
  }

  private Pharmacy pharmacyOf(Principal principal) {
    if (principal.pharmacyId() == null) {
      return null;
    }
    return pharmacies.findById(principal.pharmacyId()).orElse(null);
  }

  private OtpMode dispatch(String phone, String type, String purpose, String clientIp) {
    List<SendLimit> limits = new ArrayList<>();
    limits.add(new SendLimit("phone:" + phone, AuthRules.PHONE_SEND_CAP));
    if (clientIp != null && !clientIp.isBlank()) {
      limits.add(new SendLimit("ip:" + clientIp, otpIpSendCap));
    }
    String code = secrets.otpCode();
    commits.openChallenge(phone, type, purpose, secrets.hash(code), limits, clock.instant());
    // Outside the transaction: a slow SMS gateway must not hold a database connection.
    notes.otp(phone, purpose, code);
    return new OtpMode("otp");
  }

  private boolean pinInstead(String phone, String type) {
    if (!"pharmacy".equals(type)) {
      return false;
    }
    Account account = accounts.findByPhoneAndAccountType(phone, "pharmacy").orElse(null);
    if (account == null || !pins.findById(account.getId()).isPresent()) {
      return false;
    }
    Principal principal = directory.load(account.getId());
    return "approved".equals(principal.verificationStatus())
        && (principal.kind() == AccountKind.PHARMACY_OWNER
            || principal.kind() == AccountKind.PHARMACY_STAFF);
  }

  private boolean pinResetAllowed(String phone) {
    Account account = accounts.findByPhoneAndAccountType(phone, "pharmacy").orElse(null);
    if (account == null || account.isDisabled() || !pins.findById(account.getId()).isPresent()) {
      return false;
    }
    Principal principal = directory.load(account.getId());
    return principal.kind() == AccountKind.PHARMACY_OWNER
        && "approved".equals(principal.verificationStatus());
  }

  private Account resolve(String phone, String storedType) {
    if ("customer".equals(storedType) || "rider".equals(storedType)) {
      Account found = accounts.findByPhoneAndAccountType(phone, storedType).orElse(null);
      if (found != null) {
        return found;
      }
      try {
        return commits.createCustomer(phone, storedType, clock.instant());
      } catch (DataIntegrityViolationException exception) {
        return accounts.findByPhoneAndAccountType(phone, storedType).orElseThrow(() -> exception);
      }
    }
    return accounts
        .findByPhoneAndAccountType(phone, storedType)
        .orElseThrow(() -> ApiException.unauthorized("Code was not accepted"));
  }

  private RefreshSession live(String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    RefreshSession row = sessions.findById(secrets.sha256(refreshToken.trim())).orElse(null);
    Instant now = clock.instant();
    if (row != null && AuthRules.replayed(row.isRevoked(), row.getRevokedAt(), now)) {
      commits.revokeFamily(row.getFamilyId(), now);
    }
    if (row == null || row.isRevoked() || !now.isBefore(row.getExpiresAt())) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    return row;
  }

  private UUID family(UUID accountId, String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
      return null;
    }
    return sessions
        .findById(secrets.sha256(refreshToken.trim()))
        .filter(row -> accountId.equals(row.getAccountId()))
        .map(RefreshSession::getFamilyId)
        .orElse(null);
  }

  private boolean bootstrapMatches(String authorization) {
    return BootstrapTokens.matches(bootstrapToken, authorization);
  }

  private static String phone(String raw) {
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw ApiException.badRequest("Enter an Indian mobile number");
    }
    return normalized;
  }
}
