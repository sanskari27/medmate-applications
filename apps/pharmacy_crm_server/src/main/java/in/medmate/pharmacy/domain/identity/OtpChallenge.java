package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "otp_challenge")
public class OtpChallenge {

  @Id private UUID id;

  @Column(nullable = false, length = 20)
  private String phone;

  @Column(name = "account_type", nullable = false, length = 20)
  private String accountType;

  @Column(nullable = false, length = 20)
  private String purpose;

  @Column(name = "code_hash", nullable = false, length = 100)
  private String codeHash;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(nullable = false)
  private int attempts;

  protected OtpChallenge() {}

  public OtpChallenge(
      UUID id,
      String phone,
      String accountType,
      String purpose,
      String codeHash,
      Instant expiresAt,
      int attempts) {
    this.id = id;
    this.phone = phone;
    this.accountType = accountType;
    this.purpose = purpose;
    this.codeHash = codeHash;
    this.expiresAt = expiresAt;
    this.attempts = attempts;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public String getAccountType() {
    return accountType;
  }

  public String getPurpose() {
    return purpose;
  }

  public String getCodeHash() {
    return codeHash;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public int getAttempts() {
    return attempts;
  }

  public void replaceCode(String codeHash, Instant expiresAt, int attempts) {
    this.codeHash = codeHash;
    this.expiresAt = expiresAt;
    this.attempts = attempts;
  }

  public void addAttempt() {
    this.attempts = this.attempts + 1;
  }
}
