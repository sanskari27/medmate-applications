package in.medmate.pharmacy.domain.orders;

import in.medmate.pharmacy.domain.orders.OrderRules.Invalid;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public final class PayoutRules {

  /**
   * An order can be paid this long after its delivery. A customer can open a dispute until then.
   */
  // shortcut: the same for every shop and fixed here, the settings (doc 21) make it editable
  public static final Duration WAITS = Duration.ofDays(7);

  /** One press prepares at most this many shops. Each of them is a transaction of its own. */
  public static final int MAX_SHOPS = 200;

  public static final String STATUS = "Status is not valid";
  public static final String DATE = "Enter a date from 2000 to 2099, such as 2026-12-31.";
  public static final String PAGE = "Page is not valid";
  public static final String SHOPS = "Choose 1 to 200 pharmacies.";
  public static final String AMOUNT = "Enter the amount in rupees, such as 1000 or 1000.50.";
  public static final String REFERENCE =
      "Enter the reference of the bank, at most 100 letters, digits and signs.";
  public static final String REASON = "Enter a reason of at most 500 characters.";
  public static final String NOT_DELIVERED =
      "This order is not delivered yet. Contact support to cancel it.";

  private static final Set<String> PAYMENTS =
      Set.of(
          "",
          PharmacyPayment.PREPARED,
          PharmacyPayment.APPROVED,
          PharmacyPayment.SENT,
          PharmacyPayment.PAID,
          PharmacyPayment.WITHDRAWN,
          PharmacyPayment.FAILED);
  private static final Set<String> ORDERS = Set.of("", "due", "unpaid", "paid");

  PayoutRules() {}

  public static String status(String raw) {
    return one(raw, ORDERS);
  }

  public static String paymentStatus(String raw) {
    return one(raw, PAYMENTS);
  }

  private static String one(String raw, Set<String> allowed) {
    String value = raw == null ? "" : raw.trim();
    if (allowed.contains(value)) {
      return value;
    }
    throw new Invalid(STATUS);
  }

  public static LocalDate day(String raw, LocalDate fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      // The database cannot store the largest dates that Java can read.
      if (!raw.trim().startsWith("20")) {
        throw new Invalid(DATE);
      }
      return LocalDate.parse(raw.trim());
    } catch (DateTimeParseException exception) {
      throw new Invalid(DATE);
    }
  }

  public static int number(String raw, int fallback, int max) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    if (!raw.trim().matches("[1-9][0-9]{0,5}") || Integer.parseInt(raw.trim()) > max) {
      throw new Invalid(PAGE);
    }
    return Integer.parseInt(raw.trim());
  }

  /** Each shop once, always in the same order. */
  public static Set<UUID> shops(Collection<UUID> raw) {
    if (raw == null
        || raw.isEmpty()
        || raw.stream().anyMatch(Objects::isNull)
        || raw.size() > MAX_SHOPS) {
      throw new Invalid(SHOPS);
    }
    return new TreeSet<>(raw);
  }

  /** Text, so that no program on the way rounds it. */
  public static BigDecimal amount(String raw) {
    String text = raw == null ? "" : raw.trim();
    if (!text.matches("-?[0-9]{1,9}(\\.[0-9]{1,2})?")) {
      throw new Invalid(AMOUNT);
    }
    return new BigDecimal(text).setScale(2);
  }

  /** Only plain signs, so that two references that look the same are the same. */
  public static String reference(String raw) {
    String text = raw == null ? "" : raw.trim();
    if (text.length() > 100 || !text.matches("[ -~]*[A-Za-z0-9][ -~]*")) {
      throw new Invalid(REFERENCE);
    }
    return text;
  }

  /** How references are compared. V58 made the keys of the old ones in the same way. */
  public static String key(String reference) {
    return reference.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
  }

  public static String reason(String raw) {
    String text = raw == null ? "" : raw.trim();
    if (text.isEmpty() || text.length() > 500) {
      throw new Invalid(REASON);
    }
    return text;
  }

  /** The lines that MedMate may have to fill later. No amount is calculated today (rule 9). */
  public static final List<String> TAXES =
      List.of("GST on the commission", "GST TCS", "Income tax TDS");
}
