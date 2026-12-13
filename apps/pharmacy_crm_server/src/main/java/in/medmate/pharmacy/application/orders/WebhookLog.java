package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.orders.ports.Payments.Verified;
import in.medmate.pharmacy.domain.orders.CashfreeEvent;
import in.medmate.pharmacy.persistence.orders.CashfreeEventRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookLog {

  private final CashfreeEventRepository events;
  private final AppClock clock;

  public WebhookLog(CashfreeEventRepository events, AppClock clock) {
    this.events = events;
    this.clock = clock;
  }

  @Transactional
  public void keep(Verified verified) {
    if (events.findByDigest(verified.digest()).isPresent()) {
      return;
    }
    events.saveAndFlush(
        CashfreeEvent.open(
            verified.digest(),
            verified.orderId().toString(),
            verified.status(),
            verified.amount(),
            clock.instant()));
  }
}
