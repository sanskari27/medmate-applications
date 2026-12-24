package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One unused recovery code of an admin. Only the slow hash is stored. */
@Entity
@Table(name = "recovery_code")
public class RecoveryCode {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private short position;

  @Column(name = "code_hash", nullable = false, length = 100)
  private String codeHash;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected RecoveryCode() {}

  public RecoveryCode(UUID accountId, int position, String codeHash, Instant createdAt) {
    this.id = UUID.randomUUID();
    this.accountId = accountId;
    this.position = (short) position;
    this.codeHash = codeHash;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public String getCodeHash() {
    return codeHash;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
