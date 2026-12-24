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

  /** When this device signed in. Null for a session from before this was stored. */
  @Column(name = "created_at")
  private Instant createdAt;

  @Column(length = 60)
  private String device;

  protected RefreshSession() {}

  public RefreshSession(String tokenHash, UUID accountId, Instant expiresAt) {
    this(tokenHash, accountId, expiresAt, UUID.randomUUID());
  }

  public RefreshSession(String tokenHash, UUID accountId, Instant expiresAt, UUID familyId) {
    this(tokenHash, accountId, expiresAt, new Device(familyId, null, null));
  }

  public RefreshSession(String tokenHash, UUID accountId, Instant expiresAt, Device device) {
    this.tokenHash = tokenHash;
    this.accountId = accountId;
    this.expiresAt = expiresAt;
    this.familyId = device.familyId();
    this.createdAt = device.signedInAt();
    this.device = device.name();
  }

  /**
   * One signed-in device. A refresh gives it a new token and keeps the rest.
   *
   * @param signedInAt null when it signed in before this was stored
   * @param name such as "Chrome on Windows", or null when it is not known
   */
  public record Device(UUID familyId, Instant signedInAt, String name) {}

  public Device device() {
    return new Device(familyId, createdAt, device);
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
