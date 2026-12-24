package in.medmate.pharmacy.application.messages;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.messages.ChannelOutage;
import in.medmate.pharmacy.domain.messages.ChannelRules;
import in.medmate.pharmacy.domain.messages.ChannelRules.Figures;
import in.medmate.pharmacy.domain.messages.ChannelRules.Tally;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.ChannelOutageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Counts;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Line;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Waiting;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Support, compliance and admins see which messages arrived. */
@Service
public class MessageReader {

  /** All may be empty. Phone also takes an email address. */
  public record Query(
      String phone,
      String record,
      String channel,
      String state,
      String type,
      String page,
      String size) {}

  /** Without the text, the full number and the full address. */
  public record Row(
      UUID id,
      Instant at,
      String channel,
      String type,
      String receiver,
      String state,
      String error,
      String recordType,
      String recordId,
      int attempts,
      Instant nextTryAt,
      Instant endedAt,
      Instant usedAt) {}

  public record Rows(List<Row> rows, int page, int size, long total) {}

  public record Share(long sent, long failed, Integer failedPercent) {}

  /**
   * @param state from {@link ChannelRules#state}
   * @param stuck emails that wait although a try failed, or for too long
   */
  public record Channel(
      String channel,
      String state,
      Share last15,
      Share last24,
      long waiting,
      long stuck,
      Instant oldestWaitingAt,
      Instant lastSuccessAt,
      Instant failingSince) {}

  private final SentMessageRepository messages;
  private final ChannelOutageRepository outages;
  private final SmsSender sms;
  private final MailSender mail;
  private final Fcm fcm;
  private final AccountRepository accounts;
  private final StaffAudit audit;
  private final AppClock clock;

  public MessageReader(
      SentMessageRepository messages,
      ChannelOutageRepository outages,
      SmsSender sms,
      MailSender mail,
      Fcm fcm,
      AccountRepository accounts,
      StaffAudit audit,
      AppClock clock) {
    this.messages = messages;
    this.outages = outages;
    this.sms = sms;
    this.mail = mail;
    this.fcm = fcm;
    this.accounts = accounts;
    this.audit = audit;
    this.clock = clock;
  }

  /** A search for one person leaves a row, also one that finds nothing. The value is not in it. */
  @Transactional
  public Rows search(Query query) {
    Principal principal = reader();
    boolean clinical = StaffRight.PRESCRIPTIONS_ACT.allows(principal);
    PageRules.Page window = PageRules.parse(query.page(), query.size());
    if (window == null) {
      throw ApiException.badRequest("Page is not valid");
    }
    String typed = text(query.phone());
    String person = typed.isEmpty() ? "" : MessageRules.person(typed);
    if (person == null) {
      throw ApiException.badRequest("Enter a full phone number or a full email address.");
    }
    String type = text(query.type());
    Page<Line> found =
        messages.search(
            person,
            text(query.record()),
            known(query.channel(), MessageRules.CHANNELS, "Channel is not recognised."),
            known(query.state(), MessageRules.STATES, "State is not recognised."),
            !clinical && MessageRules.CLINICAL.contains(type) ? MessageRules.CARE : type,
            PageRequest.of(window.page() - 1, window.size()));
    if (!person.isEmpty()) {
      audit.write(
          AuditEntry.of("message.search", "send_log", accountsOf(person))
              .change("kind", null, person.contains("@") ? "email" : "phone"));
    }
    return new Rows(
        found.stream().map(line -> row(line, clinical)).toList(),
        window.page(),
        window.size(),
        found.getTotalElements());
  }

  @Transactional(readOnly = true)
  public List<Channel> channels() {
    reader();
    return List.of(
        channel(SentMessage.SMS, sms.configured()),
        channel(SentMessage.EMAIL, mail.configured()),
        channel(SentMessage.PUSH, fcm.configured()));
  }

  /** The accounts that were looked for. An address of a shop has none of its own. */
  private String accountsOf(String person) {
    List<UUID> found =
        person.contains("@")
            ? List.of()
            : accounts.findByPhone(person).stream().map(Account::getId).toList();
    return found.isEmpty()
        ? "unknown"
        : String.join(",", found.stream().map(UUID::toString).toList());
  }

  private Channel channel(String name, boolean setUp) {
    Instant now = clock.instant();
    Tally last15 = ended(name, now.minus(ChannelRules.FAILURE_WINDOW), now);
    Tally last24 = ended(name, now.minus(Duration.ofHours(24)), now);
    Waiting waiting = messages.waiting(name, now.minus(ChannelRules.LATE), MessageRules.OWN_FAULTS);
    Instant success = messages.last(name, SentMessage.SENT);
    Instant outage =
        outages.findByChannelAndEndedAtIsNull(name).map(ChannelOutage::getStartedAt).orElse(null);
    Instant since = success == null ? Instant.EPOCH : success;
    long faults = messages.ended(name, since, now, MessageRules.OWN_FAULTS).getFaults();
    long refused = messages.refused(name, MessageRules.REFUSED, since);
    return new Channel(
        name,
        ChannelRules.state(
            new Figures(
                setUp,
                outage != null,
                last15,
                last24,
                waiting.getStuck(),
                faultAt(waiting),
                success,
                faults,
                refused)),
        share(last15),
        share(last24),
        waiting.getTotal(),
        waiting.getStuck(),
        waiting.getOldestAt(),
        success,
        outage);
  }

  /** An email that was never tried shows from the moment it is late that nothing leaves. */
  private static Instant faultAt(Waiting waiting) {
    return Stream.of(
            Optional.ofNullable(waiting.getFaultAt()),
            Optional.ofNullable(waiting.getUntriedAt()).map(at -> at.plus(ChannelRules.LATE)))
        .flatMap(Optional::stream)
        .max(Comparator.naturalOrder())
        .orElse(null);
  }

  private Tally ended(String channel, Instant from, Instant to) {
    Counts counts = messages.ended(channel, from, to, MessageRules.OWN_FAULTS);
    return new Tally(counts.getFailed(), counts.getTotal());
  }

  private static Share share(Tally codes) {
    return new Share(codes.all() - codes.failed(), codes.failed(), ChannelRules.percent(codes));
  }

  private static Row row(Line row, boolean clinical) {
    boolean care = !clinical && MessageRules.CLINICAL.contains(row.getType());
    return new Row(
        row.getId(),
        row.getAt(),
        row.getChannel(),
        care ? MessageRules.CARE : row.getType(),
        row.getReceiver(),
        row.getState(),
        row.getError(),
        care ? null : row.getRecordType(),
        care ? null : row.getRecordId(),
        row.getAttempts(),
        row.getNextTryAt(),
        row.getEndedAt(),
        row.getUsedAt());
  }

  private static String known(String raw, Set<String> values, String problem) {
    String value = text(raw);
    if (!value.isEmpty() && !values.contains(value)) {
      throw ApiException.badRequest(problem);
    }
    return value;
  }

  private static String text(String raw) {
    return raw == null ? "" : raw.trim();
  }

  private static Principal reader() {
    Principal principal = CurrentPrincipal.require();
    if (!StaffRight.MESSAGES_READ.allows(principal)) {
      throw ApiException.forbidden("The send log is for support, compliance and admins.");
    }
    return principal;
  }
}
