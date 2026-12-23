package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.OrderViews.TrackView;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerOrderService {

  private final CustomerOrderRepository orders;
  private final RiderLocationRepository locations;
  private final OrderRelease release;
  private final OrderCancellation cancellation;
  private final OrderViews views;

  public CustomerOrderService(
      CustomerOrderRepository orders,
      RiderLocationRepository locations,
      OrderRelease release,
      OrderCancellation cancellation,
      OrderViews views) {
    this.orders = orders;
    this.locations = locations;
    this.release = release;
    this.cancellation = cancellation;
    this.views = views;
  }

  @Transactional
  public OrderList list() {
    UUID accountId = customer();
    release.ofCustomer(accountId);
    return views.counted(orders.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId));
  }

  @Transactional
  public OrderView get(UUID orderId) {
    release.ofCustomer(customer());
    return views.show(owned(orderId), true);
  }

  @Transactional
  public OrderView cancel(UUID orderId) {
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!order.getAccountId().equals(customer())) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    if (!OrderRules.cancellable(order.getStatus())) {
      throw ApiException.conflict(OrderRules.CANCEL);
    }
    cancellation.byCustomer(order);
    return views.show(order, true);
  }

  @Transactional(readOnly = true)
  public TrackView track(UUID orderId) {
    Principal actor = CurrentPrincipal.require();
    CustomerOrder order =
        orders.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    boolean customer =
        CustomerAccess.customer(actor) && order.getAccountId().equals(actor.accountId());
    boolean rider =
        actor.kind() == AccountKind.RIDER
            && !actor.disabled()
            && order.getRiderAccountId() != null
            && order.getRiderAccountId().equals(actor.accountId());
    if (!customer && !rider) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    RiderLocation fix = null;
    if (order.getRiderAccountId() != null && OrderRules.carrying(order.getStatus())) {
      fix = locations.findById(order.getRiderAccountId()).orElse(null);
    }
    return views.track(order, fix, customer);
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
