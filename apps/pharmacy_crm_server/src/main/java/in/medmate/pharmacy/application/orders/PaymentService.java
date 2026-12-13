package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Charge;
import in.medmate.pharmacy.application.orders.ports.Payments.Session;
import in.medmate.pharmacy.application.orders.ports.Payments.Verified;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

  private final Payments payments;
  private final WebhookLog log;
  private final PaymentSettlement settlement;
  private final CustomerOrderRepository orders;
  private final OrderViews views;
  private final AppClock clock;

  public PaymentService(
      Payments payments,
      WebhookLog log,
      PaymentSettlement settlement,
      CustomerOrderRepository orders,
      OrderViews views,
      AppClock clock) {
    this.payments = payments;
    this.log = log;
    this.settlement = settlement;
    this.orders = orders;
    this.views = views;
    this.clock = clock;
  }

  public void ingest(String timestamp, byte[] body, String signature) {
    Verified verified = payments.verify(timestamp, body, signature);
    if (!verified.accepted()) {
      throw ApiException.unauthorized(OrderRules.SIGNATURE);
    }
    log.keep(verified);
    settlement.apply(verified.orderId(), verified.amount(), verified.status());
  }

  public String returnTarget(String orderId) {
    return payments.returnTarget(orderId);
  }

  @Transactional(readOnly = true)
  public OrderView confirm(UUID orderId) {
    return views.show(owned(orderId), true);
  }

  @Transactional
  public OrderView reopen(UUID orderId) {
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!order.getAccountId().equals(customer())) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    if (!OrderRules.PAYMENT_PENDING.equals(order.getStatus())
        || !OrderRules.online(order.getPaymentMethod())) {
      throw ApiException.conflict("Order is not payable online");
    }
    Session session =
        payments.open(
            new Charge(
                order.getId().toString(),
                order.getPayable(),
                order.getPatientPhone(),
                order.getPaymentMethod()));
    order.setCashfreeOrderId(session.orderId());
    order.setPaymentSessionId(session.sessionId());
    order.setUpdatedAt(clock.instant());
    orders.save(order);
    return views.show(order, true);
  }

  private CustomerOrder owned(UUID orderId) {
    CustomerOrder order =
        orders.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!order.getAccountId().equals(customer())) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    return order;
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
