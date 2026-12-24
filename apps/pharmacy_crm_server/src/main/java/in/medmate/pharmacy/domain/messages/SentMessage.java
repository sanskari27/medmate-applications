package in.medmate.pharmacy.domain.messages;

import in.medmate.pharmacy.domain.identity.EmailAddresses;
import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One message to one person. The log keeps what kind it was and what became of it. Only an email
 * that still waits has a text, and it is encrypted.
 */
@Entity
@Table(name = "send_log")
public class SentMessage {

  public static final String EMAIL = "email";
  public static final String SMS = "sms";
  public static final String PUSH = "push";

  public static final String WAITING = "waiting";
  public static final String SENT = "sent";
  public static final String FAILED = "failed";

  /**
   * Who gets the message, and the record that it is about. An email has an account type only when
   * it is an alert for an admin. {@code OutboxSender} then checks the receiver again.
   */
  public record To(
      String phone, String accountType, String email, String recordType, String recordId) {}

  @Id private UUID id;

  @Column(nullable = false)
  private Instant at;

  @Column(nullable = false, length = 10)
  private String channel;

  @Column(nullable = false, length = 40)
  private String type;

  @Column(nullable = false, length = 10)
  private String state;

  @Column(length = 20)
  private String phone;

  @Column(length = 254)
  private String email;

  @Column(nullable = false, length = 254)
  private String receiver;

  @Column(name = "account_type", length = 20)
  private String accountType;

  @Column(length = 200)
  private String error;

  @Column(name = "record_type", length = 40)
  private String recordType;

  @Column(name = "record_id", length = 80)
  private String recordId;

  @Column(length = 200)
  private String subject;

  @Convert(converter = SecretText.class)
  private String body;

  @Column(nullable = false)
  private int attempts;

  @Column(name = "next_try_at")
  private Instant nextTryAt;

  @Column(name = "busy_until")
  private Instant busyUntil;

  @Column(name = "tried_at")
  private Instant triedAt;

  @Column(name = "ended_at")
  private Instant endedAt;

  @Column(name = "used_at")
  private Instant usedAt;

  protected SentMessage() {}

  private SentMessage(String channel, String type, To to, String receiver, Instant now) {
    this.id = UUID.randomUUID();
    this.at = now;
    this.channel = channel;
    this.type = type;
    this.phone = to.phone();
    this.accountType = to.accountType();
    this.email = to.email();
    this.recordType = to.recordType();
    this.recordId = to.recordId();
    this.receiver = receiver;
  }

  /** An email to send. One without a usable address has failed already, so that staff see it. */
  public static SentMessage email(String type, To to, String subject, String body, Instant now) {
    String address = EmailAddresses.clean(to.email());
    To valid = new To(to.phone(), to.accountType(), address, to.recordType(), to.recordId());
    SentMessage row =
        new SentMessage(
            EMAIL, type, valid, address == null ? "No address" : MessageRules.masked(address), now);
    if (address == null) {
      row.end(MessageRules.NO_ADDRESS, now);
      return row;
    }
    row.state = WAITING;
    row.subject = MessageRules.line(subject);
    row.body = body;
    row.nextTryAt = now;
    return row;
  }

  /** A message that the provider took already, or refused with this error. */
  public static SentMessage ended(String channel, String type, To to, String error, Instant now) {
    String receiver =
        to.email() == null ? MessageRules.maskedPhone(to.phone()) : MessageRules.masked(to.email());
    SentMessage row = new SentMessage(channel, type, to, receiver, now);
    row.end(error, now);
    return row;
  }

  /** A failed try. It is the last one when the 24 hours are over. */
  public void tried(String problem, Instant now) {
    this.busyUntil = null;
    if (problem == null || !now.isBefore(at.plus(MessageRules.RETRY_FOR))) {
      end(problem, now);
      return;
    }
    this.error = problem;
    this.triedAt = now;
  }

  public void use(Instant now) {
    this.usedAt = now;
  }

  private void end(String problem, Instant now) {
    this.state = problem == null ? SENT : FAILED;
    this.error = problem;
    this.endedAt = now;
    this.nextTryAt = null;
    this.subject = null;
    this.body = null;
  }

  public UUID getId() {
    return id;
  }

  public String getChannel() {
    return channel;
  }

  public String getType() {
    return type;
  }

  public String getState() {
    return state;
  }

  public String getEmail() {
    return email;
  }

  public String getAccountType() {
    return accountType;
  }

  public String getError() {
    return error;
  }

  public String getRecordType() {
    return recordType;
  }

  public String getRecordId() {
    return recordId;
  }

  public String getSubject() {
    return subject;
  }

  public String getBody() {
    return body;
  }

  public Instant getNextTryAt() {
    return nextTryAt;
  }
}
