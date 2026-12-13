package in.medmate.pharmacy.application.identity.ports;

import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;

public interface AccountDirectory {

  Principal load(UUID accountId);
}
