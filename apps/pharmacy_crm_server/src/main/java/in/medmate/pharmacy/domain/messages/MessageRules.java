package in.medmate.pharmacy.domain.messages;

import in.medmate.pharmacy.domain.identity.EmailAddresses;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.shared.text.Masked;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/** The numbers and checks of the send log and the outbox. */
public final class MessageRules {

  public static final Set<String> CHANNELS =
      Set.of(SentMessage.EMAIL, SentMessage.SMS, SentMessage.PUSH);
  public static final Set<String> STATES =
      Set.of(SentMessage.WAITING, SentMessage.SENT, SentMessage.FAILED);

  /** An email that did not leave is tried again for this time, and then it has failed. */
  public static final Duration RETRY_FOR = Duration.ofHours(24);

  /** So long an email belongs to the server that tries it. The mail settings end a try earlier. */
  public static final Duration ONE_TRY = Duration.ofMinutes(5);

  public static final Duration KEEP = Duration.ofDays(180);

  /** Stands for each of {@link #CLINICAL} for people without a right on prescriptions. */
  public static final String CARE = "care";

  public static final Set<String> CLINICAL =
      Set.of(HealthAccess.PRESCRIPTION, HealthAccess.MEDICINE_REQUEST);

  public static final String NO_ADDRESS = "There is no valid email address.";
  public static final String REFUSED = "The mail server refused the address or the message.";
  public static final String NO_ADMIN =
      "The receiver is no longer an active admin with this address.";
  public static final String UNREADABLE = "The saved text of this email could not be read.";
  public static final String APP_GONE = "The app is no longer on this phone.";

  /**
   * Failures of one receiver or one message. They do not say that the channel is broken, unless
   * {@link #REFUSED} meets several receivers, see {@link ChannelRules#state}.
   */
  public static final Set<String> OWN_FAULTS =
      Set.of(NO_ADDRESS, REFUSED, NO_ADMIN, UNREADABLE, APP_GONE);

  private static final Duration LONGEST_GAP = Duration.ofHours(3);

  MessageRules() {}

  /** Shows whose address it is without giving it away. */
  public static String masked(String address) {
    return address.charAt(0) + "•••" + address.substring(address.indexOf('@'));
  }

  public static String maskedPhone(String phone) {
    String tail = Masked.tail(phone);
    return tail == null ? "No number" : tail;
  }

  public static String line(String text) {
    return text.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
  }

  /** After 2, 4, 8 minutes and so on. The last try is at the end of the 24 hours. */
  public static Instant nextTry(Instant at, int attempts, Instant now) {
    Duration gap = Duration.ofMinutes(1L << Math.min(attempts, 10));
    Instant next = now.plus(gap.compareTo(LONGEST_GAP) > 0 ? LONGEST_GAP : gap);
    Instant last = at.plus(RETRY_FOR);
    return now.isBefore(last) && next.isAfter(last) ? last : next;
  }

  /** A phone number or an email address, as the log stores it. Null when it is neither. */
  public static String person(String typed) {
    if (!typed.contains("@")) {
      return PhoneNumbers.normalize(typed);
    }
    String address = EmailAddresses.clean(typed);
    return address == null ? null : address.toLowerCase();
  }
}
