package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.RecoveryCode;
import in.medmate.pharmacy.domain.identity.RecoveryRules;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** ACC-13: ten codes that let an admin in while no SMS arrives. {@link AuthService} takes them. */
@Service
public class RecoveryCodes {

  /**
   * @param createdAt null when there are none
   */
  public record View(int left, Instant createdAt) {}

  /** The only answer that ever holds the codes. */
  public record Fresh(List<String> codes) {}

  private final RecoveryCodeRepository codes;
  private final AccountRepository accounts;
  private final SecretHasher secrets;
  private final Outbox outbox;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public RecoveryCodes(
      RecoveryCodeRepository codes,
      AccountRepository accounts,
      SecretHasher secrets,
      Outbox outbox,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.codes = codes;
    this.accounts = accounts;
    this.secrets = secrets;
    this.outbox = outbox;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public View view() {
    List<RecoveryCode> rows = codes.findByAccountId(admin());
    return new View(rows.size(), rows.isEmpty() ? null : rows.get(0).getCreatedAt());
  }

  /** New codes end the old ones. */
  public Fresh create() {
    UUID id = admin();
    Instant now = clock.instant();
    List<String> plain =
        IntStream.range(0, RecoveryRules.CODES)
            .mapToObj(at -> secrets.random(RecoveryRules.ALPHABET, RecoveryRules.LENGTH))
            .toList();
    // Slow on purpose, so it is done before the row of the account is locked.
    List<RecoveryCode> rows =
        IntStream.range(0, RecoveryRules.CODES)
            .mapToObj(at -> new RecoveryCode(id, at, secrets.hash(plain.get(at)), now))
            .toList();
    transactions.executeWithoutResult(
        state -> {
          Account person = accounts.lockById(id).orElseThrow();
          if (!person.mayAct(now)) {
            throw ApiException.unauthorized("Session was not accepted.");
          }
          int before = codes.deleteAll(id);
          codes.saveAllAndFlush(rows);
          audit.write(
              AuditEntry.of("admin.recovery_codes", "staff", id)
                  .change("codesLeft", before, rows.size())
                  .change("createdAt", null, now.toString()));
          StaffMails.Text mail = StaffMails.recoveryCreated(person.getDisplayName());
          outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", id);
        });
    return new Fresh(
        IntStream.range(0, plain.size())
            .mapToObj(at -> RecoveryRules.shown(at, plain.get(at)))
            .toList());
  }

  private static UUID admin() {
    Principal actor = CurrentPrincipal.require();
    if (actor.kind() != AccountKind.ADMIN) {
      throw ApiException.forbidden("Recovery codes are for admins.");
    }
    return actor.accountId();
  }
}
