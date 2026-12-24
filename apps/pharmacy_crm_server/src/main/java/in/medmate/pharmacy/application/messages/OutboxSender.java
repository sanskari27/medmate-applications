package in.medmate.pharmacy.application.messages;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Due;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.SecretText;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedRuntimeException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the emails that wait. A try is booked before the mail server is called, and no database
 * transaction is open during the call. So a slow mail server holds nothing up, and after a restart
 * an email goes on with its next try.
 */
@Component
public class OutboxSender {

  private static final Logger log = LoggerFactory.getLogger(OutboxSender.class);
  private static final int BATCH = 50;

  private final SentMessageRepository messages;
  private final AccountRepository accounts;
  private final MailSender mail;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public OutboxSender(
      SentMessageRepository messages,
      AccountRepository accounts,
      MailSender mail,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.messages = messages;
    this.accounts = accounts;
    this.mail = mail;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 10_000, initialDelay = 10_000)
  @SchedulerLock(name = "outboxSender", lockAtMostFor = "PT5M", lockAtLeastFor = "PT1S")
  public void send() {
    Instant now = clock.instant();
    // Without a mail account an email only waits. It fails when its 24 hours are over.
    Instant before = mail.configured() ? now : now.minus(MessageRules.RETRY_FOR);
    Set<UUID> stay = new HashSet<>();
    for (Due due : messages.due(now, before, Limit.of(BATCH))) {
      if (stay.contains(due.getId())) {
        continue;
      }
      if (!olderOnesLeft(due.getId(), stay)) {
        later(due);
      } else if (!attempt(due)) {
        stay.add(due.getId());
      }
    }
  }

  /**
   * Emails about one record arrive in order. The older ones are tried now, although their own next
   * try can be hours away, so that a new alert leaves as soon as the mail server is back.
   *
   * @param stay emails that failed in this round and are not tried twice in it
   */
  private boolean olderOnesLeft(UUID id, Set<UUID> stay) {
    for (Due older : messages.older(id, MessageRules.UNREADABLE)) {
      if (stay.contains(older.getId()) || !attempt(older)) {
        stay.add(older.getId());
        return false;
      }
    }
    return true;
  }

  /** False when the email still waits and holds up the newer ones about the same record. */
  private boolean attempt(Due due) {
    try {
      return deliver(due);
    } catch (RuntimeException exception) {
      // One row must not stop the others. The class is enough, a refused row quotes an address.
      log.error(
          "Email could not be handled id={} problem={}",
          due.getId(),
          exception.getClass().getSimpleName());
      if (!unreadable(exception)) {
        return false;
      }
      keep(due);
      return true;
    }
  }

  /** The email waits for an older one. That counts as a try, so the gaps grow. */
  private void later(Due due) {
    claim(due, Duration.ZERO);
  }

  /** False when another server has it, or had it since the list was read. */
  private boolean claim(Due due, Duration time) {
    Instant now = clock.instant();
    return transactions.execute(
            state ->
                messages.claim(
                    due.getId(), due.getAttempts(), now, now.plus(time), nextTry(due, now)))
        == 1;
  }

  private static Instant nextTry(Due due, Instant now) {
    return MessageRules.nextTry(due.getAt(), due.getAttempts() + 1, now);
  }

  /** A wrong data key can be put right. So the text stays until the 24 hours are over. */
  private void keep(Due due) {
    Instant now = clock.instant();
    if (now.isBefore(due.getAt().plus(MessageRules.RETRY_FOR))) {
      transactions.executeWithoutResult(
          state -> messages.postpone(due.getId(), MessageRules.UNREADABLE, now, nextTry(due, now)));
    } else {
      giveUp(due.getId(), MessageRules.UNREADABLE);
    }
  }

  @Scheduled(cron = "0 20 3 * * *", zone = "Asia/Kolkata")
  @SchedulerLock(name = "sendLogPurge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
  public void purge() {
    Instant before = clock.instant().minus(MessageRules.KEEP);
    transactions.executeWithoutResult(state -> messages.deleteOlder(before));
  }

  /** False when it still waits. */
  private boolean deliver(Due due) {
    SentMessage message = messages.findById(due.getId()).orElseThrow();
    // The alert can be up to 24 hours old, and the admin can be gone since.
    if (Outbox.ADMIN.equals(message.getAccountType())
        && !accounts.existsByAccountTypeAndDisabledFalseAndEmailIgnoreCase(
            Outbox.ADMIN, message.getEmail())) {
      giveUp(due.getId(), MessageRules.NO_ADMIN);
      return true;
    }
    if (!claim(due, MessageRules.ONE_TRY)) {
      return false;
    }
    String problem = send(message);
    return transactions.execute(state -> finish(message, problem));
  }

  /** Null when the mail server took it. */
  private String send(SentMessage message) {
    if (!mail.configured()) {
      return "Email is not set up.";
    }
    try {
      mail.send(message.getId(), message.getEmail(), message.getSubject(), message.getBody());
      return null;
    } catch (SendFailure failure) {
      log.warn("Email was not sent id={} reason={}", message.getId(), failure.getMessage());
      return failure.getMessage();
    }
  }

  private static boolean unreadable(RuntimeException exception) {
    return exception instanceof NestedRuntimeException nested
        && nested.contains(SecretText.Unreadable.class);
  }

  private void giveUp(UUID id, String problem) {
    transactions.executeWithoutResult(
        state -> {
          if (messages.fail(id, problem, clock.instant()) == 1) {
            record(messages.findById(id).orElseThrow());
          }
        });
  }

  private boolean finish(SentMessage message, String problem) {
    SentMessage row = messages.findById(message.getId()).orElseThrow();
    row.tried(problem, clock.instant());
    messages.save(row);
    if (SentMessage.WAITING.equals(row.getState())) {
      return false;
    }
    record(row);
    return true;
  }

  private void record(SentMessage row) {
    audit.system(
        AuditEntry.of("message." + row.getState(), row.getRecordType(), row.getRecordId())
            .change("kind", null, row.getType())
            .change("status", SentMessage.WAITING, row.getState())
            .reason(row.getError()));
  }
}
