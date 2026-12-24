package in.medmate.pharmacy.application.messages;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.messages.ChannelOutage;
import in.medmate.pharmacy.domain.messages.ChannelRules;
import in.medmate.pharmacy.domain.messages.ChannelRules.Tally;
import in.medmate.pharmacy.domain.messages.ChannelRules.Window;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.persistence.messages.ChannelOutageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Counts;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Tells the admins when sign-in codes do not arrive, and once more when they arrive again. */
@Component
public class ChannelWatch {

  private static final Logger log = LoggerFactory.getLogger(ChannelWatch.class);
  private static final String SMS = SentMessage.SMS;
  private static final DateTimeFormatter SEEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);

  private final SentMessageRepository messages;
  private final ChannelOutageRepository outages;
  private final SmsSender sms;
  private final Outbox outbox;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public ChannelWatch(
      SentMessageRepository messages,
      ChannelOutageRepository outages,
      SmsSender sms,
      Outbox outbox,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.messages = messages;
    this.outages = outages;
    this.sms = sms;
    this.outbox = outbox;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  @SchedulerLock(name = "channelWatch", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
  public void check() {
    // Without a provider no code leaves at all. Channel health says so, and production needs one.
    if (sms.configured()) {
      transactions.executeWithoutResult(state -> look(clock.instant()));
    }
  }

  private void look(Instant now) {
    Window recent = ChannelRules.inService(now, ChannelRules.FAILURE_WINDOW, clock.zone());
    String failing = ChannelRules.failing(tally(recent.from(), recent.to()));
    String problem = failing == null ? unused(now) : failing;
    ChannelOutage open = outages.findByChannelAndEndedAtIsNull(SMS).orElse(null);
    if (open == null) {
      if (problem == null) {
        return;
      }
      log.error("SMS codes are failing: {}", problem);
      open = outages.save(new ChannelOutage(SMS, problem, failing != null, now));
      record("working", "failing", problem);
    } else if (problem != null) {
      open.seen(problem, failing != null, now);
    } else if (worksAgain(open, now)) {
      up(open, now);
      return;
    }
    // Again each minute until somebody can be told.
    if (open.alertDue(now) && down(open) > 0) {
      open.alert(now);
    }
  }

  private Tally tally(Instant from, Instant to) {
    Counts codes = messages.ended(SMS, from, to, MessageRules.OWN_FAULTS);
    return new Tally(codes.getFailed(), codes.getTotal());
  }

  /** A code of the last minutes may still be typed, so only those that ended their time count. */
  private String unused(Instant now) {
    Window window = ChannelRules.inService(now, ChannelRules.UNUSED_WINDOW, clock.zone());
    if (!ChannelRules.full(window, ChannelRules.UNUSED_WINDOW)) {
      return null;
    }
    long sent = tally(window.from(), now.minus(AuthRules.OTP_TTL)).all();
    return ChannelRules.unused(sent, messages.countByUsedAtGreaterThanEqual(window.from()));
  }

  /** Silence is no proof. People must have signed in with codes that were sent after the alert. */
  private boolean worksAgain(ChannelOutage open, Instant now) {
    Instant alert = open.getStartedAt();
    Tally lastHour = tally(later(alert, now.minus(ChannelRules.PROOF_WINDOW)), now);
    return ChannelRules.worksAgain(
        ChannelRules.open(now, clock.zone()), lastHour, messages.signIns(SMS, alert));
  }

  private static Instant later(Instant one, Instant other) {
    return one.isAfter(other) ? one : other;
  }

  /** Returns how many admins get it. */
  private int down(ChannelOutage open) {
    return outbox.alertAdmins(
        "channel_down",
        "SMS sign-in codes are failing",
        """
        %s
        Last seen on %s. The outage started on %s.

        People may not be able to sign in. What to do now:
        1. Open Channel health in the admin portal.
        2. Call the SMS provider.
        3. Do not sign anybody out. People who are signed in stay signed in.
        4. Pharmacies can sign in with their PIN.

        You get this message once a day until codes work again, and one more when they do.
        """
            .formatted(open.getProblem(), seen(open.getSeenAt()), seen(open.getStartedAt())),
        "channel",
        SMS);
  }

  private String seen(Instant at) {
    return SEEN.format(at.atZone(clock.zone()));
  }

  private void up(ChannelOutage open, Instant now) {
    log.info("SMS codes work again");
    open.end(now);
    if (open.alerted()) {
      outbox.alertAdmins(
          "channel_up",
          "SMS sign-in codes work again",
          "People sign in with SMS codes again. You do not need to do anything.\n",
          "channel",
          SMS);
    }
    record("failing", "working", null);
  }

  private void record(String before, String after, String reason) {
    audit.system(
        AuditEntry.of("channel.alert", "channel", SMS)
            .change("status", before, after)
            .reason(reason));
  }
}
