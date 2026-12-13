package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.Rack;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RackRepository extends JpaRepository<Rack, UUID> {

  Optional<Rack> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  Page<Rack> findByPharmacyIdOrderByCodeAsc(UUID pharmacyId, Pageable pageable);

  boolean existsByPharmacyIdAndCode(UUID pharmacyId, String code);
}
