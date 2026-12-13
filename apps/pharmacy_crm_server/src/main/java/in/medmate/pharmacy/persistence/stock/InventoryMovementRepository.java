package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.InventoryMovement;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, UUID> {}
