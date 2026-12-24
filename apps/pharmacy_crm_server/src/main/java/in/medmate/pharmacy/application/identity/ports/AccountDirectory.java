package in.medmate.pharmacy.application.identity.ports;

import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;

public interface AccountDirectory {

  /** {@code disabled} is true for everybody who may not act now, so also for a suspended admin. */
  Principal load(UUID accountId);

  /** As {@link #load}, but refuses a token that was issued before all sessions were ended. */
  Principal signedIn(UUID accountId, int epoch);
}
