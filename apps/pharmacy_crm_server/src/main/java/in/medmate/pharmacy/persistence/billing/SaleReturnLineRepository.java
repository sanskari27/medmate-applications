package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleReturnLineRepository extends JpaRepository<SaleReturnLine, UUID> {

  List<SaleReturnLine> findByPharmacyId(UUID pharmacyId);

  List<SaleReturnLine> findByPharmacyIdAndReturnIdIn(UUID pharmacyId, Collection<UUID> returnIds);

  List<SaleReturnLine> findByPharmacyIdAndReturnIdOrderByPositionAsc(
      UUID pharmacyId, UUID returnId);

  @Query(
      """
      select line.returnId, coalesce(sum(line.qty), 0)
      from SaleReturnLine line
      where line.pharmacyId = :pharmacyId and line.returnId in :ids
      group by line.returnId
      """)
  List<Object[]> qtyByReturn(
      @Param("pharmacyId") UUID pharmacyId, @Param("ids") Collection<UUID> ids);
}
