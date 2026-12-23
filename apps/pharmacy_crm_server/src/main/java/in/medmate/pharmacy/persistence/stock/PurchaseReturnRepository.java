package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.PurchaseReturn;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseReturnRepository extends JpaRepository<PurchaseReturn, UUID> {

  Optional<PurchaseReturn> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  Optional<PurchaseReturn> findByPharmacyIdAndIdempotencyKey(UUID pharmacyId, String key);

  List<PurchaseReturn> findByPharmacyId(UUID pharmacyId);

  List<PurchaseReturn> findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
      UUID pharmacyId, java.time.Instant from, java.time.Instant to);

  List<PurchaseReturn> findByPurchaseIdIn(Collection<UUID> purchaseIds);

  List<PurchaseReturn> findByPharmacyIdAndIdIn(UUID pharmacyId, Collection<UUID> ids);

  @Query(
      """
      select purchaseReturn.codeNumber from PurchaseReturn purchaseReturn
      where purchaseReturn.pharmacyId = :pharmacyId
      """)
  List<Integer> codeNumbers(@Param("pharmacyId") UUID pharmacyId);
}
