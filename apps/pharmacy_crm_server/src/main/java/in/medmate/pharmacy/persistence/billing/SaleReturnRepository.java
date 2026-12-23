package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.SaleReturn;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleReturnRepository extends JpaRepository<SaleReturn, UUID> {

  @Query("select saleReturn.code from SaleReturn saleReturn where saleReturn.pharmacyId = :id")
  List<String> codes(@Param("id") UUID pharmacyId);

  List<SaleReturn> findByPharmacyId(UUID pharmacyId);

  List<SaleReturn> findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
      UUID pharmacyId, Instant from, Instant to);

  @Query(
      "select saleReturn from SaleReturn saleReturn, Bill bill where bill.id = saleReturn.billId and "
          + BillRepository.ON_CREDIT)
  List<SaleReturn> onCredit(@Param("pharmacyId") UUID pharmacyId);

  Optional<SaleReturn> findByPharmacyIdAndIdempotencyKey(UUID pharmacyId, String key);

  Optional<SaleReturn> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  List<SaleReturn> findByPharmacyIdAndIdIn(UUID pharmacyId, Collection<UUID> ids);

  List<SaleReturn> findByPharmacyIdAndBillIdIn(UUID pharmacyId, Collection<UUID> billIds);

  @Query(
      """
      select coalesce(sum(saleReturn.amount), 0)
      from SaleReturn saleReturn
      where saleReturn.pharmacyId = :pharmacyId
        and saleReturn.recordedAt >= :from
        and saleReturn.recordedAt < :to
      """)
  BigDecimal monthAmount(
      @Param("pharmacyId") UUID pharmacyId, @Param("from") Instant from, @Param("to") Instant to);
}
