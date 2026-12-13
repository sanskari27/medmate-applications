package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.PurchaseReturnLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseReturnLineRepository extends JpaRepository<PurchaseReturnLine, UUID> {

  List<PurchaseReturnLine> findByReturnIdIn(Collection<UUID> returnIds);

  List<PurchaseReturnLine> findByPharmacyId(UUID pharmacyId);
}
