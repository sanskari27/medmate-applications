package in.medmate.pharmacy.application.riders.ports;

import java.util.UUID;

public interface DeliveredOrders {

  int count(UUID accountId);
}
