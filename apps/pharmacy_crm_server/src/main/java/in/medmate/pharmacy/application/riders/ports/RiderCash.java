package in.medmate.pharmacy.application.riders.ports;

import java.math.BigDecimal;
import java.util.UUID;

public interface RiderCash {

  void collect(UUID accountId, UUID orderId, BigDecimal amount);

  BigDecimal held(UUID accountId);
}
