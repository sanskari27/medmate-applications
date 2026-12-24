package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderTexts;
import in.medmate.pharmacy.domain.riders.RiderTexts.Text;
import in.medmate.pharmacy.persistence.riders.RiderCashLineRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Tells a rider about money. The app shows the same words again in its lists. */
@Component
class RiderNews {

  private final RiderCashLineRepository lines;
  private final Notices notices;
  private final AppClock clock;

  RiderNews(RiderCashLineRepository lines, Notices notices, AppClock clock) {
    this.lines = lines;
    this.notices = notices;
    this.clock = clock;
  }

  /** The entry must be written already. */
  void cash(UUID accountId, UUID entryId) {
    send(
        accountId,
        "rider_cash",
        RiderTexts.cash(lines.findByAccountIdAndId(accountId, entryId), clock.zone()),
        entryId);
  }

  void cashout(RiderCashout row) {
    send(row.getAccountId(), "rider_cashout", RiderTexts.cashout(row, clock.zone()), row.getId());
  }

  private void send(UUID rider, String type, Text text, UUID subject) {
    notices.send(
        new Notice(rider, Audience.RIDER, type, text.title(), text.body(), subject.toString()));
  }
}
