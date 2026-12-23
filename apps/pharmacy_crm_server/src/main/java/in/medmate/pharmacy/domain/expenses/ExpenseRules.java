package in.medmate.pharmacy.domain.expenses;

import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ExpenseRules {

  public static final String READ = "expenses:read";
  public static final String CREATE = "expenses:create";

  public static final String REASON = "Say why this is wrong, in 200 characters or less";
  public static final String MISSING = "Expense was not found";
  public static final String VOIDED = "This expense is already voided";
  public static final String CANNOT_READ = "Expenses cannot be read";
  public static final String CANNOT_CREATE = "Expenses cannot be created";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String NOT_OBJECT = "Expense must be a JSON object";
  public static final String SPENT_ON = "Spent on date is not valid";
  public static final String SPENT_ON_FUTURE = "Spent on date cannot be after today";
  public static final String PARTY = "Party is not valid";
  public static final String CATEGORY = "Category is not valid";
  public static final String MODE = "Payment mode is not valid";
  public static final String AMOUNT_REQUIRED = "Amount is required";
  public static final String AMOUNT = "Amount is not valid";
  public static final String GST = "GST slab is not valid";
  public static final String NOTE = "Note is not valid";
  public static final String PAGE = "Page is not valid";
  public static final String RANGE = "Date range is not valid";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";

  // 28 is allowed on expenses and is not a sale or purchase slab.
  private static final List<Integer> GST_SLABS = List.of(0, 5, 12, 18, 28);
  private static final List<String> MODES = List.of("cash", "upi", "card", "cod");
  private static final List<String> CATEGORIES =
      List.of(
          "Employee Salaries & Advances",
          "Rent Expense",
          "Electricity Bill",
          "Telephone & Internet Expense",
          "Printing and Stationery",
          "Repair & Maintenance",
          "Transportation & Travel",
          // Raw Material is a label, not an inventory receipt.
          "Raw Material",
          "Marketing & Promotion",
          "Bank Charges",
          "Miscellaneous");
  private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");
  private static final int KEY_MAX = 64;
  private static final int PAGE_SIZE = 25;
  private static final int PAGE_SIZE_MAX = 100;
  private static final int REASON_MAX = 200;
  private static final int PARTY_MAX = 120;
  private static final int CATEGORY_MAX = 80;
  private static final int NOTE_MAX = 500;

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(
      LocalDate spentOn,
      String party,
      String category,
      String paymentMode,
      BigDecimal amount,
      int gst,
      String note) {}

  public record Stored(
      int seq,
      LocalDate spentOn,
      String number,
      String party,
      String category,
      String paymentMode,
      BigDecimal amount,
      int gst,
      String note,
      String voidReason) {}

  public record Window(LocalDate from, LocalDate to) {}

  public record PageQuery(int page, int size) {}

  public record Totals(int count, BigDecimal total, BigDecimal gst) {}

  ExpenseRules() {}

  public static Draft create(Map<String, Object> fields, LocalDate today) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Draft(
        spentOn(body.get("spentOn"), today),
        text(body.get("party"), PARTY_MAX, PARTY),
        text(body.get("category"), CATEGORY_MAX, CATEGORY),
        mode(body.get("paymentMode")),
        amount(body.get("amount")),
        gst(body.get("gst")),
        note(body));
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

  public static String number(int seq) {
    return "EXP-" + (1000 + seq);
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static BigDecimal tax(BigDecimal amount, int gst) {
    if (gst == 0) {
      return new BigDecimal("0.00");
    }
    BigDecimal divisor = BigDecimal.ONE.add(BigDecimal.valueOf(gst).movePointLeft(2));
    BigDecimal taxable = amount.divide(divisor, 2, RoundingMode.HALF_UP);
    return amount.subtract(taxable);
  }

  public static Window window(String from, String to, LocalDate today) {
    if (from == null && to == null) {
      return new Window(today.minusDays(364), today);
    }
    if (from == null || to == null) {
      throw new Invalid(RANGE);
    }
    LocalDate start = day(from);
    LocalDate end = day(to);
    if (start.isAfter(end)) {
      throw new Invalid(RANGE);
    }
    return new Window(start, end);
  }

  public static PageQuery page(String page, String size) {
    int number = page == null ? 1 : pageNumber(page);
    int limit = size == null ? PAGE_SIZE : pageSize(size);
    return new PageQuery(number, limit);
  }

  public static List<Stored> select(List<Stored> rows, Window window, String category, String q) {
    String heading = categoryFilter(category);
    List<Stored> matched = new ArrayList<>();
    for (Stored row : rows) {
      if (row.spentOn().isBefore(window.from()) || row.spentOn().isAfter(window.to())) {
        continue;
      }
      if (heading != null && !heading.equals(row.category())) {
        continue;
      }
      if (!matches(row, q)) {
        continue;
      }
      matched.add(row);
    }
    return List.copyOf(matched);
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

  public static Totals summarize(List<Stored> rows) {
    BigDecimal total = BigDecimal.ZERO;
    BigDecimal gst = BigDecimal.ZERO;
    int count = 0;
    for (Stored row : rows) {
      if (row.voidReason() != null) {
        continue;
      }
      count++;
      total = total.add(row.amount());
      gst = gst.add(tax(row.amount(), row.gst()));
    }
    return new Totals(count, total, gst);
  }

  public static List<String> categories(List<Stored> rows) {
    List<Stored> ordered = new ArrayList<>(rows);
    ordered.sort(Comparator.comparingInt(Stored::seq));
    LinkedHashSet<String> extras = new LinkedHashSet<>();
    for (Stored row : ordered) {
      if (!CATEGORIES.contains(row.category())) {
        extras.add(row.category());
      }
    }
    List<String> names = new ArrayList<>(CATEGORIES);
    names.addAll(extras);
    return List.copyOf(names);
  }

  public static String voidReason(Object raw) {
    return text(raw, REASON_MAX, REASON);
  }

  public static String csv(List<Stored> rows) {
    StringBuilder out =
        new StringBuilder(
            "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note,voidReason\n");
    for (Stored row : rows) {
      out.append(Csv.cell(row.number()))
          .append(',')
          .append(row.spentOn())
          .append(',')
          .append(Csv.cell(row.party()))
          .append(',')
          .append(Csv.cell(row.category()))
          .append(',')
          .append(Csv.cell(row.paymentMode()))
          .append(',')
          .append(money(row.amount()))
          .append(',')
          .append(row.gst())
          .append(',')
          .append(money(tax(row.amount(), row.gst())))
          .append(',')
          .append(Csv.cell(row.note() == null ? "" : row.note()))
          .append(',')
          .append(Csv.cell(row.voidReason()))
          .append('\n');
    }
    return out.toString();
  }

  private static LocalDate spentOn(Object value, LocalDate today) {
    if (!(value instanceof String raw)) {
      throw new Invalid(SPENT_ON);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(SPENT_ON);
    }
    LocalDate date;
    try {
      date = LocalDate.parse(trimmed);
    } catch (DateTimeParseException exception) {
      throw new Invalid(SPENT_ON);
    }
    if (date.isAfter(today)) {
      throw new Invalid(SPENT_ON_FUTURE);
    }
    return date;
  }

  private static String text(Object value, int max, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty() || trimmed.length() > max) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static String mode(Object value) {
    if (!(value instanceof String raw) || !MODES.contains(raw)) {
      throw new Invalid(MODE);
    }
    return raw;
  }

  private static BigDecimal amount(Object value) {
    if (value == null) {
      throw new Invalid(AMOUNT_REQUIRED);
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(AMOUNT);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(AMOUNT_REQUIRED);
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(AMOUNT);
    }
    if (parsed.signum() <= 0) {
      throw new Invalid(AMOUNT);
    }
    if (parsed.compareTo(MAX_AMOUNT) > 0) {
      throw new Invalid(AMOUNT);
    }
    try {
      return parsed.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException exception) {
      throw new Invalid(AMOUNT);
    }
  }

  private static int gst(Object value) {
    if (!(value instanceof Integer rate) || !GST_SLABS.contains(rate)) {
      throw new Invalid(GST);
    }
    return rate;
  }

  private static String note(Map<String, Object> fields) {
    if (!fields.containsKey("note") || fields.get("note") == null) {
      return null;
    }
    Object value = fields.get("note");
    if (!(value instanceof String raw)) {
      throw new Invalid(NOTE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > NOTE_MAX) {
      throw new Invalid(NOTE);
    }
    return trimmed;
  }

  private static String categoryFilter(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    if ("all".equals(raw.trim())) {
      return null;
    }
    return raw;
  }

  private static boolean matches(Stored row, String q) {
    if (q == null || q.isBlank()) {
      return true;
    }
    String needle = q.toLowerCase(Locale.ROOT);
    return contains(row.number(), needle)
        || contains(row.party(), needle)
        || contains(row.category(), needle)
        || contains(row.note(), needle);
  }

  private static boolean contains(String value, String needle) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
  }

  private static LocalDate day(String raw) {
    try {
      return LocalDate.parse(raw);
    } catch (DateTimeParseException exception) {
      throw new Invalid(RANGE);
    }
  }

  private static int pageNumber(String raw) {
    int value = integer(raw);
    if (value < 1) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int pageSize(String raw) {
    int value = integer(raw);
    if (value < 1 || value > PAGE_SIZE_MAX) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int integer(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(PAGE);
    }
  }
}
