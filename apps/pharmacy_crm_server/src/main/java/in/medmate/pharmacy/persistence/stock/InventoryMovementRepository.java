package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.InventoryMovement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, UUID> {

  List<InventoryMovement> findByPharmacyId(UUID pharmacyId);

  List<InventoryMovement> findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
      UUID pharmacyId, Instant from, Instant to);
}
