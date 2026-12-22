package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.Bill;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillRepository extends JpaRepository<Bill, UUID> {

  List<Bill> findByPharmacyIdOrderBySoldAtDescNumberDesc(UUID pharmacyId);

  List<Bill> findByPharmacyIdAndIdIn(UUID pharmacyId, Collection<UUID> ids);

  String REGISTER =
      """
      select kind, id, at, code from (
        select 'sale' as kind, bill.id as id, bill.sold_at as at, bill.number as code
        from bill
        where bill.pharmacy_id = :pharmacyId
          and bill.channel in (:channels)
          and (:fromOpen = 1 or bill.sold_at >= :from)
          and (:toOpen = 1 or bill.sold_at < :to)
          and (:tenderOpen = 1 or bill.tender in (:tenderList))
          and (:kindOpen = 1 or :kind = 'sale')
          and (:minOpen = 1 or bill.payable >= :minPayable)
          and (:maxOpen = 1 or bill.payable <= :maxPayable)
          and (:discountOpen = 1 or bill.discount > 0)
          and (
            :rxOpen = 1
            or (bill.prescription_number is not null and bill.prescription_number <> '')
          )
          and (
            :productOpen = 1
            or exists (
              select 1 from bill_line line
              where line.bill_id = bill.id and line.product_id = :productId
            )
          )
          and (
            :paidOpen = 1
            or (:paidStatus = 'paid' and bill.paid >= bill.payable)
            or (:paidStatus = 'unpaid' and bill.paid <= 0)
            or (:paidStatus = 'partial' and bill.paid > 0 and bill.paid < bill.payable)
          )
          and (
            :textOpen = 1
            or lower(bill.number) like :needle escape '!'
            or lower(bill.patient_name) like :needle escape '!'
            or bill.patient_phone like :needle escape '!'
            or lower(bill.tender) like :needle escape '!'
            or (:tenderHit = 1 and bill.tender in (:tenders))
          )
        union all
        select 'return', sale_return.id, sale_return.recorded_at, sale_return.code
        from sale_return
        join bill on bill.id = sale_return.bill_id
        where sale_return.pharmacy_id = :pharmacyId
          and bill.channel in (:channels)
          and (:fromOpen = 1 or sale_return.recorded_at >= :from)
          and (:toOpen = 1 or sale_return.recorded_at < :to)
          and (:tenderOpen = 1 or bill.tender in (:tenderList))
          and (:kindOpen = 1 or :kind = 'return')
          and (:minOpen = 1 or sale_return.amount >= :minPayable)
          and (:maxOpen = 1 or sale_return.amount <= :maxPayable)
          and (:discountOpen = 1 or bill.discount > 0)
          and (
            :rxOpen = 1
            or (bill.prescription_number is not null and bill.prescription_number <> '')
          )
          and (
            :productOpen = 1
            or exists (
              select 1 from bill_line line
              where line.bill_id = bill.id and line.product_id = :productId
            )
          )
          and (
            :paidOpen = 1
            or (:paidStatus = 'paid' and bill.paid >= bill.payable)
            or (:paidStatus = 'unpaid' and bill.paid <= 0)
            or (:paidStatus = 'partial' and bill.paid > 0 and bill.paid < bill.payable)
          )
          and (
            :textOpen = 1
            or lower(sale_return.code) like :needle escape '!'
            or lower(bill.patient_name) like :needle escape '!'
            or bill.patient_phone like :needle escape '!'
            or lower(bill.tender) like :needle escape '!'
            or (:tenderHit = 1 and bill.tender in (:tenders))
          )
      ) papers
      """;

  @Query(
      value = REGISTER + " order by at desc, code desc limit :limit offset :offset",
      nativeQuery = true)
  List<Object[]> papers(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("channels") List<String> channels,
      @Param("fromOpen") int fromOpen,
      @Param("from") Instant from,
      @Param("toOpen") int toOpen,
      @Param("to") Instant to,
      @Param("textOpen") int textOpen,
      @Param("needle") String needle,
      @Param("tenderHit") int tenderHit,
      @Param("tenders") List<String> tenders,
      @Param("tenderOpen") int tenderOpen,
      @Param("tenderList") List<String> tenderList,
      @Param("paidOpen") int paidOpen,
      @Param("paidStatus") String paidStatus,
      @Param("kindOpen") int kindOpen,
      @Param("kind") String kind,
      @Param("minOpen") int minOpen,
      @Param("minPayable") BigDecimal minPayable,
      @Param("maxOpen") int maxOpen,
      @Param("maxPayable") BigDecimal maxPayable,
      @Param("discountOpen") int discountOpen,
      @Param("rxOpen") int rxOpen,
      @Param("productOpen") int productOpen,
      @Param("productId") String productId,
      @Param("limit") int limit,
      @Param("offset") long offset);

  @Query(value = "select count(*) from (" + REGISTER + ") counted", nativeQuery = true)
  long countPapers(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("channels") List<String> channels,
      @Param("fromOpen") int fromOpen,
      @Param("from") Instant from,
      @Param("toOpen") int toOpen,
      @Param("to") Instant to,
      @Param("textOpen") int textOpen,
      @Param("needle") String needle,
      @Param("tenderHit") int tenderHit,
      @Param("tenders") List<String> tenders,
      @Param("tenderOpen") int tenderOpen,
      @Param("tenderList") List<String> tenderList,
      @Param("paidOpen") int paidOpen,
      @Param("paidStatus") String paidStatus,
      @Param("kindOpen") int kindOpen,
      @Param("kind") String kind,
      @Param("minOpen") int minOpen,
      @Param("minPayable") BigDecimal minPayable,
      @Param("maxOpen") int maxOpen,
      @Param("maxPayable") BigDecimal maxPayable,
      @Param("discountOpen") int discountOpen,
      @Param("rxOpen") int rxOpen,
      @Param("productOpen") int productOpen,
      @Param("productId") String productId);

  @Query(
      """
      select coalesce(sum(bill.payable), 0)
      from Bill bill
      where bill.pharmacyId = :pharmacyId
        and bill.soldAt >= :from
        and bill.soldAt < :to
      """)
  BigDecimal monthSales(
      @Param("pharmacyId") UUID pharmacyId, @Param("from") Instant from, @Param("to") Instant to);

  Optional<Bill> findByPharmacyIdAndNumber(UUID pharmacyId, String number);

  Optional<Bill> findByPharmacyIdAndId(UUID pharmacyId, UUID id);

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
