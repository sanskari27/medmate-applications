package in.medmate.pharmacy.application.notifications;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StockDigestSweep {

  private final StockDigestService digest;

  public StockDigestSweep(StockDigestService digest) {
    this.digest = digest;
  }

  @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Kolkata")
  @SchedulerLock(name = "pharmacyStockDigest", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
  public void sweep() {
    digest.run();
  }
}
