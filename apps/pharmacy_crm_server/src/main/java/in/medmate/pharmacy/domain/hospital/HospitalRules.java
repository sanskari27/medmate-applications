package in.medmate.pharmacy.domain.hospital;

import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class HospitalRules {

  public static final String READ = "hospitals:read";
  public static final String CREATE = "hospitals:create";
  public static final String UPDATE = "hospitals:update";

  public static final String CANNOT_READ = "Hospitals cannot be read";
  public static final String CANNOT_CREATE = "Hospitals cannot be created";
  public static final String CANNOT_UPDATE = "Hospitals cannot be updated";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String NOT_FOUND = "Hospital was not found";
  public static final String PROFILE = "Hospital must be a JSON object";
  public static final String NAME = "Hospital name is required";
  public static final String PHONE = "Phone is not valid";
  public static final String CONTACT = "Person of contact is required";
  public static final String PHONE_USED = "Phone is already used";
  public static final String REPAYMENT = "Repayment is not valid";
  public static final String GSTIN_WRONG = "GSTIN is not valid";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";

  private static final List<String> MODES = List.of("cash", "upi", "card");
  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final int KEY_MAX = 64;
  private static final Pattern GSTIN =
      Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(String name, String phone, String contactName, String gstin) {}

  public record Repayment(BigDecimal amount, String mode, String note) {}

  HospitalRules() {}

  public static BigDecimal outstanding(BigDecimal given, BigDecimal returned, BigDecimal repaid) {
    BigDecimal value = given.subtract(returned).subtract(repaid);
    if (value.signum() < 0) {
      value = ZERO;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  public static BigDecimal advance(BigDecimal given, BigDecimal returned, BigDecimal repaid) {
    BigDecimal value = repaid.add(returned).subtract(given);
    if (value.signum() < 0) {
      value = ZERO;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static Draft draft(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Draft(
        required(body.get("name"), NAME),
        phone(body.get("phone")),
        required(body.get("contactName"), CONTACT),
        gstin(body.get("gstin")));
  }

  public static Repayment repayment(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Repayment(
        moneyValue(body.get("amount")), oneOf(body.get("mode")), optional(body.get("note")));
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

  public static String repaymentCode(int seq) {
    if (seq < 1000) {
      return "HR-%03d".formatted(seq);
    }
    return "HR-" + seq;
  }

  private static String required(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static String phone(Object value) {
    if (!(value instanceof String raw) || !raw.trim().matches("[0-9]{10}")) {
      throw new Invalid(PHONE);
    }
    return raw.trim();
  }

  private static String optional(Object value) {
    if (!(value instanceof String raw)) {
      return null;
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String gstin(Object value) {
    String raw = optional(value);
    if (raw == null) {
      return null;
    }
    String gstin = raw.toUpperCase(Locale.ROOT);
    if (!GSTIN.matcher(gstin).matches()) {
      throw new Invalid(GSTIN_WRONG);
    }
    return gstin;
  }

  private static String oneOf(Object value) {
    if (!(value instanceof String raw) || !MODES.contains(raw)) {
      throw new Invalid(REPAYMENT);
    }
    return raw;
  }

  private static BigDecimal moneyValue(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(REPAYMENT);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(REPAYMENT);
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(REPAYMENT);
    }
    if (parsed.signum() <= 0 || parsed.stripTrailingZeros().scale() > 2) {
      throw new Invalid(REPAYMENT);
    }
    return parsed.setScale(2, RoundingMode.UNNECESSARY);
  }

  public record HospitalCsvRow(
      String name, String phone, String contactName, String outstanding, String advance) {}

  public static String csv(List<HospitalCsvRow> rows) {
    StringBuilder out = new StringBuilder("name,phone,contactName,outstanding,advance\n");
    for (HospitalCsvRow row : rows) {
      out.append(cell(row.name()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.contactName()))
          .append(',')
          .append(cell(row.outstanding()))
          .append(',')
          .append(cell(row.advance()))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
