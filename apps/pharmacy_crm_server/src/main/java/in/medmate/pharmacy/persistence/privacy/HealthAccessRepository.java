package in.medmate.pharmacy.persistence.privacy;

import in.medmate.pharmacy.domain.privacy.HealthAccess;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthAccessRepository extends JpaRepository<HealthAccess, UUID> {}
