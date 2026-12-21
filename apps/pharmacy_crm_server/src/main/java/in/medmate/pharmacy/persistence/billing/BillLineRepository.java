package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.BillLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillLineRepository extends JpaRepository<BillLine, UUID> {

  List<BillLine> findByBillIdOrderByPositionAsc(UUID billId);

  List<BillLine> findByPharmacyId(UUID pharmacyId);

  List<BillLine> findByPharmacyIdAndBillIdIn(UUID pharmacyId, Collection<UUID> billIds);

  @Query(
      """
      select line.billId, coalesce(sum(line.qty), 0)
      from BillLine line
      where line.pharmacyId = :pharmacyId and line.billId in :ids
      group by line.billId
      """)
  List<Object[]> qtyByBill(
      @Param("pharmacyId") UUID pharmacyId, @Param("ids") Collection<UUID> ids);
}
