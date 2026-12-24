package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.messages.Outbox.Email;
import in.medmate.pharmacy.application.messages.SendLog;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.EmailAddresses;
import in.medmate.pharmacy.domain.identity.EmailConfirmation;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.EmailConfirmationRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ACC-14: staff and admins set the address for their alerts, each only their own. A new address
 * counts after its code was typed by the same person. Until then the old one gets the alerts.
 */
@Service
public class StaffEmailService {

  public record Waiting(String email, Instant expiresAt) {}

  /**
   * @param proposed what an admin typed for a new person. It needs a code like every other address
   */
  public record View(String email, Waiting waiting, String proposed) {}

  private static final String SET = "staff.email_set";
  private static final String WAITING = "waiting";
  private static final String CODE =
      """
      Your code is %s. Type it on the page "Your account" in the MedMate admin portal.
      It works once and ends after 24 hours.

      If you did not ask for this, delete this message.
      """;
  private static final String CHANGED =
      """
      Alerts for your MedMate account now go to %s and no longer to this address.

      If you did not change this, tell another MedMate admin now.
      """;

  private final AccountRepository accounts;
  private final EmailConfirmationRepository confirmations;
  private final IdentityCommits commits;
  private final SecretHasher secrets;
  private final MailSender mail;
  private final SendLog sendLog;
  private final Outbox outbox;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public StaffEmailService(
      AccountRepository accounts,
      EmailConfirmationRepository confirmations,
      IdentityCommits commits,
      SecretHasher secrets,
      MailSender mail,
      SendLog sendLog,
      Outbox outbox,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.accounts = accounts;
    this.confirmations = confirmations;
    this.commits = commits;
    this.secrets = secrets;
    this.mail = mail;
    this.sendLog = sendLog;
    this.outbox = outbox;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public View view() {
    return view(accounts.findById(person()).orElseThrow());
  }

  /**
   * Sends a code to the new address. A second call replaces the first code. This email does not go
   * through the outbox: a code must never be stored in the send log, and the person waits for it
   * and must see at once when it did not leave. An older code works until a new one has left.
   */
  public View ask(String typed) {
    UUID id = person();
    String address = EmailAddresses.clean(typed);
    if (address == null) {
      throw ApiException.badRequest("Enter a valid email address.");
    }
    if (!mail.configured()) {
      throw ApiException.unavailable("Email is not set up yet. No code was sent.");
    }
    Account account = transactions.execute(state -> admit(id, address));
    String code = secrets.otpCode();
    String problem = send(address, code);
    sendLog.emailCode(account.getPhone(), address, id, problem);
    transactions.executeWithoutResult(state -> asked(id, address, secrets.hash(code), problem));
    if (problem != null) {
      throw ApiException.unavailable("The code was not sent. " + problem);
    }
    return view(account);
  }

  /** Null when the mail server took it. */
  private String send(String address, String code) {
    try {
      mail.send(UUID.randomUUID(), address, "Confirm your email address", CODE.formatted(code));
      return null;
    } catch (SendFailure failure) {
      return failure.getMessage();
    }
  }

  private Account admit(UUID id, String address) {
    Account account = accounts.lockById(id).orElseThrow();
    if (address.equalsIgnoreCase(account.getEmail())) {
      throw ApiException.badRequest("This address is confirmed already.");
    }
    if (!commits.admit(new SendLimit("email:" + id, AuthRules.PHONE_SEND_CAP), clock.instant())) {
      throw ApiException.tooManyRequests("Too many codes were sent. Try again in 15 minutes.");
    }
    return account;
  }

  private void asked(UUID id, String address, String hash, String problem) {
    accounts.lockById(id);
    String before = confirmations.findById(id).map(EmailConfirmation::getEmail).orElse(null);
    if (problem == null) {
      confirmations.save(new EmailConfirmation(id, address, hash, clock.instant()));
    }
    audit.write(
        AuditEntry.of(SET, "staff", id)
            .change("email", before, address)
            .change("status", before == null ? null : WAITING, problem == null ? WAITING : "failed")
            .reason(problem));
  }

  /** A wrong code is refused, but the try still counts. */
  @Transactional(noRollbackFor = ApiException.class)
  public View confirm(String code) {
    Account account = accounts.lockById(person()).orElseThrow();
    EmailConfirmation waiting = confirmations.findById(account.getId()).orElse(null);
    if (waiting == null || !waiting.take(clock.instant())) {
      throw ApiException.badRequest("This code has ended. Send a new code.");
    }
    if (code == null || !secrets.matches(code.trim(), waiting.getCodeHash())) {
      throw ApiException.badRequest("This code is not right. Check the newest email.");
    }
    String old = account.getEmail();
    account.setEmail(waiting.getEmail());
    confirmations.delete(waiting);
    audit.write(
        AuditEntry.of(SET, "staff", account.getId())
            .change("email", old, account.getEmail())
            .change("status", WAITING, "confirmed"));
    if (old != null) {
      outbox.email(
          new Email(
              "email_changed",
              old,
              account.getPhone(),
              "Your address for MedMate alerts changed",
              CHANGED.formatted(MessageRules.masked(account.getEmail())),
              "staff",
              account.getId()));
    }
    return new View(account.getEmail(), null, null);
  }

  private View view(Account account) {
    return new View(
        account.getEmail(),
        confirmations
            .findById(account.getId())
            .filter(row -> row.open(clock.instant()))
            .map(row -> new Waiting(row.getEmail(), row.getExpiresAt()))
            .orElse(null),
        account.getProposedEmail());
  }

  private static UUID person() {
    Principal principal = CurrentPrincipal.require();
    if (!principal.staff() || principal.disabled()) {
      throw ApiException.forbidden("This page is for MedMate staff.");
    }
    return principal.accountId();
  }
}
