package in.medmate.pharmacy.domain.offers;

import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class OfferRules {

  public static final String READ = "offers:read";
  public static final String CREATE = "offers:create";
  public static final String UPDATE = "offers:update";
  public static final String DELETE = "offers:delete";

  public static final String CANNOT_READ = "Offers cannot be read";
  public static final String CANNOT_CREATE = "Offers cannot be created";
  public static final String CANNOT_UPDATE = "Offers cannot be updated";
  public static final String CANNOT_DELETE = "Offers cannot be deleted";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String MISSING = "Offer was not found";
  public static final String NOT_OBJECT = "Offer must be a JSON object";
  public static final String TITLE = "Title is required";
  public static final String TITLE_LONG = "Title is too long";
  public static final String COUPON = "Coupon code is required";
  public static final String TYPE = "Discount type is not recognised";
  public static final String VALUE = "Discount is invalid";
  public static final String VALUE_LOW = "Discount must be greater than zero";
  public static final String PERCENT = "Discount percent cannot exceed 100";
  public static final String SCOPE = "Scope is not recognised";
  public static final String PRODUCT = "Product is required";
  public static final String PRODUCT_MISSING = "Product was not found";
  public static final String STATUS = "Status is not recognised";
  public static final String NOT_SAVED = "Offer was not saved";

  public static final int TITLE_MAX = 160;

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int MONEY_DIGITS = 10;

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(
      String title,
      String coupon,
      String type,
      BigDecimal value,
      String scope,
      String productId,
      boolean active) {}

  OfferRules() {}

  public static Draft create(Map<String, Object> fields) {
    String title = title(fields.get("title"));
    String coupon = coupon(fields.get("code"));
    String kind = type(fields.get("type"));
    BigDecimal value = priced(kind, amount(fields.get("value")));
    String scope = scopeOrAll(fields);
    return new Draft(
        title, coupon, kind, value, scope, target(scope, false, fields.get("target"), null), true);
  }

  public static Draft update(Map<String, Object> fields, Draft current) {
    String title = kept(fields, "title") ? current.title() : title(fields.get("title"));
    String coupon = kept(fields, "code") ? current.coupon() : coupon(fields.get("code"));
    String kind = kept(fields, "type") ? current.type() : type(fields.get("type"));
    BigDecimal value =
        priced(kind, kept(fields, "value") ? current.value() : amount(fields.get("value")));
    String scope = kept(fields, "scope") ? current.scope() : scope(fields.get("scope"));
    String productId =
        target(scope, kept(fields, "target"), fields.get("target"), current.productId());
    return new Draft(title, coupon, kind, value, scope, productId, flag(fields, current.active()));
  }

  public static String formatCode(int number) {
    if (number < 1000) {
      return "OFR-%03d".formatted(number);
    }
    return "OFR-" + number;
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
  }

  public static int itemCount(String scope, String productId, Set<String> present) {
    if ("all".equals(scope)) {
      return present.size();
    }
    if (productId != null && present.contains(productId)) {
      return 1;
    }
    return 0;
  }

  private static String scopeOrAll(Map<String, Object> fields) {
    if (kept(fields, "scope")) {
      return "all";
    }
    return scope(fields.get("scope"));
  }

  private static boolean kept(Map<String, Object> fields, String key) {
    return !fields.containsKey(key) || fields.get(key) == null;
  }

  private static String title(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(TITLE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(TITLE);
    }
    if (trimmed.length() > TITLE_MAX) {
      throw new Invalid(TITLE_LONG);
    }
    return trimmed;
  }

  private static String coupon(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(COUPON);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(COUPON);
    }
    return trimmed.toUpperCase(Locale.ROOT);
  }

  private static String type(Object value) {
    if (value instanceof String raw && ("pct".equals(raw) || "flat".equals(raw))) {
      return raw;
    }
    throw new Invalid(TYPE);
  }

  private static String scope(Object value) {
    if (value instanceof String raw && ("all".equals(raw) || "product".equals(raw))) {
      return raw;
    }
    throw new Invalid(SCOPE);
  }

  private static BigDecimal priced(String kind, BigDecimal amount) {
    if ("pct".equals(kind) && amount.compareTo(HUNDRED) > 0) {
      throw new Invalid(PERCENT);
    }
    return amount;
  }

  private static BigDecimal amount(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(VALUE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(VALUE);
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(VALUE);
    }
    if (parsed.stripTrailingZeros().scale() > 2) {
      throw new Invalid(VALUE);
    }
    if (digits(parsed) > MONEY_DIGITS) {
      throw new Invalid(VALUE);
    }
    if (parsed.signum() <= 0) {
      throw new Invalid(VALUE_LOW);
    }
    return parsed.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static int digits(BigDecimal number) {
    BigDecimal plain = number.stripTrailingZeros();
    return plain.precision() - plain.scale();
  }

  private static String target(String scope, boolean keep, Object raw, String currentProduct) {
    if ("all".equals(scope)) {
      return null;
    }
    String productId = keep ? currentProduct : written(raw);
    if (productId == null) {
      throw new Invalid(PRODUCT);
    }
    return productId;
  }

  private static String written(Object value) {
    if (!(value instanceof String raw)) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    return trimmed;
  }

  private static boolean flag(Map<String, Object> fields, boolean current) {
    if (kept(fields, "active")) {
      return current;
    }
    if (fields.get("active") instanceof Boolean active) {
      return active;
    }
    throw new Invalid(STATUS);
  }

  public record OfferCsvRow(
      String title,
      String code,
      String type,
      String value,
      String scope,
      String target,
      boolean active) {}

  public static String csv(List<OfferCsvRow> rows) {
    StringBuilder out = new StringBuilder("title,code,type,value,scope,target,status\n");
    for (OfferCsvRow row : rows) {
      out.append(cell(row.title()))
          .append(',')
          .append(cell(row.code()))
          .append(',')
          .append(cell(row.type()))
          .append(',')
          .append(cell(row.value()))
          .append(',')
          .append(cell(row.scope()))
          .append(',')
          .append(cell(row.target()))
          .append(',')
          .append(cell(row.active() ? "active" : "paused"))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
