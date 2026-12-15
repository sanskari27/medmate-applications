package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.SaleReturn;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleReturnRepository extends JpaRepository<SaleReturn, UUID> {

  @Query("select saleReturn.code from SaleReturn saleReturn where saleReturn.pharmacyId = :id")
  List<String> codes(@Param("id") UUID pharmacyId);

  List<SaleReturn> findByPharmacyId(UUID pharmacyId);

  List<SaleReturn> findByPharmacyIdAndBillIdIn(UUID pharmacyId, Collection<UUID> billIds);
}
