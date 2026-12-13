package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OtpFailures {

  private final CustomerOrderRepository orders;

  public OtpFailures(CustomerOrderRepository orders) {
    this.orders = orders;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public int bump(UUID orderId) {
    CustomerOrder order = orders.lock(orderId).orElse(null);
    if (order == null) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    int next = order.getDeliveryOtpAttempts() + 1;
    order.setDeliveryOtpAttempts(next);
    orders.save(order);
    return next;
  }
}
