package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.AccountView;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.DeviceNames;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RecoveryCode;
import in.medmate.pharmacy.domain.identity.RecoveryRules;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.domain.identity.StaffRight;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

  /** The account types of MedMate, by what a client can ask for. */
  private static final Map<String, List<String>> PLATFORM =
      Map.of(
          "platform", List.of("admin", "staff"),
          "admin", List.of("admin"),
          "staff", List.of("staff"));

  /** An account that does not exist. The search for its codes takes as long as a real one. */
  private static final UUID NOBODY = new UUID(0, 0);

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
  private final RecoveryCodeRepository recoveryCodes;
  private final int otpIpSendCap;
  private final String noCode;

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
      RecoveryCodeRepository recoveryCodes,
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
    this.recoveryCodes = recoveryCodes;
    this.otpIpSendCap = otpIpSendCap;
    this.noCode = secrets.hash(secrets.random(RecoveryRules.ALPHABET, RecoveryRules.LENGTH));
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
    if (PLATFORM.containsKey(type)) {
      return sendToStaff(phone, PLATFORM.get(type), clientIp);
    }
    if ("signup".equals(purpose)) {
      if (accounts.existsByPhoneAndAccountType(phone, "pharmacy")) {
        throw ApiException.conflict("A pharmacy account already exists for this phone");
      }
      return dispatch(phone, "pharmacy", purpose, clientIp);
    }
    if ("pin_reset".equals(purpose)) {
      if (!pinResetAllowed(phone)) {
        throw ApiException.badRequest(
            "PIN reset is not available. Staff: ask your pharmacy owner for a new PIN.");
      }
      return dispatch(phone, "pharmacy", purpose, clientIp);
    }
    if (pinInstead(phone, type)) {
      return new OtpMode("pin");
    }
    if ("pharmacy".equals(type) && !accounts.existsByPhoneAndAccountType(phone, type)) {
      // Verifying this code opens a new pharmacy, so the caller must verify it as a signup.
      dispatch(phone, "pharmacy", "signup", clientIp);
      return new OtpMode("signup");
    }
    return dispatch(phone, type, purpose, clientIp);
  }

  public Session verify(
      String phoneRaw, String typeRaw, String purposeRaw, String code, String userAgent) {
    String device = DeviceNames.of(userAgent);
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
    if (PLATFORM.containsKey(type)) {
      return verifyStaff(phone, PLATFORM.get(type), code, device);
    }
    OtpChallenge challenge =
        challenges.findByPhoneAndAccountTypeAndPurpose(phone, type, purpose).orElse(null);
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
    notes.otpUsed(phone, type, purpose);
    if ("signup".equals(purpose)) {
      return session(commits.openOwner(phone, challenge.getId(), clock.instant(), device));
    }
    Account account = resolve(phone, type);
    Principal principal = directory.load(account.getId());
    if (principal.pharmacyRestricted()) {
      throw ApiException.unauthorized("This pharmacy is restricted.");
    }
    if (principal.disabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    if ("pin_reset".equals(purpose) && !pinResetAllowed(phone)) {
      throw ApiException.unauthorized("Code was not accepted");
    }
    return session(commits.issue(account, challenge.getId(), clock.instant(), device));
  }

  /**
   * As in {@link #sendToStaff}, nobody may find out here which numbers belong to staff. So every
   * refusal says the same and compares one slow hash.
   */
  private Session verifyStaff(String phone, List<String> types, String code, String device) {
    Instant now = clock.instant();
    List<Account> rows = accounts.findByPhoneAndAccountTypeIn(phone, types);
    Account account = rows.size() == 1 ? rows.get(0) : null;
    OtpChallenge challenge =
        account == null
            ? null
            : challenges
                .findByPhoneAndAccountTypeAndPurpose(phone, account.getAccountType(), "login")
                .orElse(null);
    boolean matches =
        secrets.matches(
            code == null ? "" : code.trim(), challenge == null ? noCode : challenge.getCodeHash());
    if (challenge == null
        || !commits.claimOtpAttempt(challenge.getId())
        || AuthRules.judge(challenge.getAttempts(), challenge.getExpiresAt(), matches, now)
            != AuthRules.Verdict.OK) {
      throw ApiException.unauthorized(IdentityCommits.WRONG_CODE);
    }
    notes.otpUsed(phone, account.getAccountType(), "login");
    return session(commits.issue(account, challenge.getId(), now, device));
  }

  public Session pin(
      String phoneRaw, String typeRaw, String pin, String clientIp, String userAgent) {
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
    if (principal.disabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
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
    return session(commits.issue(account, null, now, DeviceNames.of(userAgent)));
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
    if (principal.disabled() && principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    return session(commits.renew(row, account, clock.instant()));
  }

  public void signOut(String refreshToken) {
    RefreshSession row = stored(refreshToken);
    // A token that a refresh has just replaced still names the device that signs out.
    if (row == null || commits.signOut(row.getFamilyId(), clock.instant()) == 0) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
  }

  /**
   * ACC-13: a recovery code in place of the SMS code, for admins only. A stranger must not learn
   * whether a number belongs to an admin, so every refusal says the same and takes as long: it
   * always reads one row and compares one slow hash.
   */
  public Session recover(String phoneRaw, String codeRaw, String clientIp, String userAgent) {
    String phone = phone(phoneRaw);
    Instant now = clock.instant();
    // The address first: what one address uses up must not count against the number.
    if (!commits.admit(new SendLimit("recovery-ip:" + clientIp, RecoveryRules.IP_CAP), now)
        || !commits.admit(new SendLimit("recovery:" + phone, RecoveryRules.PHONE_CAP), now)) {
      throw ApiException.tooManyRequests("Too many tries. Try again in 15 minutes.");
    }
    RecoveryRules.Typed typed = RecoveryRules.read(codeRaw);
    if (typed == null) {
      throw ApiException.unauthorized(IdentityCommits.REFUSED);
    }
    Account admin = accounts.findByPhoneAndAccountType(phone, "admin").orElse(null);
    RecoveryCode code =
        recoveryCodes
            .findByAccountIdAndPosition(
                admin == null ? NOBODY : admin.getId(), (short) typed.position())
            .orElse(null);
    if (!secrets.matches(typed.secret(), code == null ? noCode : code.getCodeHash())) {
      throw ApiException.unauthorized(IdentityCommits.REFUSED);
    }
    return session(commits.recover(admin, code.getId(), now, DeviceNames.of(userAgent)));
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
    return views.account(
        account,
        pharmacy,
        principal.kind(),
        subtypeNames,
        keys,
        pinSet,
        principal.staff() ? StaffRight.keys(principal) : null);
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

  /**
   * Nobody may find out here which numbers belong to staff. So a stranger, somebody whose access
   * has ended and a member of staff get the same answer, also at the limits and when the SMS fails,
   * and each try costs one slow hash. The limits have own names: a stranger who types the number of
   * a customer here must not use up the codes of that customer.
   */
  private OtpMode sendToStaff(String phone, List<String> types, String clientIp) {
    Instant now = clock.instant();
    // The address first: what one address uses up must not count against the number.
    if (!limits(IdentityCommits.STAFF_LIMIT, phone, clientIp).reversed().stream()
        .allMatch(limit -> commits.admit(limit, now))) {
      throw ApiException.tooManyRequests(IdentityCommits.TOO_MANY);
    }
    String code = secrets.otpCode();
    String hash = secrets.hash(code);
    List<Account> rows = accounts.findByPhoneAndAccountTypeIn(phone, types);
    if (rows.size() == 1 && rows.get(0).mayAct(now)) {
      String type = rows.get(0).getAccountType();
      commits.openChallenge(phone, type, "login", hash, List.of(), now);
      try {
        notes.otp(phone, type, "login", code);
      } catch (ApiException notSent) {
        // The send log and the server log have the reason.
      }
    }
    return new OtpMode("otp");
  }

  private List<SendLimit> limits(String route, String phone, String clientIp) {
    List<SendLimit> limits = new ArrayList<>();
    limits.add(new SendLimit(route + "phone:" + phone, AuthRules.PHONE_SEND_CAP));
    if (clientIp != null && !clientIp.isBlank()) {
      limits.add(new SendLimit(route + "ip:" + clientIp, otpIpSendCap));
    }
    return limits;
  }

  private OtpMode dispatch(String phone, String type, String purpose, String clientIp) {
    String code = secrets.otpCode();
    commits.openChallenge(
        phone, type, purpose, secrets.hash(code), limits("", phone, clientIp), clock.instant());
    // Outside the transaction: a slow SMS gateway must not hold a database connection.
    notes.otp(phone, type, purpose, code);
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
    if (account == null || !pins.findById(account.getId()).isPresent()) {
      return false;
    }
    Principal principal = directory.load(account.getId());
    return !principal.disabled()
        && principal.kind() == AccountKind.PHARMACY_OWNER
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

  private RefreshSession stored(String refreshToken) {
    return refreshToken == null || refreshToken.isBlank()
        ? null
        : sessions.findById(secrets.sha256(refreshToken.trim())).orElse(null);
  }

  private RefreshSession live(String refreshToken) {
    RefreshSession row = stored(refreshToken);
    Instant now = clock.instant();
    if (row != null && AuthRules.replayed(row.isRevoked(), row.getRevokedAt(), now)) {
      commits.signOut(row.getFamilyId(), now);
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

  private static String phone(String raw) {
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw ApiException.badRequest("Enter an Indian mobile number");
    }
    return normalized;
  }
}
