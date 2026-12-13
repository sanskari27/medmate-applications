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
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityCommits {

  public record Issued(String accessToken, String refreshToken, long expiresIn, Account account) {}

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final OtpChallengeRepository challenges;
  private final PinCredentialRepository pins;
  private final RefreshSessionRepository sessions;
  private final SecretHasher secrets;
  private final AccessTokens tokens;

  public IdentityCommits(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      OtpChallengeRepository challenges,
      PinCredentialRepository pins,
      RefreshSessionRepository sessions,
      SecretHasher secrets,
      AccessTokens tokens) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.challenges = challenges;
    this.pins = pins;
    this.sessions = sessions;
    this.secrets = secrets;
    this.tokens = tokens;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void addOtpAttempt(UUID challengeId) {
    OtpChallenge challenge = challenges.findById(challengeId).orElse(null);
    if (challenge == null) {
      return;
    }
    challenge.addAttempt();
    challenges.save(challenge);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordPinFailure(UUID accountId, Instant now) {
    PinCredential pin = pins.findById(accountId).orElse(null);
    if (pin == null) {
      return;
    }
    pin.recordFailure(AuthRules.lockUntil(pin.getFailedAttempts() + 1, now));
    pins.save(pin);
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
  public void savePin(UUID accountId, String pinHash, Instant now) {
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
    String refresh = secrets.refreshToken();
    sessions.save(
        new RefreshSession(
            secrets.sha256(refresh), account.getId(), now.plusSeconds(tokens.refreshSeconds())));
    return new Issued(tokens.issue(account.getId()), refresh, tokens.expiresInSeconds(), account);
  }

  @Transactional
  public int revoke(String tokenHash) {
    return sessions.revokeIfActive(tokenHash);
  }
}
