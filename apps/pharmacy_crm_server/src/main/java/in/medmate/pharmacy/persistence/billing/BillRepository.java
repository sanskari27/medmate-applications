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

  List<Bill> findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(
      UUID pharmacyId, Instant from, Instant to);

  String ON_CREDIT =
      """
      bill.pharmacyId = :pharmacyId
        and (bill.tender in ('udhaar', 'hospital')
          or bill.channel = 'hospital'
          or exists (
            select 1 from PatientUdhaar due
            where due.pharmacyId = bill.pharmacyId and due.number = bill.number))
      """;

  /** Bills that were not fully paid when they were sold. */
  @Query("select bill from Bill bill where " + ON_CREDIT)
  List<Bill> onCredit(@Param("pharmacyId") UUID pharmacyId);

  List<Bill> findTop6ByPharmacyIdOrderBySoldAtDescNumberDesc(UUID pharmacyId);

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
          and (:tenderOpen = 1 or (:tender <> 'return' and bill.tender = :tender))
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
          and (:tenderOpen = 1 or :tender = 'return')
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
            or lower('return') like :needle escape '!'
            or (:tenderHit = 1 and 'return' in (:tenders))
          )
      ) papers
      """;

  @Query(
      value =
          REGISTER
              + """
               where (:cursorOpen = 1
                 or at < :cursorAt
                 or (at = :cursorAt and code < :cursorCode))
               order by at desc, code desc
               limit :limit offset :offset
              """,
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
      @Param("tender") String tender,
      @Param("paidOpen") int paidOpen,
      @Param("paidStatus") String paidStatus,
      @Param("cursorOpen") int cursorOpen,
      @Param("cursorAt") Instant cursorAt,
      @Param("cursorCode") String cursorCode,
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
      @Param("tender") String tender,
      @Param("paidOpen") int paidOpen,
      @Param("paidStatus") String paidStatus);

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
