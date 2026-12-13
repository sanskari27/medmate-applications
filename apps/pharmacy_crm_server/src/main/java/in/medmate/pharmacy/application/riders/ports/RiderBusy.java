package in.medmate.pharmacy.application.riders.ports;

import java.util.UUID;

public interface RiderBusy {

  boolean busy(UUID accountId);

  void setBusy(UUID accountId, boolean busy);
}
