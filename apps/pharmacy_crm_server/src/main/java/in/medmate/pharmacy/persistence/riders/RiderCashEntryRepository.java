package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.persistence.approvals.ReceiverSum;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderCashEntryRepository extends JpaRepository<RiderCashEntry, UUID> {

  /** Both sums of one rider, read at one moment. */
  interface Sums {
    BigDecimal getHeld();

    BigDecimal getOwed();

    /** Everything but the collections: what people recorded about this rider. */
    BigDecimal getRecorded();
  }

  @Query(
      """
      select coalesce(sum(entry.amount), 0) as held, coalesce(sum(entry.owed), 0) as owed,
             coalesce(sum(case when entry.kind = 'collected' then 0 else entry.amount end), 0)
               as recorded
      from RiderCashEntry entry
      where entry.accountId = :accountId
      """)
  Sums sums(@Param("accountId") UUID accountId);

  @Query(
      """
      select coalesce(sum(entry.amount), 0) as held, coalesce(sum(entry.owed), 0) as owed,
             0 as recorded
      from RiderCashEntry entry
      where entry.accountId = :accountId and entry.recordedAt < :moment
      """)
  Sums sumsBefore(@Param("accountId") UUID accountId, @Param("moment") Instant moment);

  Optional<RiderCashEntry> findByIdAndAccountId(UUID id, UUID accountId);

  Optional<RiderCashEntry> findByAccountIdAndIdempotencyKey(UUID accountId, String key);

  List<RiderCashEntry> findByAccountIdAndKind(UUID accountId, String kind);

  List<RiderCashEntry> findByReferenceKey(String referenceKey);

  /** The corrections of each rider after this moment, for the limit of one person. */
  @Query(
      """
      select entry.accountId as receiverId,
             sum(case when entry.amount <> 0 then abs(entry.amount) else abs(entry.owed) end) as amount
      from RiderCashEntry entry
      where entry.accountId in :riders and entry.kind = 'correction' and entry.recordedAt > :since
      group by entry.accountId
      """)
  List<ReceiverSum> corrected(
      @Param("riders") Collection<UUID> riders, @Param("since") Instant since);
}
