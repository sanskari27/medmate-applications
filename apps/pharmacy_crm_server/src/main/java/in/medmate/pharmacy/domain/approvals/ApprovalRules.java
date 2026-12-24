package in.medmate.pharmacy.domain.approvals;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/** When money needs a second person, and how long a request waits. */
public final class ApprovalRules {

  /** One person alone can pay this much to one receiver within {@link #TOTAL_OVER}. */
  // shortcut: the same for everybody and fixed here, the settings (doc 21) make it editable
  public static final BigDecimal LIMIT = new BigDecimal("5000.00");

  public static final Duration TOTAL_OVER = Duration.ofHours(24);
  public static final Duration EXPIRES_AFTER = Duration.ofHours(72);

  /** The only admin has nobody to ask, so the action waits this long and an alert goes out. */
  public static final Duration ONLY_ADMIN_WAITS = Duration.ofHours(24);

  /**
   * An admin could add an account on a second phone, ask with it and approve. So another admin
   * decides the requests of an account for this long after an admin gave it access.
   */
  public static final Duration OWN_ACCOUNT_WAITS = Duration.ofDays(7);

  /** The limit for a screen: what one person can pay to one receiver, and within how many hours. */
  public record OnePerson(String amount, long hours) {}

  public static final OnePerson ONE_PERSON =
      new OnePerson(LIMIT.toPlainString(), TOTAL_OVER.toHours());

  ApprovalRules() {}

  /** The one sentence about the limit, for example "This rider would get more than ...". */
  public static String tooMuch(String receiver) {
    return receiver
        + " would get more than "
        + rupees(LIMIT).replaceFirst("\\.00$", "")
        + " within "
        + TOTAL_OVER.toHours()
        + " hours, so a second person must approve it.";
  }

  /**
   * An amount of 0 moves no money, for example after everything came back, so one person closes it.
   *
   * @param committed what this receiver was paid within 24 hours, and what waits or is approved
   */
  public static boolean alone(BigDecimal committed, BigDecimal amount) {
    return amount.signum() <= 0 || committed.add(amount).compareTo(LIMIT) <= 0;
  }

  /**
   * Why a second person must agree that a transfer failed. The money can be sent again after that,
   * so one person alone would undo what two people decided.
   *
   * @return {@code paid} when it was marked as paid, {@code approved} when a second person agreed
   *     to it, {@code amount} when it is above the limit, null when one person can do it
   */
  public static String failing(boolean paid, boolean approved, BigDecimal amount) {
    if (paid) {
      return "paid";
    }
    if (approved) {
      return "approved";
    }
    return alone(BigDecimal.ZERO, amount) ? null : "amount";
  }

  /** What one person can still pay to this receiver now. */
  public static BigDecimal room(BigDecimal committed) {
    return LIMIT.subtract(committed).max(BigDecimal.ZERO).setScale(2, RoundingMode.DOWN);
  }

  /** More than twice the largest payment so far. The approver then reads what that one was. */
  public static boolean unusual(BigDecimal amount, BigDecimal largest) {
    return amount.compareTo(largest.multiply(BigDecimal.TWO)) > 0;
  }

  /** An amount in a sentence, such as "₹1,05,000.00". */
  public static String rupees(BigDecimal amount) {
    return "₹" + amount.setScale(2).toPlainString().replaceAll("\\B(?=(\\d\\d)*\\d{3}\\.)", ",");
  }

  /**
   * The shared rule for corrections (03, rule 6). An entry can be corrected in parts, but never by
   * more than its amount. Lock the first entry before you add up its earlier corrections.
   */
  public static boolean correctable(BigDecimal entry, BigDecimal corrected, BigDecimal wanted) {
    return wanted.signum() > 0 && corrected.add(wanted).compareTo(entry.abs()) <= 0;
  }
}
