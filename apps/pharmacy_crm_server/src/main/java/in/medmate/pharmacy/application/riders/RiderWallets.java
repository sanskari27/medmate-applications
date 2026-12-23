package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.persistence.riders.RiderWalletRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Opens and locks a rider wallet. The lock also guards the cash the rider holds. */
@Component
public class RiderWallets {

  private final RiderWalletRepository wallets;
  private final AppClock clock;

  public RiderWallets(RiderWalletRepository wallets, AppClock clock) {
    this.wallets = wallets;
    this.clock = clock;
  }

  /** The row must not be read before the lock, or the old balance is used. */
  public RiderWallet lock(UUID accountId) {
    wallets.openIfMissing(accountId, clock.instant());
    return wallets
        .lock(accountId)
        .orElseThrow(() -> ApiException.internalError("Wallet could not be opened"));
  }
}
