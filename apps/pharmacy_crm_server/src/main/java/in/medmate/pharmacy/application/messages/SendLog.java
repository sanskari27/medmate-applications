package in.medmate.pharmacy.application.messages;

import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.PushWorker;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.domain.messages.SentMessage.To;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Remembers which SMS and push messages left. The message matters more than its row: a row is
 * written in the background, and one that cannot be written never stops a sign-in.
 */
@Component
public class SendLog {

  private static final Logger log = LoggerFactory.getLogger(SendLog.class);

  private final SentMessageRepository messages;
  private final AccountRepository accounts;
  private final PushWorker worker;
  private final AppClock clock;

  public SendLog(
      SentMessageRepository messages,
      AccountRepository accounts,
      PushWorker worker,
      AppClock clock) {
    this.messages = messages;
    this.accounts = accounts;
    this.worker = worker;
    this.clock = clock;
  }

  /** An SMS code left, or the provider refused it with this error. The code itself is not asked. */
  public void code(String phone, String accountType, String purpose, String error) {
    Instant now = clock.instant();
    To to = new To(phone, accountType, null, null, null);
    background(
        () -> messages.save(SentMessage.ended(SentMessage.SMS, codeType(purpose), to, error, now)));
  }

  /** The code that confirms the address of a member of staff. */
  public void emailCode(String phone, String address, UUID accountId, String error) {
    Instant now = clock.instant();
    To to = new To(phone, null, address, "staff", accountId.toString());
    background(
        () -> messages.save(SentMessage.ended(SentMessage.EMAIL, "email_code", to, error, now)));
  }

  /** Somebody typed the right code, so the SMS arrived. */
  public void codeUsed(String phone, String accountType, String purpose) {
    Instant now = clock.instant();
    background(
        () ->
            messages
                .findFirstByPhoneAndAccountTypeAndTypeAndUsedAtIsNullOrderByAtDesc(
                    phone, accountType, codeType(purpose))
                .ifPresent(
                    row -> {
                      row.use(now);
                      messages.save(row);
                    }));
  }

  /** One push message to one device. The caller is in the background already. */
  public void push(Notice notice, String error) {
    quietly(
        () -> {
          String phone = accounts.findById(notice.accountId()).map(Account::getPhone).orElse(null);
          To to =
              new To(
                  phone,
                  notice.audience().name().toLowerCase(Locale.ROOT),
                  null,
                  recordType(notice.type()),
                  notice.subjectId());
          messages.save(
              SentMessage.ended(SentMessage.PUSH, notice.type(), to, error, clock.instant()));
        });
  }

  private void background(Runnable write) {
    worker.execute(() -> quietly(write));
  }

  private static void quietly(Runnable write) {
    try {
      write.run();
    } catch (RuntimeException exception) {
      // Without the details, because a refused row quotes the phone number.
      log.warn("A row of the send log was not written: {}", exception.getClass().getSimpleName());
    }
  }

  private static String codeType(String purpose) {
    return switch (purpose) {
      case "signup" -> "sign_up_code";
      case "pin_reset" -> "pin_reset_code";
      default -> "sign_in_code";
    };
  }

  private static String recordType(String noticeType) {
    return switch (noticeType) {
      case "order_available" -> "order";
      case "rider_verification" -> "rider";
      default -> noticeType;
    };
  }
}
