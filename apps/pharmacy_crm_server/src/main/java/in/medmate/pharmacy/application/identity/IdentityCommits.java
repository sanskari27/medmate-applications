package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.ports.AccessTokens;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.OtpChallenge;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.OtpDispatchRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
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

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final OtpChallengeRepository challenges;
  private final OtpDispatchRepository dispatches;
  private final PinCredentialRepository pins;
  private final RefreshSessionRepository sessions;
  private final SecretHasher secrets;
  private final AccessTokens tokens;

  public IdentityCommits(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      OtpChallengeRepository challenges,
      OtpDispatchRepository dispatches,
      PinCredentialRepository pins,
      RefreshSessionRepository sessions,
      SecretHasher secrets,
      AccessTokens tokens) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.challenges = challenges;
    this.dispatches = dispatches;
    this.pins = pins;
    this.sessions = sessions;
    this.secrets = secrets;
    this.tokens = tokens;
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
        throw ApiException.tooManyRequests("Too many codes were sent.");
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
  public Issued openOwner(String phone, UUID challengeId, Instant now) {
    try {
      Account account =
          accounts.saveAndFlush(new Account(UUID.randomUUID(), phone, "pharmacy", null, now));
      pharmacies.saveAndFlush(new Pharmacy(UUID.randomUUID(), account.getId(), now));
      return issue(account, challengeId, now);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A pharmacy account already exists for this phone");
    }
  }

  @Transactional
  public Issued issue(Account account, UUID challengeId, Instant now) {
    if (challengeId != null) {
      challenges.deleteById(challengeId);
    }
    return open(account, UUID.randomUUID(), now);
  }

  @Transactional
  public Issued renew(Account account, UUID familyId, Instant now) {
    return open(account, familyId, now);
  }

  private Issued open(Account account, UUID familyId, Instant now) {
    String refresh = secrets.refreshToken();
    sessions.save(
        new RefreshSession(
            secrets.sha256(refresh),
            account.getId(),
            now.plusSeconds(tokens.refreshSeconds()),
            familyId));
    return new Issued(tokens.issue(account.getId()), refresh, tokens.expiresInSeconds(), account);
  }

  @Transactional
  public int revoke(String tokenHash, Instant now) {
    return sessions.revokeIfActive(tokenHash, now);
  }

  @Transactional
  public void revokeFamily(UUID familyId, Instant now) {
    sessions.revokeFamily(familyId, now);
  }
}
