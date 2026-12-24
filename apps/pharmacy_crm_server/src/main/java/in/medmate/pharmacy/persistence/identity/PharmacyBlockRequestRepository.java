package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacyBlockRequest;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyBlockRequestRepository extends JpaRepository<PharmacyBlockRequest, UUID> {

  Optional<PharmacyBlockRequest> findByPharmacyIdAndStatus(UUID pharmacyId, String status);

  List<PharmacyBlockRequest> findByPharmacyIdAndStatusNotOrderByRequestedAtAsc(
      UUID pharmacyId, String status);

  boolean existsByPharmacyIdAndStatus(UUID pharmacyId, String status);

  List<PharmacyBlockRequest> findByPharmacyIdInAndStatus(
      Collection<UUID> pharmacyIds, String status);
}
