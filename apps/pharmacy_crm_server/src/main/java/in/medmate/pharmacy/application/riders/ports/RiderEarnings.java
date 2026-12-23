package in.medmate.pharmacy.application.riders.ports;

import java.util.UUID;

public interface RiderEarnings {

  void creditEarn(UUID accountId, UUID orderId, int rupees);

  /** Pays the bonus of the stage that this delivery reaches, if there is one. */
  void creditBonus(UUID accountId, UUID orderId, int deliveredToday);
}
