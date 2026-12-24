package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.AccessTokens;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.domain.identity.RefreshSession.Device;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.OtpDispatchRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityCommits {

  public record Issued(String accessToken, String refreshToken, long expiresIn, Account account) {}

  public record SendLimit(String key, int cap) {}

  /** The same words for a wrong code, a used one and a number that belongs to no admin. */
  static final String REFUSED = "Code was not accepted";

  /** For staff the only answer to a code that does not work, see AuthService.verifyStaff. */
  static final String WRONG_CODE = "Code was not accepted. Type it again, or ask for a new code.";

  static final String TOO_MANY = "Too many codes were sent.";

  /** Before the names of the limits for sign-in codes of staff. */
  static final String STAFF_LIMIT = "staff-";

  private static final String ENDED = "Session was not accepted.";

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final OtpChallengeRepository challenges;
  private final OtpDispatchRepository dispatches;
  private final PinCredentialRepository pins;
  private final RefreshSessionRepository sessions;
  private final SecretHasher secrets;
  private final AccessTokens tokens;
  private final RecoveryCodeRepository recoveryCodes;
  private final Outbox outbox;
  private final StaffAudit audit;

  public IdentityCommits(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      OtpChallengeRepository challenges,
      OtpDispatchRepository dispatches,
      PinCredentialRepository pins,
      RefreshSessionRepository sessions,
      SecretHasher secrets,
      AccessTokens tokens,
      RecoveryCodeRepository recoveryCodes,
      Outbox outbox,
      StaffAudit audit) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.challenges = challenges;
    this.dispatches = dispatches;
    this.pins = pins;
    this.sessions = sessions;
    this.secrets = secrets;
    this.tokens = tokens;
    this.recoveryCodes = recoveryCodes;
    this.outbox = outbox;
    this.audit = audit;
  }

  /** Counts the send and stores the new code. A new code starts with all its tries. */
  @Transactional
  public void openChallenge(
      String phone,
      String type,
      String purpose,
      String codeHash,
      List<SendLimit> limits,
      Instant now) {
    for (SendLimit limit : limits) {
      if (!admit(limit, now)) {
        throw ApiException.tooManyRequests(TOO_MANY);
      }
    }
    Instant expires = now.plus(AuthRules.OTP_TTL);
    OtpChallenge existing =
        challenges.findByPhoneAndAccountTypeAndPurpose(phone, type, purpose).orElse(null);
    if (existing == null) {
      challenges.save(
          new OtpChallenge(UUID.randomUUID(), phone, type, purpose, codeHash, expires, 0));
      return;
    }
    existing.replaceCode(codeHash, expires, 0);
    challenges.save(existing);
  }

  @Transactional
  public boolean admit(SendLimit limit, Instant now) {
    return dispatches.admit(limit.key(), now, now.minus(AuthRules.SEND_WINDOW), limit.cap()) == 1;
  }

  /** Somebody of MedMate who was signed out by a colleague gets all sign-in codes again. */
  @Transactional
  public void newCodes(String phone) {
    dispatches.forget(STAFF_LIMIT + "phone:" + phone);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean claimOtpAttempt(UUID challengeId) {
    return challenges.claimAttempt(challengeId, AuthRules.OTP_ATTEMPTS) == 1;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean claimPinAttempt(UUID accountId, Instant now) {
    return pins.claimAttempt(accountId, now, now.plus(AuthRules.PIN_LOCK), AuthRules.PIN_FAILURES)
        == 1;
  }

  @Transactional
  public void clearPinFailures(UUID accountId) {
    PinCredential pin = pins.findById(accountId).orElse(null);
    if (pin == null) {
      return;
    }
    pin.clearFailures();
    pins.save(pin);
  }

  @Transactional
  public void savePin(UUID accountId, String pinHash, UUID keepFamily, Instant now) {
    // A changed PIN must also end the sessions that the old PIN opened.
    sessions.revokeOthers(accountId, keepFamily == null ? UUID.randomUUID() : keepFamily, now);
    PinCredential pin = pins.findById(accountId).orElse(null);
    if (pin == null) {
      pins.save(new PinCredential(accountId, pinHash, now));
      return;
    }
    pin.replace(pinHash, now);
    pins.save(pin);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Account createCustomer(String phone, String accountType, Instant now) {
    return accounts.saveAndFlush(new Account(UUID.randomUUID(), phone, accountType, null, now));
  }

  @Transactional
  public Issued openOwner(String phone, UUID challengeId, Instant now, String device) {
    try {
      Account account =
          accounts.saveAndFlush(new Account(UUID.randomUUID(), phone, "pharmacy", null, now));
      pharmacies.saveAndFlush(new Pharmacy(UUID.randomUUID(), account.getId(), now));
      return issue(account, challengeId, now, device);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A pharmacy account already exists for this phone");
    }
  }

  /**
   * Opens a session after the person has proved who it is.
   *
   * @param device in words, or null when it is not known
   */
  @Transactional
  public Issued issue(Account account, UUID challengeId, Instant now, String device) {
    Account person = entering(account, WRONG_CODE, now);
    if (challengeId != null) {
      challenges.deleteById(challengeId);
    }
    return enter(person, now, device);
  }

  /** The recovery code is used up in the same transaction, so of two requests only one gets in. */
  @Transactional
  public Issued recover(Account account, UUID codeId, Instant now, String device) {
    Account person = entering(account, REFUSED, now);
    if (recoveryCodes.use(codeId) != 1) {
      throw ApiException.unauthorized(REFUSED);
    }
    int left = recoveryCodes.countByAccountId(person.getId());
    Issued issued = enter(person, now, device);
    audit.system(
        AuditEntry.of("admin.recovery_used", "staff", person.getId())
            .change("codesLeft", left + 1, left));
    StaffMails.Text mail = StaffMails.recoveryUsed(person.getDisplayName(), device, left);
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", person.getId());
    return issued;
  }

  /** The old token and the new one change hands together, so a session cannot end in between. */
  @Transactional
  public Issued renew(RefreshSession old, Account account, Instant now) {
    Account person = entering(account, ENDED, now);
    sessions.lockFamily(old.getFamilyId().toString());
    if (sessions.revokeIfActive(old.getTokenHash(), now) != 1) {
      throw ApiException.unauthorized(ENDED);
    }
    return open(person, old.device(), now);
  }

  /**
   * Ends the device and not only the token, because a refresh can have replaced the token a moment
   * ago. Returns 0 when the device was signed out before.
   */
  @Transactional
  public int signOut(UUID familyId, Instant now) {
    sessions.lockFamily(familyId.toString());
    return sessions.revokeFamily(familyId, now);
  }

  /**
   * MedMate staff only: the row stays locked until the session is saved. An admin who ends the
   * access at the same moment comes before it, and then nobody enters, or after it, and then the
   * new session ends with the others.
   */
  private Account entering(Account account, String refusal, Instant now) {
    if (!account.platform()) {
      return account;
    }
    return accounts
        .lockById(account.getId())
        .filter(person -> person.mayAct(now))
        .orElseThrow(() -> ApiException.unauthorized(refusal));
  }

  private Issued enter(Account person, Instant now, String device) {
    if (person.platform()) {
      person.signedIn(now);
    }
    return open(person, new Device(UUID.randomUUID(), now, device), now);
  }

  private Issued open(Account account, Device device, Instant now) {
    String refresh = secrets.refreshToken();
    sessions.save(
        new RefreshSession(
            secrets.sha256(refresh),
            account.getId(),
            now.plusSeconds(tokens.refreshSeconds()),
            device));
    return new Issued(
        tokens.issue(account.getId(), account.getSessionEpoch(), device.familyId()),
        refresh,
        tokens.expiresInSeconds(),
        account);
  }
}
