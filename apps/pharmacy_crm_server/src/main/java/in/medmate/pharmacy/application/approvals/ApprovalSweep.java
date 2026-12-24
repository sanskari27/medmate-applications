package in.medmate.pharmacy.application.approvals;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Ends old requests, and runs what the only admin asked for when the wait is over. */
@Component
public class ApprovalSweep {

  private final Approvals approvals;

  public ApprovalSweep(Approvals approvals) {
    this.approvals = approvals;
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  @SchedulerLock(name = "approvalSweep", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
  public void sweep() {
    approvals.tick();
  }
}
