package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** A new address for alerts that waits for its code. Each person has at most one. */
@Entity
@Table(name = "email_confirmation")
public class EmailConfirmation {

  public static final Duration VALID_FOR = Duration.ofHours(24);
  public static final int TRIES = 5;

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false, length = 254)
  private String email;

  @Column(name = "code_hash", nullable = false, length = 100)
  private String codeHash;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(nullable = false)
  private int attempts;

  protected EmailConfirmation() {}

  public EmailConfirmation(UUID accountId, String email, String codeHash, Instant now) {
    this.accountId = accountId;
    this.email = email;
    this.codeHash = codeHash;
    this.expiresAt = now.plus(VALID_FOR);
  }

  /** Uses up one try. False when the code has ended. */
  public boolean take(Instant now) {
    if (!open(now)) {
      return false;
    }
    attempts += 1;
    return true;
  }

  public boolean open(Instant now) {
    return attempts < TRIES && now.isBefore(expiresAt);
  }

  public String getEmail() {
    return email;
  }

  public String getCodeHash() {
    return codeHash;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }
}
