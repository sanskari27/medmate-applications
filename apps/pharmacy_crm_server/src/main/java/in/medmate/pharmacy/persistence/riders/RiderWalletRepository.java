package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderWallet;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderWalletRepository extends JpaRepository<RiderWallet, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select wallet from RiderWallet wallet where wallet.accountId = :accountId")
  Optional<RiderWallet> lock(@Param("accountId") UUID accountId);
}
