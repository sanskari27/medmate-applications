package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.PurchaseLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseLineRepository extends JpaRepository<PurchaseLine, UUID> {

  List<PurchaseLine> findByPurchaseIdOrderByPositionAsc(UUID purchaseId);

  List<PurchaseLine> findByPharmacyId(UUID pharmacyId);

  List<PurchaseLine> findByPurchaseIdIn(Collection<UUID> purchaseIds);

  @Query(
      """
      select distinct line.purchaseId from PurchaseLine line
      where line.pharmacyId = :pharmacyId and line.productId = :productId
      """)
  List<UUID> purchaseIds(
      @Param("pharmacyId") UUID pharmacyId, @Param("productId") String productId);
}
