package in.medmate.pharmacy.application.audit;

import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Duration;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lists catalogue changes that were started and reported neither done nor failed, for example
 * because the server stopped. Nobody knows if the catalogue has them, so they return every night.
 */
@Component
public class AuditCheck {

  private static final Logger log = LoggerFactory.getLogger(AuditCheck.class);

  private final StaffAuditRepository rows;
  private final AppClock clock;

  public AuditCheck(StaffAuditRepository rows, AppClock clock) {
    this.rows = rows;
    this.clock = clock;
  }

  // shortcut: an error in the server log, send it to the alert addresses once they exist (Task 4)
  @Scheduled(cron = "0 45 3 * * *", zone = "Asia/Kolkata")
  @SchedulerLock(name = "auditCheck", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
  public void unfinished() {
    List<StaffAuditRow> open = rows.unfinished(clock.instant().minus(Duration.ofMinutes(10)));
    for (StaffAuditRow row : open) {
      log.error(
          "Catalogue change was started and never confirmed audit_id={} record={} at={}",
          row.getId(),
          row.getRecordId(),
          row.getAt());
    }
  }
}
