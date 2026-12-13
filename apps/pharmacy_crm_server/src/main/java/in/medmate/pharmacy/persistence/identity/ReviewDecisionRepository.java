package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.ReviewDecision;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewDecisionRepository extends JpaRepository<ReviewDecision, UUID> {

  List<ReviewDecision> findByPharmacyIdOrderByCreatedAtAsc(UUID pharmacyId);
}
