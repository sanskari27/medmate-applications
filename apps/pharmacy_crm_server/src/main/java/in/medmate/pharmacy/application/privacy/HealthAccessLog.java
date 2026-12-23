package in.medmate.pharmacy.application.privacy;

import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Remembers who opened a prescription or a patient record. */
@Component
public class HealthAccessLog {

  private final HealthAccessRepository rows;
  private final AppClock clock;

  public HealthAccessLog(HealthAccessRepository rows, AppClock clock) {
    this.rows = rows;
    this.clock = clock;
  }

  /** People who open their own record are not logged. */
  @Transactional
  public void viewed(String kind, UUID subjectAccountId, String recordId) {
    Principal actor = CurrentPrincipal.require();
    if (actor.accountId().equals(subjectAccountId)) {
      return;
    }
    rows.save(
        HealthAccess.of(
            actor.accountId(),
            subjectAccountId,
            actor.pharmacyId(),
            kind,
            recordId,
            clock.instant()));
  }
}
