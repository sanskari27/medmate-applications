package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.AdminSuspension;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminSuspensionRepository extends JpaRepository<AdminSuspension, UUID> {

  Optional<AdminSuspension> findFirstByAccountIdOrderBySuspendedAtDesc(UUID accountId);

  Optional<AdminSuspension>
      findFirstByAccountIdAndSuspendedByAndSuspendedAtAfterOrderBySuspendedAtDesc(
          UUID accountId, UUID suspendedBy, Instant after);
}
