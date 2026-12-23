package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.RefreshSession;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, String> {

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update RefreshSession s set s.revoked = true, s.revokedAt = :now"
          + " where s.tokenHash = :tokenHash and s.revoked = false")
  int revokeIfActive(String tokenHash, Instant now);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update RefreshSession s set s.revoked = true, s.revokedAt = :now"
          + " where s.familyId = :familyId and s.revoked = false")
  int revokeFamily(UUID familyId, Instant now);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update RefreshSession s set s.revoked = true, s.revokedAt = :now"
          + " where s.accountId = :accountId and s.familyId <> :keep and s.revoked = false")
  int revokeOthers(UUID accountId, UUID keep, Instant now);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from RefreshSession s where s.expiresAt < :before")
  int deleteExpired(Instant before);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update RefreshSession s set s.revoked = true, s.revokedAt = :now"
          + " where s.accountId = :accountId and s.revoked = false")
  int revokeAll(UUID accountId, Instant now);
}
