package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleReturnLineRepository extends JpaRepository<SaleReturnLine, UUID> {

  List<SaleReturnLine> findByPharmacyId(UUID pharmacyId);
}
