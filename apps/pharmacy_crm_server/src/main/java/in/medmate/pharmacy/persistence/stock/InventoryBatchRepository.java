package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.BatchFact;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryBatchRepository extends JpaRepository<InventoryBatch, UUID> {

  Optional<InventoryBatch> findByPharmacyIdAndProductIdAndBatchNo(
      UUID pharmacyId, String productId, String batchNo);

  List<InventoryBatch> findByPharmacyId(UUID pharmacyId);

  /** A sum and not rows, so it is current even when the cart already loaded the batches. */
  @Query(
      """
      select coalesce(sum(batch.qty), 0) from InventoryBatch batch
      where batch.pharmacyId = :pharmacyId and batch.productId = :productId
        and batch.expiry >= :month
      """)
  long sellable(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("productId") String productId,
      @Param("month") String month);

  List<InventoryBatch> findByPharmacyIdAndProductIdOrderByBatchNoAsc(
      UUID pharmacyId, String productId);

  List<InventoryBatch> findByPharmacyIdAndProductIdIn(
      UUID pharmacyId, Collection<String> productIds);

  @Query(
      """
      select distinct batch.pharmacyId from InventoryBatch batch
      where batch.productId = :productId and batch.looseQty > 0
      """)
  List<UUID> openLoose(@Param("productId") String productId);

  @Query(
      """
      select batch.gst from InventoryBatch batch
      where batch.productId = :productId and batch.batchNo = :batchNo
      """)
  List<Integer> gstFor(@Param("productId") String productId, @Param("batchNo") String batchNo);

  @Query(
      """
      select new in.medmate.pharmacy.domain.stock.BatchFact(
          batch.productId, batch.batchNo, batch.expiry, batch.qty, batch.paidQty,
          batch.rate, batch.mrp, batch.gst, product.sellLoose, product.unitsPerPack,
          batch.looseQty, batch.loosePaid)
      from InventoryBatch batch, InventoryProduct product
      where batch.pharmacyId = :pharmacyId
        and product.pharmacyId = batch.pharmacyId
        and product.productId = batch.productId
      order by batch.productId, batch.batchNo
      """)
  List<BatchFact> facts(@Param("pharmacyId") UUID pharmacyId);

  @Query(
      """
      select distinct batch.productId from InventoryBatch batch
      where batch.productId in :productIds
        and (batch.qty > 0 or batch.looseQty > 0)
        and batch.expiry >= :month
      """)
  List<String> stocked(
      @Param("productIds") Collection<String> productIds, @Param("month") String month);
}
