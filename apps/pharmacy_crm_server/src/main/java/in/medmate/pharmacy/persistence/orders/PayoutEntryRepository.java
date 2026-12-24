package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PayoutEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PayoutEntryRepository extends Repository<PayoutEntry, UUID> {

  /** Everything of one shop that no payment contains. */
  interface DueRow {
    UUID getPharmacyId();

    String getPharmacy();

    long getOrders();

    BigDecimal getGoods();

    BigDecimal getDiscount();

    BigDecimal getReturned();

    BigDecimal getCommission();

    BigDecimal getCorrection();

    BigDecimal getHeld();

    BigDecimal getWaiting();

    BigDecimal getToPay();

    BigDecimal getAmount();
  }

  /** Where an entry with this delivery time belongs. A hold comes first. */
  String PAYABLE = " e.held = false and e.deliveredAt <= :before";

  @Query(
      "select e.pharmacyId as pharmacyId, p.name as pharmacy,"
          + " sum(case when e.kind = 'order' then 1 else 0 end) as orders,"
          + " sum(e.goods) as goods, sum(e.discount) as discount, sum(e.returned) as returned,"
          + " sum(e.commission) as commission, sum(e.correction) as correction,"
          + " sum(case when e.held = true then e.amount else 0 end) as held,"
          + " sum(case when e.held = false and e.deliveredAt > :before then e.amount else 0 end)"
          + " as waiting, sum(case when"
          + PAYABLE
          + " then e.amount else 0 end) as toPay, sum(e.amount) as amount"
          + " from PayoutEntry e join Pharmacy p on p.id = e.pharmacyId"
          + " where e.paymentId is null and (:everyShop = true or e.pharmacyId = :pharmacy)"
          + " group by e.pharmacyId, p.name")
  List<DueRow> due(
      @Param("everyShop") boolean everyShop,
      @Param("pharmacy") UUID pharmacyId,
      @Param("before") Instant before);

  /** What the next payment of a shop contains. Null when nothing is payable. */
  @Query(
      "select sum(e.amount) from PayoutEntry e"
          + " where e.paymentId is null and e.pharmacyId = :pharmacy and"
          + PAYABLE)
  BigDecimal payable(@Param("pharmacy") UUID pharmacyId, @Param("before") Instant before);

  /** Open returns and corrections of orders that are in a payment already. */
  @Query(
      """
      select e from PayoutEntry e join PharmacyPayout p on p.id = e.payoutId
      where e.kind <> 'order' and e.paymentId is null and p.paymentId is not null
        and (:held = true or e.held = false)
        and (:everyShop = true or e.pharmacyId = :pharmacy)
        and e.deliveredAt >= :from and e.deliveredAt < :until
      order by e.deliveredAt desc, e.id desc
      """)
  List<PayoutEntry> later(
      @Param("held") boolean held,
      @Param("everyShop") boolean everyShop,
      @Param("pharmacy") UUID pharmacyId,
      @Param("from") Instant from,
      @Param("until") Instant until,
      Limit limit);

  /** The entries of a payment, also after it failed. */
  @Query(
      value =
          """
          select e.* from payout_entry e
          where e.id in (
            select coalesce(i.payout_id, i.correction_id) from pharmacy_payment_item i
            where i.payment_id = :payment)
          order by e.delivered_at, e.payout_id, e.at, e.id
          """,
      nativeQuery = true)
  List<PayoutEntry> ofPayment(@Param("payment") UUID paymentId);

  /** Everything about one order, the order itself first. */
  List<PayoutEntry> findByPayoutIdOrderByAtAscIdAsc(UUID payoutId);

  @Query("select coalesce(sum(e.amount), 0) from PayoutEntry e where e.payoutId = :payout")
  BigDecimal worth(@Param("payout") UUID payoutId);
}
