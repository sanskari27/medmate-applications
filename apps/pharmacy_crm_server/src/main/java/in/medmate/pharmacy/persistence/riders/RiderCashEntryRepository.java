package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderCashEntryRepository extends JpaRepository<RiderCashEntry, UUID> {

  interface Holding {
    UUID getAccountId();

    BigDecimal getHeld();
  }

  @Query(
      "select coalesce(sum(entry.amount), 0) from RiderCashEntry entry"
          + " where entry.accountId = :accountId")
  BigDecimal held(@Param("accountId") UUID accountId);

  @Query(
      """
      select entry.accountId as accountId, sum(entry.amount) as held
      from RiderCashEntry entry
      group by entry.accountId
      having sum(entry.amount) > 0
      order by sum(entry.amount) desc
      """)
  List<Holding> holdings();

  Optional<RiderCashEntry> findByAccountIdAndIdempotencyKey(UUID accountId, String key);

  List<RiderCashEntry> findTop100ByAccountIdOrderByRecordedAtDescIdDesc(UUID accountId);
}
