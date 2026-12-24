package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderWalletEntryRepository extends JpaRepository<RiderWalletEntry, UUID> {

  boolean existsByAccountIdAndOrderId(UUID accountId, UUID orderId);

  List<RiderWalletEntry> findByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  /**
   * What the later entries of the wallet add up to. With the balance of now it gives the balance
   * right after one cash-out was asked for. Null when that cash-out has no entry.
   */
  @Query(
      """
      select coalesce(sum(later.amount), 0) from RiderWalletEntry debit
      left join RiderWalletEntry later
        on later.accountId = debit.accountId and later.createdAt > debit.createdAt
      where debit.cashoutId = :cashout and debit.amount < 0
      group by debit.id
      """)
  Integer since(@Param("cashout") UUID cashoutId);

  @Query(
      """
      select e from RiderWalletEntry e
      where e.accountId = :rider and e.createdAt >= :from and e.createdAt < :until
      order by e.createdAt, e.id
      """)
  List<RiderWalletEntry> between(
      @Param("rider") UUID rider, @Param("from") Instant from, @Param("until") Instant until);
}
