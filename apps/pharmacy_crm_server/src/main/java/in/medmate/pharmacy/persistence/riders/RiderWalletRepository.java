package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderWallet;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderWalletRepository extends JpaRepository<RiderWallet, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select wallet from RiderWallet wallet where wallet.accountId = :accountId")
  Optional<RiderWallet> lock(@Param("accountId") UUID accountId);

  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into rider_wallet (account_id, balance, updated_at)
          values (:accountId, 0, :now)
          on conflict do nothing
          """,
      nativeQuery = true)
  int openIfMissing(@Param("accountId") UUID accountId, @Param("now") Instant now);
}
