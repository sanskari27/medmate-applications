package in.medmate.pharmacy.domain.distributors;

import in.medmate.pharmacy.shared.text.Csv;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class DistributorRules {

  public static final String READ = "distributors:read";
  public static final String CREATE = "distributors:create";
  public static final String UPDATE = "distributors:update";
  public static final String DELETE = "distributors:delete";
  public static final String PAY = "distributors:pay";

  public static final String CANNOT_READ = "Distributors cannot be read";
  public static final String CANNOT_CREATE = "Distributors cannot be created";
  public static final String CANNOT_UPDATE = "Distributors cannot be updated";
  public static final String CANNOT_PAY = "Distributors cannot be paid";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String MISSING = "Distributor was not found";
  public static final String NOT_OBJECT = "Distributor update must be a JSON object";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String PHONE_REQUIRED = "Phone is required";
  public static final String PHONE_INVALID = "Phone is invalid";
  public static final String TERMS = "Payment terms are not recognised";
  public static final String OPENING = "Opening balance must be zero or more";
  public static final String OPENING_LOCKED = "Opening balance is locked";
  public static final String ACTIVE = "Status is not recognised";
  public static final String SHOW = "Show in purchases is not recognised";
  public static final String GSTIN_INVALID = "GSTIN is invalid";
  public static final String CONTACT = "Contact person is not valid";
  public static final String EMAIL = "Email is not valid";
  public static final String ADDRESS = "Address is not valid";
  public static final String CITY = "City is not valid";
  public static final String STATE = "State is not valid";
  public static final String LICENCE = "Drug licence is not valid";
  public static final String PAYMENT_MIN = "Payment must be at least 1";
  public static final String PAYMENT_MISSING = "Payment was not found";
  public static final String REVERSED = "This payment is already reversed";
  public static final String REASON = "Say why this payment is wrong";
  public static final String PAYMENT_CAP = "Payment is more than the outstanding";
  public static final String MODE = "Payment mode is not recognised";
  public static final String NOTE = "Note is not valid";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";
  public static final String KEY_USED = "Idempotency key is already used";
  public static final String PAGE = "Page is not valid";
  public static final String RANGE = "The date range is not valid.";
  public static final String TYPE = "Ledger type is not recognised";
  public static final String AMOUNT = "Ledger amount must be at least 1";
  public static final String CODES = "Distributor codes are exhausted";
  public static final String INACTIVE = "Distributor cannot be used for purchases";

  public static final String DEFAULT_TERMS = "30 days credit";
  public static final String PURCHASE = "purchase";
  public static final String PAYMENT = "payment";
  public static final String RETURN = "return";
  public static final String REVERSAL = "reversal";

  private static final List<String> TERM_VALUES =
      List.of(
          "Advance",
          "On delivery",
          "7 days credit",
          "15 days credit",
          "30 days credit",
          "45 days credit");
  private static final List<String> MODES = List.of("cash", "upi", "card", "bank_transfer");
  private static final Pattern GSTIN =
      Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
  private static final Pattern MOBILE = Pattern.compile("^[6-9][0-9]{9}$");
  private static final int LICENCE_MIN = 5;
  private static final int LICENCE_MAX = 40;
  private static final int KEY_MAX = 64;
  private static final int PAGE_SIZE = 25;
  private static final int PAGE_SIZE_MAX = 100;

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(
      String name,
      String contactPerson,
      String phone,
      String email,
      String gstin,
      String drugLicenceNumber,
      String address,
      String city,
      String state,
      String paymentTerms,
      int openingBalanceRupees,
      boolean active,
      boolean showInPurchases) {}

  public record Payment(int amountRupees, String mode, String note, String idempotencyKey) {}

  public record PageQuery(int page, int size, LocalDate from, LocalDate to) {}

  public record Line(String type, int amountRupees) {}

  DistributorRules() {}

  public static Draft create(Map<String, Object> body) {
    Map<String, Object> fields = body == null ? Map.of() : body;
    return draft(fields, true, null);
  }

  public static Draft update(Map<String, Object> body, Draft current) {
    return draft(body, false, current);
  }

  public static Draft keepOpening(Draft next, int current, boolean hasLine) {
    if (next.openingBalanceRupees() != current && hasLine) {
      throw new Invalid(OPENING_LOCKED);
    }
    return next;
  }

  public static String idempotency(String key) {
    if (key == null) {
      throw new Invalid(KEY_REQUIRED);
    }
    String trimmed = key.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(KEY_REQUIRED);
    }
    if (trimmed.length() > KEY_MAX) {
      throw new Invalid(KEY_LONG);
    }
    return trimmed;
  }

  public static Payment payment(Map<String, Object> body, String key, int outstanding) {
    Map<String, Object> fields = body == null ? Map.of() : body;
    int amount = requiredRupees(fields, "amountRupees", PAYMENT_MIN);
    if (amount > outstanding && !Boolean.TRUE.equals(fields.get("advance"))) {
      throw new Invalid(PAYMENT_CAP);
    }
    return new Payment(
        amount, mode(fields), optional(fields, "note", null, true, false, NOTE), key);
  }

  public static String reason(Map<String, Object> body) {
    String reason = optional(body, "reason", null, true, false, NOTE);
    if (reason == null) {
      throw new Invalid(REASON);
    }
    return reason;
  }

  public static void movement(String type, int amountRupees) {
    if (!PURCHASE.equals(type) && !RETURN.equals(type)) {
      throw new Invalid(TYPE);
    }
    if (amountRupees < 1) {
      throw new Invalid(AMOUNT);
    }
  }

  public static PageQuery page(String page, String size, String from, String to) {
    int pageNumber = page == null ? 1 : pageNumber(page);
    int pageSize = size == null ? PAGE_SIZE : pageSize(size);
    LocalDate start = day(from);
    LocalDate end = day(to);
    if (start != null && end != null && start.isAfter(end)) {
      throw new Invalid(RANGE);
    }
    return new PageQuery(pageNumber, pageSize, start, end);
  }

  public static boolean inWindow(LocalDate day, LocalDate from, LocalDate to) {
    if (from != null && day.isBefore(from)) {
      return false;
    }
    if (to != null && day.isAfter(to)) {
      return false;
    }
    return true;
  }

  public static int nextNumber(List<Integer> numbers) {
    int max = 0;
    for (int number : numbers) {
      if (number > max) {
        max = number;
      }
    }
    if (max == Integer.MAX_VALUE) {
      throw new Invalid(CODES);
    }
    return max + 1;
  }

  public static String code(String prefix, int number) {
    if (number < 1000) {
      return prefix + "-" + "%03d".formatted(number);
    }
    return prefix + "-" + number;
  }

  public static int outstanding(int opening, List<Line> lines) {
    long total = opening;
    for (Line line : lines) {
      total += effect(line);
    }
    return clamp(total);
  }

  public static List<Integer> running(int opening, List<Line> lines) {
    List<Integer> balances = new ArrayList<>();
    long total = opening;
    for (Line line : lines) {
      total += effect(line);
      balances.add(clamp(total));
    }
    return balances;
  }

  public static int total(List<Line> lines, String type) {
    long sum = 0;
    for (Line line : lines) {
      if (type.equals(line.type())) {
        sum += line.amountRupees();
      }
    }
    return clamp(sum);
  }

  public static <T> List<T> slice(List<T> rows, int page, int size) {
    long start = (long) (page - 1) * size;
    if (start >= rows.size()) {
      return List.of();
    }
    int from = (int) start;
    int to = (int) Math.min(start + size, rows.size());
    return List.copyOf(rows.subList(from, to));
  }

  private static Draft draft(Map<String, Object> fields, boolean creating, Draft current) {
    String name =
        required(fields, "name", creating, current == null ? null : current.name(), NAME_REQUIRED);
    String phone = phone(fields, creating, current == null ? null : current.phone());
    String gstin =
        optional(
            fields,
            "gstin",
            current == null ? null : current.gstin(),
            creating,
            true,
            GSTIN_INVALID);
    if (gstin != null && !validGstin(gstin)) {
      throw new Invalid(GSTIN_INVALID);
    }
    String licence =
        optional(
            fields,
            "drugLicenceNumber",
            current == null ? null : current.drugLicenceNumber(),
            creating,
            true,
            LICENCE);
    if (licence != null && (licence.length() < LICENCE_MIN || licence.length() > LICENCE_MAX)) {
      throw new Invalid(LICENCE);
    }
    return new Draft(
        name,
        optional(
            fields,
            "contactPerson",
            current == null ? null : current.contactPerson(),
            creating,
            false,
            CONTACT),
        phone,
        optional(fields, "email", current == null ? null : current.email(), creating, false, EMAIL),
        gstin,
        licence,
        optional(
            fields,
            "address",
            current == null ? null : current.address(),
            creating,
            false,
            ADDRESS),
        optional(fields, "city", current == null ? null : current.city(), creating, false, CITY),
        optional(fields, "state", current == null ? null : current.state(), creating, false, STATE),
        terms(fields, creating, current == null ? null : current.paymentTerms()),
        rupees(
            fields,
            "openingBalanceRupees",
            creating,
            current == null ? 0 : current.openingBalanceRupees(),
            OPENING),
        flag(fields, "active", creating, current != null && current.active(), ACTIVE),
        flag(
            fields,
            "showInPurchases",
            creating,
            current == null || current.showInPurchases(),
            SHOW));
  }

  private static String phone(Map<String, Object> body, boolean creating, String kept) {
    if (!body.containsKey("phone") || body.get("phone") == null) {
      if (creating) {
        throw new Invalid(PHONE_REQUIRED);
      }
      return kept;
    }
    return national(required(body, "phone", true, kept, PHONE_REQUIRED));
  }

  private static String national(String raw) {
    String compact = raw.replaceAll("[\\s()-]", "");
    if (compact.startsWith("+91")) {
      compact = compact.substring(3);
    } else if (compact.startsWith("91") && compact.length() == 12) {
      compact = compact.substring(2);
    } else if (compact.startsWith("0") && compact.length() == 11) {
      compact = compact.substring(1);
    }
    if (!MOBILE.matcher(compact).matches()) {
      throw new Invalid(PHONE_INVALID);
    }
    return compact;
  }

  private static boolean validGstin(String gstin) {
    if (!GSTIN.matcher(gstin).matches()) {
      return false;
    }
    int state = Integer.parseInt(gstin.substring(0, 2));
    return (state >= 1 && state <= 38) || state == 97;
  }

  private static String required(
      Map<String, Object> body, String key, boolean creating, String kept, String message) {
    if (!body.containsKey(key) || body.get(key) == null) {
      if (creating) {
        throw new Invalid(message);
      }
      return kept;
    }
    if (!(body.get(key) instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static String optional(
      Map<String, Object> body,
      String key,
      String kept,
      boolean creating,
      boolean upper,
      String invalid) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return creating ? null : kept;
    }
    if (!(body.get(key) instanceof String raw)) {
      throw new Invalid(invalid);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    return upper ? trimmed.toUpperCase(Locale.ROOT) : trimmed;
  }

  private static String terms(Map<String, Object> body, boolean creating, String kept) {
    if (!body.containsKey("paymentTerms") || body.get("paymentTerms") == null) {
      return creating ? DEFAULT_TERMS : kept;
    }
    if (!(body.get("paymentTerms") instanceof String raw)) {
      throw new Invalid(TERMS);
    }
    String trimmed = raw.trim();
    if (!TERM_VALUES.contains(trimmed)) {
      throw new Invalid(TERMS);
    }
    return trimmed;
  }

  private static int rupees(
      Map<String, Object> body, String key, boolean creating, int kept, String message) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return creating ? 0 : kept;
    }
    return ranged(body.get(key), 0, message);
  }

  private static int requiredRupees(Map<String, Object> body, String key, String message) {
    if (!body.containsKey(key) || body.get(key) == null) {
      throw new Invalid(message);
    }
    return ranged(body.get(key), 1, message);
  }

  private static int ranged(Object value, int min, String message) {
    long wide = integral(value, message);
    if (wide < min || wide > Integer.MAX_VALUE) {
      throw new Invalid(message);
    }
    return (int) wide;
  }

  private static long integral(Object value, String message) {
    if (value instanceof Integer number) {
      return number;
    }
    if (value instanceof Long number) {
      return number;
    }
    throw new Invalid(message);
  }

  private static boolean flag(
      Map<String, Object> body, String key, boolean creating, boolean kept, String message) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return creating || kept;
    }
    if (!(body.get(key) instanceof Boolean value)) {
      throw new Invalid(message);
    }
    return value;
  }

  private static String mode(Map<String, Object> body) {
    if (!body.containsKey("mode") || body.get("mode") == null) {
      throw new Invalid(MODE);
    }
    if (!(body.get("mode") instanceof String raw)) {
      throw new Invalid(MODE);
    }
    String trimmed = raw.trim();
    if (!MODES.contains(trimmed)) {
      throw new Invalid(MODE);
    }
    return trimmed;
  }

  private static int pageNumber(String raw) {
    int value = integer(raw, PAGE);
    if (value < 1) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int pageSize(String raw) {
    int value = integer(raw, PAGE);
    if (value < 1 || value > PAGE_SIZE_MAX) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int integer(String raw, String message) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(message);
    }
  }

  private static LocalDate day(String raw) {
    if (raw == null) {
      return null;
    }
    try {
      return LocalDate.parse(raw);
    } catch (DateTimeParseException exception) {
      throw new Invalid(RANGE);
    }
  }

  private static long effect(Line line) {
    if (PURCHASE.equals(line.type()) || REVERSAL.equals(line.type())) {
      return line.amountRupees();
    }
    if (PAYMENT.equals(line.type()) || RETURN.equals(line.type())) {
      return -line.amountRupees();
    }
    return 0;
  }

  private static int clamp(long total) {
    if (total > Integer.MAX_VALUE) {
      return Integer.MAX_VALUE;
    }
    if (total < Integer.MIN_VALUE) {
      return Integer.MIN_VALUE;
    }
    return (int) total;
  }

  public record DistributorCsvRow(
      String name,
      String contactPerson,
      String phone,
      String gstin,
      String drugLicenceNumber,
      String paymentTerms,
      int outstandingRupees,
      boolean active) {}

  public static String csv(List<DistributorCsvRow> rows) {
    StringBuilder out =
        new StringBuilder(
            "name,contactPerson,phone,gstin,drugLicenceNumber,paymentTerms,outstanding,status\n");
    for (DistributorCsvRow row : rows) {
      out.append(cell(row.name()))
          .append(',')
          .append(cell(row.contactPerson()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.gstin()))
          .append(',')
          .append(cell(row.drugLicenceNumber()))
          .append(',')
          .append(cell(row.paymentTerms()))
          .append(',')
          .append(row.outstandingRupees())
          .append(',')
          .append(cell(row.active() ? "active" : "inactive"))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
