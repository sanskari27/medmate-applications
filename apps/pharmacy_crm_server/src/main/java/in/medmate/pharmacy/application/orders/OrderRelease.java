package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Sends orders to the pharmacy once their prescription is approved. */
@Component
public class OrderRelease {

  private final CustomerOrderRepository orders;
  private final PrescriptionCover cover;
  private final OrderBook book;

  public OrderRelease(CustomerOrderRepository orders, PrescriptionCover cover, OrderBook book) {
    this.orders = orders;
    this.cover = cover;
    this.book = book;
  }

  public void ofCustomer(UUID accountId) {
    release(orders.waitingOfCustomer(accountId, OrderRules.PRESCRIPTION_PENDING));
  }

  public void ofPharmacy(UUID pharmacyId) {
    release(orders.waitingOfPharmacy(pharmacyId, OrderRules.PRESCRIPTION_PENDING));
  }

  /** Takes ids, not orders: the lock must read the current status and not a copy. */
  private void release(List<UUID> ids) {
    for (UUID id : ids) {
      CustomerOrder order = orders.lock(id).orElse(null);
      if (order != null
          && OrderRules.PRESCRIPTION_PENDING.equals(order.getStatus())
          && cover.covers(order)) {
        book.move(order, OrderRules.CONFIRMATION_PENDING, null);
      }
    }
  }
}
