package in.medmate.pharmacy.application.privacy;

import in.medmate.pharmacy.application.audit.RequestOrigin;
import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.audit.StaffAuditRow.Origin;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remembers who opened sensitive data: a prescription, a patient record, an identity scan, a stored
 * document or a full number. When the row cannot be saved, the call fails and so does the view.
 */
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
    viewed(kind, subjectAccountId, recordId, null, null);
  }

  @Transactional
  public void viewed(
      String kind, UUID subjectAccountId, String recordId, String detail, String reason) {
    Principal actor = CurrentPrincipal.require();
    if (!actor.accountId().equals(subjectAccountId)) {
      rows.save(row(actor, kind, subjectAccountId, recordId, detail, reason));
    }
  }

  /**
   * Runs the check of a right. When it refuses staff, the try is saved, and that row survives the
   * roll back of the caller.
   */
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public <T> T guard(
      String kind, UUID subjectAccountId, String recordId, String detail, Supplier<T> check) {
    try {
      return check.get();
    } catch (ApiException refusal) {
      Principal actor = CurrentPrincipal.require();
      if (refusal.getStatus() == HttpStatus.FORBIDDEN && actor.staff()) {
        rows.save(row(actor, kind, subjectAccountId, recordId, detail, null).refuse());
      }
      throw refusal;
    }
  }

  private HealthAccess row(
      Principal actor, String kind, UUID subject, String recordId, String detail, String reason) {
    Origin origin = RequestOrigin.current();
    return HealthAccess.of(
            actor.accountId(), subject, actor.pharmacyId(), kind, recordId, clock.instant())
        .because(AuditFields.text(detail), AuditFields.text(reason))
        .from(origin.requestId(), origin.networkAddress());
  }
}
