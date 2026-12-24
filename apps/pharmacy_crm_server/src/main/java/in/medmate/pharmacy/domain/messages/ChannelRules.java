package in.medmate.pharmacy.domain.messages;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * When a channel works, and when its failures alert. The numbers of the alert are from document 20.
 */
public final class ChannelRules {

  public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
  public static final int FAILURE_PERCENT = 20;
  public static final int FAILURE_MINIMUM = 10;
  public static final Duration UNUSED_WINDOW = Duration.ofMinutes(30);

  /** An outage ends after so many sign-ins without a failed code after the first of them. */
  public static final int PROOF = 3;

  /** What failed in this time still speaks against the end of an outage. */
  public static final Duration PROOF_WINDOW = Duration.ofHours(1);

  /** An outage that lasts alerts again after this time. */
  public static final Duration ALERT_AGAIN = Duration.ofDays(1);

  /** The server sends an email within seconds. One that waits longer is a sign that none leaves. */
  public static final Duration LATE = Duration.ofMinutes(10);

  public static final String NOT_SET_UP = "not_set_up";
  public static final String NO_MESSAGES = "no_messages";
  public static final String WORKS = "works";
  public static final String SOME_FAIL = "some_fail";
  public static final String FAILS = "fails";

  private static final int IN_A_ROW = 3;

  private static final LocalTime OPENS = LocalTime.of(8, 0);
  private static final LocalTime CLOSES = LocalTime.of(22, 0);

  /** Both ends belong to it. It is empty when the last moment is before the first. */
  public record Window(Instant from, Instant to) {}

  public record Tally(long failed, long all) {}

  /**
   * What is known about a channel.
   *
   * @param stuck emails that wait although a try failed, or for longer than {@link #LATE}
   * @param faultAt the last sign of a fault of the channel itself in an email that waits
   * @param faultsInARow messages that failed since the last one that was sent. {@link
   *     MessageRules#OWN_FAULTS} are not among them
   * @param refusedReceivers different addresses that the mail server refused since the last
   *     success, in emails that wait and in those that failed
   */
  public record Figures(
      boolean setUp,
      boolean outage,
      Tally last15,
      Tally last24,
      long stuck,
      Instant faultAt,
      Instant lastSuccessAt,
      long faultsInARow,
      long refusedReceivers) {}

  ChannelRules() {}

  /** The one place that decides whether a channel works. Screens only show the result. */
  public static String state(Figures now) {
    if (!now.setUp()) {
      return NOT_SET_UP;
    }
    // One or two failures can be a lost phone or a wrong address, unless nothing arrived for a day.
    boolean nothingArrives = now.last24().failed() == now.last24().all();
    if (now.outage()
        || emailsStay(now)
        || now.faultsInARow() >= IN_A_ROW
        // A daily limit or a blocked domain looks like a wrong address, but for every receiver.
        || now.refusedReceivers() >= IN_A_ROW
        || now.faultsInARow() > 0 && nothingArrives) {
      return FAILS;
    }
    Tally last24 = new Tally(now.last24().failed() + now.stuck(), now.last24().all() + now.stuck());
    if (now.lastSuccessAt() == null && last24.all() == 0) {
      return NO_MESSAGES;
    }
    return tooMany(now.last15()) || tooMany(last24) ? SOME_FAIL : WORKS;
  }

  /** Nothing was sent since the channel last failed to take an email. */
  private static boolean emailsStay(Figures now) {
    return now.faultAt() != null
        && (now.lastSuccessAt() == null || now.faultAt().isAfter(now.lastSuccessAt()));
  }

  public static boolean open(Instant now, ZoneId zone) {
    LocalTime time = LocalTime.ofInstant(now, zone);
    return !time.isBefore(OPENS) && !time.isAfter(CLOSES);
  }

  /**
   * Whether an outage is over. All figures are about codes sent after the alert. Few customers are
   * enough: only the sign-ins count, not how long they took.
   *
   * @param signIns codes that were used and were sent after the last failed one
   */
  public static boolean worksAgain(boolean open, Tally lastHour, long signIns) {
    return open && signIns >= PROOF && !tooMany(lastHour);
  }

  /** The last minutes, without the part outside the service hours. */
  public static Window inService(Instant now, Duration length, ZoneId zone) {
    LocalDate day = LocalDate.ofInstant(now, zone);
    Instant opens = day.atTime(OPENS).atZone(zone).toInstant();
    Instant closes = day.atTime(CLOSES).atZone(zone).toInstant();
    Instant from = now.minus(length);
    return new Window(from.isBefore(opens) ? opens : from, now.isAfter(closes) ? closes : now);
  }

  /** True when the whole time was in service hours. */
  public static boolean full(Window window, Duration length) {
    return Duration.between(window.from(), window.to()).equals(length);
  }

  private static boolean tooMany(Tally codes) {
    return codes.failed() * 100 > codes.all() * FAILURE_PERCENT;
  }

  /**
   * Null when nothing took part, because 0 of 0 is not "no failures". 0 and 100 mean none and all,
   * so a share close to them is not rounded to them.
   */
  public static Integer percent(Tally codes) {
    if (codes.all() == 0) {
      return null;
    }
    int percent = (int) Math.round(codes.failed() * 100.0 / codes.all());
    if (percent == 0 && codes.failed() > 0) {
      return 1;
    }
    return percent == 100 && codes.failed() < codes.all() ? Integer.valueOf(99) : percent;
  }

  public static String failing(Tally codes) {
    return codes.all() >= FAILURE_MINIMUM && tooMany(codes)
        ? "%d of %d SMS codes failed in the last %d minutes."
            .formatted(codes.failed(), codes.all(), FAILURE_WINDOW.toMinutes())
        : null;
  }

  public static String unused(long sent, long used) {
    return sent > 0 && used == 0
        ? "Nobody used an SMS code in the last %d minutes, and people asked for %d."
            .formatted(UNUSED_WINDOW.toMinutes(), sent)
        : null;
  }
}
