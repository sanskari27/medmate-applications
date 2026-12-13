package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.riders.ports.DeliveredOrders;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class NoOrders implements DeliveredOrders {

  @Override
  public int count(UUID accountId) {
    return 0;
  }
}
