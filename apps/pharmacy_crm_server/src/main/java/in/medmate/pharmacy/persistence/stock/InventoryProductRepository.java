package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.OnlineOffer;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryProductRepository extends JpaRepository<InventoryProduct, UUID> {

  Optional<InventoryProduct> findByPharmacyIdAndProductId(UUID pharmacyId, String productId);

  boolean existsByProductId(String productId);

  List<InventoryProduct> findByProductId(String productId);

  List<InventoryProduct> findByPharmacyId(UUID pharmacyId);

  List<InventoryProduct> findByPharmacyIdAndProductIdIn(
      UUID pharmacyId, Collection<String> productIds);

  @Query(
      """
      select product from InventoryProduct product
      where product.pharmacyId = :pharmacyId and upper(product.rack) in :codes
      order by product.name asc, product.productId asc
      """)
  List<InventoryProduct> findOnRacks(
      @Param("pharmacyId") UUID pharmacyId, @Param("codes") Collection<String> codes);

  @Query(
      """
      select product from InventoryProduct product
      where product.pharmacyId = :pharmacyId and product.onlinePrice is not null
        and product.onlineSellable = true
        and exists (
          select batch.id from InventoryBatch batch
          where batch.pharmacyId = product.pharmacyId
            and batch.productId = product.productId
            and batch.qty > 0
            and batch.expiry >= :month
        )
      """)
  Page<InventoryProduct> shelf(
      @Param("pharmacyId") UUID pharmacyId, @Param("month") String month, Pageable pageable);

  @Query(
      """
      select distinct batch.productId
      from InventoryBatch batch, InventoryProduct product, Pharmacy pharmacy
      where batch.qty > 0
        and batch.expiry >= :month
        and product.pharmacyId = batch.pharmacyId
        and product.productId = batch.productId
        and product.onlinePrice is not null
        and product.onlineSellable = true
        and pharmacy.id = product.pharmacyId
        and pharmacy.verificationStatus = 'approved'
        and pharmacy.acceptOnlineOrders = true
      """)
  List<String> listedOnline(@Param("month") String month);

  @Query(
      """
      select new in.medmate.pharmacy.domain.stock.OnlineOffer(
          product.pharmacyId, product.productId, product.onlineMrp, product.onlinePrice)
      from InventoryProduct product
      where product.productId in :productIds
        and product.onlinePrice is not null
        and product.onlineSellable = true
      """)
  List<OnlineOffer> offersFor(@Param("productIds") Collection<String> productIds);

  @Query(
      """
      select new in.medmate.pharmacy.domain.stock.OnlineOffer(
          product.pharmacyId, product.productId, product.onlineMrp, product.onlinePrice)
      from InventoryProduct product
      where product.pharmacyId in :pharmacyIds
        and product.productId in :productIds
        and product.onlinePrice is not null
        and product.onlineSellable = true
      """)
  List<OnlineOffer> offersAt(
      @Param("pharmacyIds") Collection<UUID> pharmacyIds,
      @Param("productIds") Collection<String> productIds);
}
