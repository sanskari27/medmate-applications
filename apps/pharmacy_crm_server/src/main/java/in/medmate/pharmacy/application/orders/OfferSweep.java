package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.shared.clock.AppClock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OfferSweep {

  private final OfferDispatch dispatch;
  private final AppClock clock;

  public OfferSweep(OfferDispatch dispatch, AppClock clock) {
    this.dispatch = dispatch;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 2000, initialDelay = 2000)
  @SchedulerLock(name = "orderOfferSweep", lockAtMostFor = "PT2S", lockAtLeastFor = "PT1S")
  public void sweep() {
    dispatch.run(clock.instant());
  }
}
