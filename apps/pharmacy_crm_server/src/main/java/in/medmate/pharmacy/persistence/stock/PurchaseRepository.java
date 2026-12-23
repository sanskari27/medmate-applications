package in.medmate.pharmacy.persistence.stock;

import in.medmate.pharmacy.domain.stock.Purchase;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, UUID> {

  Optional<Purchase> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  List<Purchase> findByPharmacyIdAndCodeIn(UUID pharmacyId, Collection<String> codes);

  List<Purchase> findByPharmacyId(UUID pharmacyId);

  List<Purchase> findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
      UUID pharmacyId, java.time.Instant from, java.time.Instant to);

  List<Purchase> findByPharmacyIdAndIdIn(UUID pharmacyId, Collection<UUID> ids);

  boolean existsByPharmacyIdAndDistributorCodeAndInvoiceNoAndInvoiceDateBetween(
      UUID pharmacyId, String distributorCode, String invoiceNo, LocalDate from, LocalDate to);

  @Query(
      """
      select purchase.codeNumber from Purchase purchase
      where purchase.pharmacyId = :pharmacyId
      """)
  List<Integer> codeNumbers(@Param("pharmacyId") UUID pharmacyId);

  String PAPERS =
      """
      select kind, id from (
        select 'purchase' as kind, purchase.id as id, purchase.recorded_at as at, purchase.code as code
        from purchase
        left join distributor
          on distributor.pharmacy_id = purchase.pharmacy_id
         and distributor.code = purchase.distributor_code
        where purchase.pharmacy_id = :pharmacyId
          and (:fromOpen = 1 or purchase.invoice_date >= :from)
          and (:toOpen = 1 or purchase.invoice_date <= :to)
          and (:distributorOpen = 1 or purchase.distributor_code = :distributor)
          and (:productOpen = 1 or purchase.id in (:purchaseIds))
          and (
            :textOpen = 1
            or lower(purchase.code) like :needle
            or lower(purchase.invoice_no) like :needle
            or lower(coalesce(distributor.name, '')) like :needle
          )
        union all
        select 'return', purchase_return.id, purchase_return.recorded_at, purchase_return.code
        from purchase_return
        left join distributor
          on distributor.pharmacy_id = purchase_return.pharmacy_id
         and distributor.code = purchase_return.distributor_code
        where purchase_return.pharmacy_id = :pharmacyId
          and (:fromOpen = 1 or (purchase_return.recorded_at at time zone 'Asia/Kolkata')::date >= :from)
          and (:toOpen = 1 or (purchase_return.recorded_at at time zone 'Asia/Kolkata')::date <= :to)
          and (:distributorOpen = 1 or purchase_return.distributor_code = :distributor)
          and (:productOpen = 1 or purchase_return.purchase_id in (:purchaseIds))
          and (
            :textOpen = 1
            or lower(purchase_return.code) like :needle
            or lower(purchase_return.invoice_no) like :needle
            or lower(coalesce(distributor.name, '')) like :needle
          )
      ) papers
      """;

  @Query(
      value = PAPERS + " order by at desc, code desc limit :limit offset :offset",
      nativeQuery = true)
  List<Object[]> papers(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("fromOpen") int fromOpen,
      @Param("from") java.time.LocalDate from,
      @Param("toOpen") int toOpen,
      @Param("to") java.time.LocalDate to,
      @Param("distributorOpen") int distributorOpen,
      @Param("distributor") String distributor,
      @Param("productOpen") int productOpen,
      @Param("purchaseIds") Collection<UUID> purchaseIds,
      @Param("textOpen") int textOpen,
      @Param("needle") String needle,
      @Param("limit") int limit,
      @Param("offset") long offset);

  @Query(value = "select count(*) from (" + PAPERS + ") counted", nativeQuery = true)
  long countPapers(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("fromOpen") int fromOpen,
      @Param("from") java.time.LocalDate from,
      @Param("toOpen") int toOpen,
      @Param("to") java.time.LocalDate to,
      @Param("distributorOpen") int distributorOpen,
      @Param("distributor") String distributor,
      @Param("productOpen") int productOpen,
      @Param("purchaseIds") Collection<UUID> purchaseIds,
      @Param("textOpen") int textOpen,
      @Param("needle") String needle);
}
