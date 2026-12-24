package in.medmate.pharmacy.domain.identity;

import in.medmate.pharmacy.domain.orders.OrderRules;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The filters of the pharmacy owner list. An empty string means no filter. */
public final class OwnerRules {

  private static final Pattern PHONE_TEXT = Pattern.compile("[+0-9 ()-]+");

  private OwnerRules() {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Query(String text, String phone, String status, String block, String sort) {}

  public static Query query(String q, String status, String block, String sort) {
    String typed = q == null ? "" : q.trim();
    String text = typed.isEmpty() ? "" : OrderRules.like(typed);
    String order = token(sort, List.of("name", "newest"), "Sort is not recognised");
    return new Query(
        text,
        phone(typed, text),
        token(
            status,
            List.of("incomplete", "pending_compliance", "pending_admin", "approved", "rejected"),
            "Status filter is not recognised"),
        token(block, List.of("clear", "requested", "blocked"), "Block filter is not recognised"),
        order.isEmpty() ? "name" : order);
  }

  /** Stored phones are +91 and ten digits, so spaces and the prefix are taken out of the search. */
  private static String phone(String typed, String text) {
    if (!PHONE_TEXT.matcher(typed).matches()) {
      return text;
    }
    String digits = typed.replaceFirst("^\\+91", "").replaceAll("\\D", "");
    if (digits.length() == 12 && digits.startsWith("91")) {
      digits = digits.substring(2);
    }
    return digits.isEmpty() ? text : OrderRules.like(digits);
  }

  private static String token(String raw, List<String> allowed, String message) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if (!allowed.contains(value)) {
      throw new Invalid(message);
    }
    return value;
  }
}
