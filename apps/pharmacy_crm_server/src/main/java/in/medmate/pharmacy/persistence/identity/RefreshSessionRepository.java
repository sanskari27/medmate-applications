package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.RefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, String> {

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update RefreshSession s set s.revoked = true where s.tokenHash = :tokenHash and s.revoked = false")
  int revokeIfActive(String tokenHash);
}
