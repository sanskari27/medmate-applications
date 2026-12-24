package in.medmate.pharmacy.application.messages;

import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.domain.messages.SentMessage.To;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way to send an email. The email is saved in the transaction of the caller, so it leaves
 * if and only if the change is saved. {@link OutboxSender} sends it a few seconds later.
 *
 * <p>Text and subject never name a medicine or an illness, and never hold a sign-in code.
 */
@Component
public class Outbox {

  static final String ADMIN = "admin";
  private static final Logger log = LoggerFactory.getLogger(Outbox.class);

  /**
   * @param type a short code for the send log, for example {@code application_approved}
   * @param phone of the same person, so that staff find the email by it and can call
   */
  public record Email(
      String type,
      String address,
      String phone,
      String subject,
      String body,
      String recordType,
      Object recordId) {}

  private final SentMessageRepository messages;
  private final AccountRepository accounts;
  private final AppClock clock;

  public Outbox(SentMessageRepository messages, AccountRepository accounts, AppClock clock) {
    this.messages = messages;
    this.accounts = accounts;
    this.clock = clock;
  }

  /** Fails without a transaction. An address that cannot work gives a failed row, not an error. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void email(Email email) {
    save(email, null);
  }

  /** One email to every active admin with a confirmed address. Returns how many admins get it. */
  @Transactional(propagation = Propagation.MANDATORY)
  public int alertAdmins(
      String type, String subject, String body, String recordType, Object recordId) {
    List<Account> admins = accounts.findByAccountTypeAndDisabledFalseAndEmailIsNotNull(ADMIN);
    for (Account admin : admins) {
      save(
          new Email(type, admin.getEmail(), admin.getPhone(), subject, body, recordType, recordId),
          ADMIN);
    }
    if (admins.isEmpty()) {
      log.error("Alert reached nobody, because no admin has a confirmed address type={}", type);
    }
    return admins.size();
  }

  private void save(Email email, String accountType) {
    messages.save(
        SentMessage.email(
            email.type(),
            new To(
                email.phone(),
                accountType,
                email.address(),
                email.recordType(),
                email.recordId().toString()),
            email.subject(),
            email.body(),
            clock.instant()));
  }
}
