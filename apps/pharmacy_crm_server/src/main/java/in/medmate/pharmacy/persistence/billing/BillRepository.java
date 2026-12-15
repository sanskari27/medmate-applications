package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.Bill;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BillRepository extends JpaRepository<Bill, UUID> {

  List<Bill> findByPharmacyIdOrderBySoldAtDescNumberDesc(UUID pharmacyId);

  Optional<Bill> findByPharmacyIdAndNumber(UUID pharmacyId, String number);

  Optional<Bill> findByPharmacyIdAndIdempotencyKey(UUID pharmacyId, String idempotencyKey);

  Optional<Bill> findByPharmacyIdAndOrderId(UUID pharmacyId, UUID orderId);

  List<Bill> findByPharmacyIdAndHospitalIdOrderBySoldAtDescNumberDesc(
      UUID pharmacyId, UUID hospitalId);

  @Query(
      """
      select new in.medmate.pharmacy.persistence.billing.LatestSale(
          bill.pharmacyId, max(bill.soldAt))
      from Bill bill
      group by bill.pharmacyId
      """)
  List<LatestSale> latestSales();

  @Query(
      """
      select new in.medmate.pharmacy.persistence.billing.PayableTotal(
          bill.pharmacyId, sum(bill.payable))
      from Bill bill
      group by bill.pharmacyId
      """)
  List<PayableTotal> payableTotals();
}
