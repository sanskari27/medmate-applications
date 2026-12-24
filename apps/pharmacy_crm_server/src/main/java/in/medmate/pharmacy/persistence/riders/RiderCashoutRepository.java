package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.persistence.approvals.PaidOnce;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderCashoutRepository extends JpaRepository<RiderCashout, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select cashout from RiderCashout cashout where cashout.id = :id")
  Optional<RiderCashout> lock(@Param("id") UUID id);

  /**
   * A cash-out that somebody can still pay, or that counts for the limit of one person.
   *
   * @param asked a request to a second person waits for it
   */
  record Open(
      UUID id,
      UUID accountId,
      int amount,
      String status,
      String kind,
      String accountNumber,
      String upiId,
      Instant createdAt,
      Instant sentAt,
      UUID sentBy,
      Instant decidedAt,
      UUID decidedBy,
      UUID approvalId,
      Instant approvedAt,
      boolean asked) {}

  /**
   * All of them that wait, are on their way, were paid after this moment, or failed and were sent
   * after it. A failed one counts, because the money can have left. The rows are values and not
   * entities, so a second call reads the database again.
   */
  // shortcut: every rider at once, because the numbers are encrypted and only the server can
  // compare
  // them. With tens of thousands of cash-outs a day, store a keyed hash of the number
  @Query(
      """
      select new in.medmate.pharmacy.persistence.riders.RiderCashoutRepository$Open(
        c.id, c.accountId, c.amount, c.status, c.payoutKind, c.accountNumber, c.upiId, c.createdAt,
        c.sentAt, c.sentBy, c.decidedAt, c.decidedBy, c.approvalId, c.approvedAt,
        case when exists (
          select 1 from ApprovalRequest r where r.id = c.approvalId and r.state = 'waiting')
          then true else false end)
      from RiderCashout c
      where c.status in ('requested', 'sent')
        or c.status = 'paid' and c.decidedAt > :since
        or c.status = 'failed' and coalesce(c.sentAt, c.decidedAt) > :since
      """)
  List<Open> open(@Param("since") Instant since);

  @Query(
      """
      select cast(c.amount as BigDecimal) as amount, c.decidedAt as at from RiderCashout c
      where c.accountId = :rider and c.status = 'paid'
      order by c.amount desc, c.decidedAt desc
      """)
  List<PaidOnce> largest(@Param("rider") UUID rider, Limit one);

  /**
   * An empty text turns a filter off. The name is the one of {@code rider_cash_state}.
   *
   * @param text a part of the name
   * @param key a part of the reference, in small letters and without spaces
   */
  @Query(
      """
      select c from RiderCashout c
      where (:status = '' or c.status = :status)
        and (:text = '' or replace(lower(c.reference), ' ', '') like :key escape '\\'
          or exists (select 1 from Account a left join RiderProfile p on p.accountId = a.id
            where a.id = c.accountId
              and lower(coalesce(p.name, a.displayName)) like :text escape '\\'))
      """)
  Page<RiderCashout> search(
      @Param("status") String status,
      @Param("text") String text,
      @Param("key") String key,
      Pageable page);

  List<RiderCashout> findTop10ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  /** Everything about the cash-outs of one rider that happened on one day. */
  @Query(
      """
      select c from RiderCashout c
      where c.accountId = :rider
        and (c.createdAt >= :from and c.createdAt < :until
          or c.decidedAt >= :from and c.decidedAt < :until
          or c.failedAt >= :from and c.failedAt < :until)
      order by c.createdAt, c.id
      """)
  List<RiderCashout> between(
      @Param("rider") UUID rider, @Param("from") Instant from, @Param("until") Instant until);
}
