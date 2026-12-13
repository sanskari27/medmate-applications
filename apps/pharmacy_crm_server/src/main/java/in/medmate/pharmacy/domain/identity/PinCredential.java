package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pin_credential")
public class PinCredential {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(name = "pin_hash", nullable = false, length = 100)
  private String pinHash;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "failed_attempts", nullable = false)
  private int failedAttempts;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  protected PinCredential() {}

  public PinCredential(UUID accountId, String pinHash, Instant updatedAt) {
    this.accountId = accountId;
    this.pinHash = pinHash;
    this.updatedAt = updatedAt;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getPinHash() {
    return pinHash;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public int getFailedAttempts() {
    return failedAttempts;
  }

  public Instant getLockedUntil() {
    return lockedUntil;
  }

  public void replace(String pinHash, Instant updatedAt) {
    this.pinHash = pinHash;
    this.updatedAt = updatedAt;
    this.failedAttempts = 0;
    this.lockedUntil = null;
  }

  public void recordFailure(Instant lockedUntil) {
    this.failedAttempts = this.failedAttempts + 1;
    this.lockedUntil = lockedUntil;
  }

  public void clearFailures() {
    this.failedAttempts = 0;
    this.lockedUntil = null;
  }
}
