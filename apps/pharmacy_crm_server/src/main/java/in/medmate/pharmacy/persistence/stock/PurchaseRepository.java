package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.Purchase;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, UUID> {

  Optional<Purchase> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  List<Purchase> findByPharmacyId(UUID pharmacyId);

  List<Purchase> findByPharmacyIdAndIdIn(UUID pharmacyId, Collection<UUID> ids);

  boolean existsByPharmacyIdAndDistributorCodeAndInvoiceNo(
      UUID pharmacyId, String distributorCode, String invoiceNo);

  @Query(
      """
      select purchase.codeNumber from Purchase purchase
      where purchase.pharmacyId = :pharmacyId
      """)
  List<Integer> codeNumbers(@Param("pharmacyId") UUID pharmacyId);
}
