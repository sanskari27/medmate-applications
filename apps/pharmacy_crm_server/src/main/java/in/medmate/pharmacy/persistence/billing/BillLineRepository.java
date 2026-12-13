package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.BillLine;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillLineRepository extends JpaRepository<BillLine, UUID> {

  List<BillLine> findByBillIdOrderByPositionAsc(UUID billId);

  List<BillLine> findByPharmacyId(UUID pharmacyId);
}
