package in.medmate.pharmacy.application.riders.ports;

import java.util.UUID;

public interface RiderEarnings {

  void creditEarn(UUID accountId, UUID orderId, int rupees);
}
