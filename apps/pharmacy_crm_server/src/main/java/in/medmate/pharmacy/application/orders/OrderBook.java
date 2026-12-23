package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class OrderBook {

  private final CustomerOrderRepository orders;
  private final CustomerOrderEventRepository events;
  private final Notices notices;
  private final RiderBusy duty;
  private final AppClock clock;
  private final PharmacyNotice pharmacy;

  public OrderBook(
      CustomerOrderRepository orders,
      CustomerOrderEventRepository events,
      Notices notices,
      RiderBusy duty,
      AppClock clock,
      PharmacyNotice pharmacy) {
    this.orders = orders;
    this.events = events;
    this.notices = notices;
    this.duty = duty;
    this.clock = clock;
    this.pharmacy = pharmacy;
  }

  public void move(CustomerOrder order, String status, String note) {
    move(order, status, note, null);
  }

  public void move(CustomerOrder order, String status, String note, UUID actorId) {
    UUID rider = order.getRiderAccountId();
    order.setStatus(status);
    order.setStatusNote(note);
    order.setUpdatedAt(clock.instant());
    orders.save(order);
    events.save(CustomerOrderEvent.open(order.getId(), status, note, actorId, clock.instant()));
    String news = OrderRules.news(status);
    if (news != null) {
      notices.send(
          new Notice(
              order.getAccountId(),
              Audience.CUSTOMER,
              "order",
              "Order update",
              news,
              order.getId().toString()));
    }
    pharmacy.orderMoved(order, status);
    if (rider != null && !OrderRules.carrying(status)) {
      duty.setBusy(rider, false);
    }
  }
}
