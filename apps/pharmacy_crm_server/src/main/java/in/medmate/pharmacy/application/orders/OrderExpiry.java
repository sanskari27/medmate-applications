package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Cancels orders that nobody paid for or answered, so stock and credit do not stay tied up. */
@Component
public class OrderExpiry {

  private static final Logger log = LoggerFactory.getLogger(OrderExpiry.class);

  private final CustomerOrderRepository orders;
  private final OrderCancellation cancellation;
  private final TransactionTemplate transactions;
  private final AppClock clock;
  private final Map<String, Duration> limits = new LinkedHashMap<>();

  public OrderExpiry(
      CustomerOrderRepository orders,
      OrderCancellation cancellation,
      TransactionTemplate transactions,
      AppClock clock,
      @Value("${app.orders.payment-expiry:30m}") Duration payment,
      @Value("${app.orders.prescription-expiry:24h}") Duration prescription,
      @Value("${app.orders.confirmation-expiry:2h}") Duration confirmation) {
    this.orders = orders;
    this.cancellation = cancellation;
    this.transactions = transactions;
    this.clock = clock;
    limits.put(OrderRules.PAYMENT_PENDING, payment);
    limits.put(OrderRules.PRESCRIPTION_PENDING, prescription);
    limits.put(OrderRules.CONFIRMATION_PENDING, confirmation);
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  @SchedulerLock(name = "orderExpiry", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
  public void sweep() {
    limits.forEach(
        (status, limit) -> {
          Instant before = clock.instant().minus(limit);
          for (UUID id : orders.staleIds(status, before, Limit.of(200))) {
            expire(id, status, before);
          }
        });
  }

  private void expire(UUID id, String status, Instant before) {
    try {
      transactions.executeWithoutResult(
          state -> {
            CustomerOrder order = orders.lock(id).orElse(null);
            if (order != null
                && status.equals(order.getStatus())
                && order.getUpdatedAt().isBefore(before)) {
              cancellation.byOthers(order, OrderRules.expired(status), null);
            }
          });
    } catch (RuntimeException exception) {
      log.error("Order {} could not be expired", id, exception);
    }
  }
}
