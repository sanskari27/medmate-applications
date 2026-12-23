package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.StockAdjustment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, UUID> {

  List<StockAdjustment> findByPharmacyIdAndIdempotencyKeyOrderByPositionAsc(
      UUID pharmacyId, String idempotencyKey);

  @Query(
      "select coalesce(max(row.codeNumber), 0) from StockAdjustment row"
          + " where row.pharmacyId = :pharmacyId")
  int lastNumber(@Param("pharmacyId") UUID pharmacyId);

  @Query(
      """
      select row from StockAdjustment row
      where row.pharmacyId = :pharmacyId
        and (:productId is null or row.productId = :productId)
      order by row.recordedAt desc, row.codeNumber desc, row.position asc
      """)
  Page<StockAdjustment> page(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("productId") String productId,
      Pageable pageable);
}
