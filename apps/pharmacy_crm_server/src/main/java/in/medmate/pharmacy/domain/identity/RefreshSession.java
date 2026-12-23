package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_session")
public class RefreshSession {

  @Id
  @Column(name = "token_hash", length = 64)
  private String tokenHash;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(nullable = false)
  private boolean revoked;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "family_id", nullable = false)
  private UUID familyId;

  protected RefreshSession() {}

  public RefreshSession(String tokenHash, UUID accountId, Instant expiresAt) {
    this(tokenHash, accountId, expiresAt, UUID.randomUUID());
  }

  public RefreshSession(String tokenHash, UUID accountId, Instant expiresAt, UUID familyId) {
    this.tokenHash = tokenHash;
    this.accountId = accountId;
    this.expiresAt = expiresAt;
    this.familyId = familyId;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public boolean isRevoked() {
    return revoked;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }

  public UUID getFamilyId() {
    return familyId;
  }
}
