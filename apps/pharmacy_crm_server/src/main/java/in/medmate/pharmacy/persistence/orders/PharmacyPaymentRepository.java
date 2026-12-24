package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.persistence.approvals.PaidOnce;
import in.medmate.pharmacy.persistence.approvals.ReceiverSum;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Lock the row of the pharmacy before every change, see {@code PharmacyRepository.lockById}. */
public interface PharmacyPaymentRepository extends JpaRepository<PharmacyPayment, UUID> {

  /** Without the payment itself, so that it is read only after the shop is locked. */
  @Query("select p.pharmacyId from PharmacyPayment p where p.id = :id")
  Optional<UUID> shopOf(@Param("id") UUID id);

  /** An empty text, or no pharmacy, turns a filter off. */
  @Query(
      """
      select p from PharmacyPayment p
      where (:status = '' or p.status = :status)
        and (:everyShop = true or p.pharmacyId = :pharmacy)
        and (:reference = '' or lower(p.reference) like :reference escape '\\')
        and p.preparedAt >= :from and p.preparedAt < :until
      order by p.preparedAt desc, p.id
      """)
  Page<PharmacyPayment> search(
      @Param("status") String status,
      @Param("everyShop") boolean everyShop,
      @Param("pharmacy") UUID pharmacyId,
      @Param("reference") String reference,
      @Param("from") Instant from,
      @Param("until") Instant until,
      Pageable page);

  @Query(
      """
      select p from PharmacyPayment p
      where p.pharmacyId = :pharmacy and p.status in ('prepared', 'approved', 'sent')
      order by p.preparedAt, p.id
      """)
  List<PharmacyPayment> live(@Param("pharmacy") UUID pharmacyId);

  /** Payments that can still be stopped and have an entry of this order, also only a correction. */
  @Query(
      """
      select p from PharmacyPayment p
      where p.status in ('prepared', 'approved')
        and p.id in (select e.paymentId from PayoutEntry e where e.payoutId = :payout)
      order by p.preparedAt, p.id
      """)
  List<PharmacyPayment> stoppable(@Param("payout") UUID payoutId);

  /**
   * What counts for the limit of one person: paid after this moment, or on its way there. A failed
   * one counts from the moment it was sent, because the money can have left. Otherwise one person
   * could make the same transfer again and again with "failed" in between. A payment that needs a
   * second person and has none yet counts through its waiting request.
   */
  String COUNTS =
      """
       (p.status in ('approved', 'sent')
         or p.status = 'prepared' and p.secondPerson = false
         or p.status = 'paid' and p.paidAt > :since
         or p.status = 'failed' and p.sentAt > :since)
      """;

  @Query(
      "select p.pharmacyId as receiverId, sum(p.total) as amount from PharmacyPayment p"
          + " where p.pharmacyId in :pharmacies and"
          + COUNTS
          + " group by p.pharmacyId")
  List<ReceiverSum> committed(
      @Param("pharmacies") Collection<UUID> pharmacies, @Param("since") Instant since);

  /** The same payments as {@link #committed}, one line for each. */
  @Query(
      "select p.total as amount, p.status as state,"
          + " case when p.status = 'failed' then p.sentAt"
          + " else coalesce(p.paidAt, p.sentAt, p.approvedAt, p.preparedAt) end as at,"
          + " case when p.status = 'approved' then null"
          + " else coalesce(p.paidBy, p.sentBy, p.preparedBy) end as paidBy,"
          + " p.approvalId as approvalId from PharmacyPayment p where p.pharmacyId = :pharmacy and"
          + COUNTS)
  List<CountedPayment> counted(@Param("pharmacy") UUID pharmacy, @Param("since") Instant since);

  @Query(
      """
      select p.total as amount, p.paidAt as at from PharmacyPayment p
      where p.pharmacyId = :pharmacy and p.status = 'paid'
      order by p.total desc, p.paidAt desc
      """)
  List<PaidOnce> largest(@Param("pharmacy") UUID pharmacy, Limit one);

  /** Puts every payable entry of the shop into the payment. */
  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into pharmacy_payment_item (payment_id, payout_id, correction_id, amount)
          select :payment, case when kind = 'order' then id end, case when kind <> 'order' then id end,
                 amount
          from payout_entry
          where pharmacy_id = :pharmacy and payment_id is null and not held
            and delivered_at <= :before
          """,
      nativeQuery = true)
  int fill(
      @Param("payment") UUID paymentId,
      @Param("pharmacy") UUID pharmacyId,
      @Param("before") Instant before);

  /**
   * @param to the payment itself, or null when its entries are due again
   */
  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          with orders as (
            update pharmacy_payout set payment_id = cast(:to as uuid)
            where id in (select payout_id from pharmacy_payment_item where payment_id = :payment)
          )
          update payout_correction set payment_id = cast(:to as uuid)
          where id in (select correction_id from pharmacy_payment_item where payment_id = :payment)
          """,
      nativeQuery = true)
  void move(@Param("payment") UUID paymentId, @Param("to") UUID to);
}
