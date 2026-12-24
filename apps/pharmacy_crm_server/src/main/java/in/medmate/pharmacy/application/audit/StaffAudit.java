package in.medmate.pharmacy.application.audit;

import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.domain.audit.StaffAuditRow.Person;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The one writer of the staff audit log. Every staff change calls {@link #write} in its own
 * transaction, so the change and its row are saved together or not at all.
 */
@Component
public class StaffAudit {

  private static final Logger log = LoggerFactory.getLogger(StaffAudit.class);
  private static final Person SYSTEM = new Person(null, "System", "");

  private final StaffAuditRepository rows;
  private final AccountRepository accounts;
  private final AppClock clock;
  private final TransactionTemplate own;

  public StaffAudit(
      StaffAuditRepository rows,
      AccountRepository accounts,
      AppClock clock,
      PlatformTransactionManager main) {
    this.rows = rows;
    this.accounts = accounts;
    this.clock = clock;
    this.own = new TransactionTemplate(main);
    this.own.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  /**
   * Fails without a transaction. Pharmacies, riders and customers who use the same service leave no
   * row, and neither does a call that changed nothing.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void write(AuditEntry entry) {
    save(entry, null, null);
  }

  /** For work that no person started, such as an order that expired. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void system(AuditEntry entry) {
    rows.saveAndFlush(
        StaffAuditRow.of(
            entry.unattended(), SYSTEM, RequestOrigin.current(), null, null, clock.instant()));
  }

  /**
   * For the catalogue, which is a second database. Call it inside the catalogue transaction, before
   * anything of the change is committed. It saves {@code started} at once, and {@code done} or
   * {@code failed} when the change has ended. After a crash neither of them follows.
   */
  public void catalogue(AuditEntry entry) {
    UUID started = own.execute(state -> save(entry, StaffAuditRow.STARTED, null));
    if (started == null) {
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            // Unknown means that the commit gave no answer. The row stays open for AuditCheck.
            if (status != STATUS_UNKNOWN) {
              confirm(entry, started, status == STATUS_COMMITTED);
            }
          }
        });
  }

  /** The change has ended, so a failure must not reach the person. AuditCheck finds the row. */
  private void confirm(AuditEntry entry, UUID started, boolean saved) {
    String phase = saved ? StaffAuditRow.DONE : StaffAuditRow.FAILED;
    try {
      own.executeWithoutResult(state -> save(entry, phase, started));
    } catch (RuntimeException exception) {
      log.error("Catalogue change was not closed audit_id={} phase={}", started, phase, exception);
    }
  }

  private UUID save(AuditEntry entry, String phase, UUID started) {
    Principal actor = CurrentPrincipal.require();
    if (!actor.staff() || !entry.changed()) {
      return null;
    }
    String name = accounts.findById(actor.accountId()).map(Account::getDisplayName).orElse(null);
    String roles = actor.kind() == AccountKind.ADMIN ? "admin" : String.join(",", actor.subtypes());
    StaffAuditRow row =
        StaffAuditRow.of(
            entry,
            new Person(actor.accountId(), name, roles),
            RequestOrigin.current(),
            phase,
            started,
            clock.instant());
    rows.saveAndFlush(row);
    return row.getId();
  }
}
