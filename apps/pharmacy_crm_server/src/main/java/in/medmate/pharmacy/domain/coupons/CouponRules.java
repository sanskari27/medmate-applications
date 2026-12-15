package in.medmate.pharmacy.domain.coupons;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CouponRules {

  public static final String READ = "offers:read";
  public static final String CREATE = "offers:create";
  public static final String UPDATE = "offers:update";

  public static final String DENIED = "This action is not allowed.";
  public static final String CANNOT_READ = "Coupons cannot be read";
  public static final String CANNOT_CREATE = "Coupons cannot be created";
  public static final String CANNOT_UPDATE = "Coupons cannot be updated";
  public static final String TITLE = "Title is required";
  public static final String TITLE_LONG = "Title is too long";
  public static final String CODE_REQUIRED = "Coupon code is required";
  public static final String CODE_INVALID = "Coupon code is not valid";
  public static final String CODE_LOCKED = "Coupon code cannot be changed";
  public static final String CODE_TAKEN = "Coupon code is already in use";
  public static final String TYPE = "Discount type is not recognised";
  public static final String VALUE = "Discount is invalid";
  public static final String VALUE_LOW = "Discount must be greater than zero";
  public static final String PERCENT = "Percent discount cannot exceed 100";
  public static final String MAX_INVALID = "Maximum discount is invalid";
  public static final String MAX_LOW = "Maximum discount must be greater than zero";
  public static final String MAX_ONLY = "Maximum discount is only for a percent coupon";
  public static final String MIN_INVALID = "Minimum order is invalid";
  public static final String MIN_LOW = "Minimum order must be greater than zero";
  public static final String START = "Start is invalid";
  public static final String END = "End is invalid";
  public static final String END_AFTER = "End must be after the start";
  public static final String USES = "Use limit is invalid";
  public static final String EACH = "Per-customer limit is invalid";
  public static final String SCOPE = "Pharmacy scope is not recognised";
  public static final String PHARMACY_INVALID = "Pharmacy is not valid";
  public static final String CHOOSE = "Choose at least one pharmacy";
  public static final String ACTIVE = "Active is not valid";
  public static final String BANNER_REQUIRED = "Banner is required";
  public static final String BANNER_TYPE = "Banner must be an image";
  public static final String BANNER_LARGE = "Banner is too large";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String NOT_FOUND = "Coupon was not found";
  public static final String NOT_RECOGNISED = "Coupon is not recognised";
  public static final String NOT_ACTIVE = "Coupon is not active";
  public static final String NOT_STARTED = "Coupon has not started";
  public static final String EXPIRED = "Coupon has expired";
  public static final String CHOOSE_PHARMACY = "Choose a pharmacy";
  public static final String NOT_HERE = "Coupon does not apply at this pharmacy";
  public static final String USE_LIMIT = "Coupon has reached its use limit";
  public static final String ALREADY = "You have already used this coupon";
  public static final String BELOW_MIN = "Order total is below the minimum";
  public static final String TOTAL_INVALID = "Order total is invalid";
  public static final String TOTAL_LOW = "Order total must be greater than zero";
  public static final String PAGE = "Page is not valid";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";

  public static final int BANNER_MAX = 2_097_152;
  public static final int TITLE_MAX = 80;
  public static final int USE_MAX = 1_000_000;
  public static final int KEY_MAX = 64;

  // Platform coupons have no pharmacy. This id only namespaces their stored files.
  public static final UUID PLATFORM_FILES = UUID.fromString("00000000-0000-4000-8000-0000000000c0");

  private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{4,20}");
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int MONEY_DIGITS = 10;
  private static final Set<String> IMAGES = Set.of("image/jpeg", "image/png", "image/webp");

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(
      String code,
      String title,
      String discountType,
      BigDecimal discountValue,
      BigDecimal maxDiscount,
      BigDecimal minOrder,
      Instant startsAt,
      Instant endsAt,
      Integer maxRedemptions,
      Integer maxPerCustomer,
      String pharmacyScope,
      List<UUID> pharmacyIds,
      boolean active) {}

  public record Snapshot(
      String discountType,
      BigDecimal discountValue,
      BigDecimal maxDiscount,
      BigDecimal minOrder,
      Instant startsAt,
      Instant endsAt,
      Integer maxRedemptions,
      Integer maxPerCustomer,
      String pharmacyScope,
      boolean active,
      List<UUID> pharmacyIds) {}

  public record Quote(
      BigDecimal orderTotal, BigDecimal discount, BigDecimal payable, String problem) {}

  public record Page(int page, int size) {}

  public record PreviewRequest(String code, BigDecimal orderTotal, UUID pharmacyId) {}

  CouponRules() {}

  public static boolean manage(Principal principal) {
    if (principal == null || principal.disabled()) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF && principal.subtypes().contains("sales");
  }

  public static boolean customer(Principal principal) {
    return principal != null && !principal.disabled() && principal.kind() == AccountKind.CUSTOMER;
  }

  public static Draft create(Map<String, Object> fields) {
    return draft(fields, newCode(fields.get("code")));
  }

  public static Draft replace(Map<String, Object> fields, String storedCode) {
    return draft(fields, keptCode(fields, storedCode));
  }

  public static String banner(String contentType, byte[] body, boolean required) {
    if (body == null || body.length == 0) {
      if (required) {
        throw new Invalid(BANNER_REQUIRED);
      }
      return null;
    }
    if (body.length > BANNER_MAX) {
      throw new Invalid(BANNER_LARGE);
    }
    String type = media(contentType);
    if (!IMAGES.contains(type)) {
      throw new Invalid(BANNER_TYPE);
    }
    return type;
  }

  public static Page page(String page, String size) {
    int number = page == null ? 1 : integer(page);
    int limit = size == null ? 25 : integer(size);
    if (number < 1 || limit < 1 || limit > 100) {
      throw new Invalid(PAGE);
    }
    return new Page(number, limit);
  }

  public static PreviewRequest preview(Map<String, Object> fields) {
    return new PreviewRequest(
        newCode(fields.get("code")),
        money(fields.get("orderTotal"), true, TOTAL_INVALID, TOTAL_LOW),
        pharmacy(fields.get("pharmacyId")));
  }

  public static String lookupCode(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new Invalid(CODE_REQUIRED);
    }
    return raw.trim().toUpperCase(Locale.ROOT);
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

  public static String slot(UUID id) {
    return "coupon-" + id.toString().replace("-", "");
  }

  public static UUID bannerCoupon(String slot) {
    String prefix = "coupon-";
    if (slot == null || !slot.startsWith(prefix) || slot.length() != prefix.length() + 32) {
      return null;
    }
    String hex = slot.substring(prefix.length());
    for (int i = 0; i < hex.length(); i++) {
      char ch = hex.charAt(i);
      boolean digit = ch >= '0' && ch <= '9';
      boolean lower = ch >= 'a' && ch <= 'f';
      if (!digit && !lower) {
        return null;
      }
    }
    return UUID.fromString(
        hex.substring(0, 8)
            + "-"
            + hex.substring(8, 12)
            + "-"
            + hex.substring(12, 16)
            + "-"
            + hex.substring(16, 20)
            + "-"
            + hex.substring(20));
  }

  public static String blocked(
      Snapshot coupon, Instant now, UUID pharmacyId, long uses, long customerUses) {
    if (!coupon.active()) {
      return NOT_ACTIVE;
    }
    if (coupon.startsAt() != null && now.isBefore(coupon.startsAt())) {
      return NOT_STARTED;
    }
    if (coupon.endsAt() != null && !now.isBefore(coupon.endsAt())) {
      return EXPIRED;
    }
    if ("selected".equals(coupon.pharmacyScope())) {
      if (pharmacyId == null) {
        return CHOOSE_PHARMACY;
      }
      if (!coupon.pharmacyIds().contains(pharmacyId)) {
        return NOT_HERE;
      }
    }
    if (coupon.maxRedemptions() != null && uses >= coupon.maxRedemptions()) {
      return USE_LIMIT;
    }
    if (coupon.maxPerCustomer() != null && customerUses >= coupon.maxPerCustomer()) {
      return ALREADY;
    }
    return null;
  }

  public static Quote quote(
      Snapshot coupon,
      long uses,
      long customerUses,
      BigDecimal orderTotal,
      UUID pharmacyId,
      Instant now) {
    String problem = blocked(coupon, now, pharmacyId, uses, customerUses);
    BigDecimal total = orderTotal.setScale(2, RoundingMode.HALF_UP);
    if (problem == null && coupon.minOrder() != null && total.compareTo(coupon.minOrder()) < 0) {
      problem = BELOW_MIN;
    }
    if (problem != null) {
      return new Quote(null, null, null, problem);
    }
    BigDecimal discount = discount(coupon, total);
    return new Quote(
        total, discount, total.subtract(discount).setScale(2, RoundingMode.HALF_UP), null);
  }

  public static String money(BigDecimal amount) {
    if (amount == null) {
      return null;
    }
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private static Draft draft(Map<String, Object> fields, String code) {
    String title = title(fields.get("title"));
    String type = type(fields.get("discountType"));
    BigDecimal value = money(fields.get("discountValue"), true, VALUE, VALUE_LOW);
    if ("pct".equals(type) && value.compareTo(HUNDRED) > 0) {
      throw new Invalid(PERCENT);
    }
    Instant start = instant(fields.get("startsAt"), START);
    Instant end = instant(fields.get("endsAt"), END);
    if (start != null && end != null && !end.isAfter(start)) {
      throw new Invalid(END_AFTER);
    }
    String scope = scope(fields.get("pharmacyScope"));
    return new Draft(
        code,
        title,
        type,
        value,
        cap(fields.get("maxDiscount"), type),
        money(fields.get("minOrder"), false, MIN_INVALID, MIN_LOW),
        start,
        end,
        limit(fields.get("maxRedemptions"), USES),
        limit(fields.get("maxPerCustomer"), EACH),
        scope,
        pharmacies(fields.get("pharmacyIds"), scope),
        active(fields.get("active")));
  }

  private static BigDecimal discount(Snapshot coupon, BigDecimal orderTotal) {
    BigDecimal discount;
    if ("pct".equals(coupon.discountType())) {
      discount =
          orderTotal.multiply(coupon.discountValue()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
      if (coupon.maxDiscount() != null && discount.compareTo(coupon.maxDiscount()) > 0) {
        discount = coupon.maxDiscount().setScale(2, RoundingMode.HALF_UP);
      }
    } else {
      discount = coupon.discountValue().setScale(2, RoundingMode.HALF_UP);
    }
    if (discount.compareTo(orderTotal) > 0) {
      return orderTotal;
    }
    return discount;
  }

  private static String newCode(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(CODE_REQUIRED);
    }
    String code = raw.trim().toUpperCase(Locale.ROOT);
    if (code.isEmpty()) {
      throw new Invalid(CODE_REQUIRED);
    }
    if (!CODE.matcher(code).matches()) {
      throw new Invalid(CODE_INVALID);
    }
    return code;
  }

  private static String keptCode(Map<String, Object> fields, String stored) {
    if (!fields.containsKey("code") || fields.get("code") == null) {
      return stored;
    }
    if (!(fields.get("code") instanceof String raw)) {
      throw new Invalid(CODE_LOCKED);
    }
    String code = raw.trim().toUpperCase(Locale.ROOT);
    if (!CODE.matcher(code).matches() || !code.equals(stored)) {
      throw new Invalid(CODE_LOCKED);
    }
    return stored;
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

  private static String type(Object value) {
    if (value instanceof String raw && ("pct".equals(raw) || "flat".equals(raw))) {
      return raw;
    }
    throw new Invalid(TYPE);
  }

  private static BigDecimal cap(Object value, String type) {
    if (blank(value)) {
      return null;
    }
    if (!"pct".equals(type)) {
      throw new Invalid(MAX_ONLY);
    }
    return money(value, true, MAX_INVALID, MAX_LOW);
  }

  private static String scope(Object value) {
    if (value == null) {
      return "all";
    }
    if (value instanceof String raw && ("all".equals(raw) || "selected".equals(raw))) {
      return raw;
    }
    throw new Invalid(SCOPE);
  }

  private static List<UUID> pharmacies(Object value, String scope) {
    List<UUID> ids = parseIds(value);
    if ("all".equals(scope)) {
      return List.of();
    }
    if (ids.isEmpty()) {
      throw new Invalid(CHOOSE);
    }
    return ids;
  }

  private static List<UUID> parseIds(Object value) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> list)) {
      throw new Invalid(PHARMACY_INVALID);
    }
    LinkedHashSet<UUID> ids = new LinkedHashSet<>();
    for (Object item : list) {
      if (!(item instanceof String raw)) {
        throw new Invalid(PHARMACY_INVALID);
      }
      try {
        ids.add(UUID.fromString(raw.trim()));
      } catch (IllegalArgumentException exception) {
        throw new Invalid(PHARMACY_INVALID);
      }
    }
    return List.copyOf(ids);
  }

  private static boolean active(Object value) {
    if (value == null) {
      return true;
    }
    if (value instanceof Boolean flag) {
      return flag;
    }
    throw new Invalid(ACTIVE);
  }

  private static BigDecimal money(Object value, boolean required, String invalid, String low) {
    if (blank(value)) {
      if (required) {
        throw new Invalid(invalid);
      }
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    try {
      BigDecimal parsed = new BigDecimal(raw.trim());
      if (parsed.stripTrailingZeros().scale() > 2 || digits(parsed) > MONEY_DIGITS) {
        throw new Invalid(invalid);
      }
      if (parsed.signum() <= 0) {
        throw new Invalid(low);
      }
      return parsed.setScale(2, RoundingMode.UNNECESSARY);
    } catch (NumberFormatException exception) {
      throw new Invalid(invalid);
    }
  }

  private static int digits(BigDecimal number) {
    BigDecimal plain = number.stripTrailingZeros();
    return plain.precision() - plain.scale();
  }

  private static Instant instant(Object value, String invalid) {
    if (blank(value)) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    try {
      return Instant.parse(raw.trim());
    } catch (DateTimeParseException exception) {
      throw new Invalid(invalid);
    }
  }

  private static Integer limit(Object value, String invalid) {
    if (blank(value)) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    try {
      int parsed = Integer.parseInt(raw.trim());
      if (parsed < 1 || parsed > USE_MAX) {
        throw new Invalid(invalid);
      }
      return parsed;
    } catch (NumberFormatException exception) {
      throw new Invalid(invalid);
    }
  }

  private static UUID pharmacy(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw) || raw.isBlank()) {
      throw new Invalid(PHARMACY_INVALID);
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException exception) {
      throw new Invalid(PHARMACY_INVALID);
    }
  }

  private static boolean blank(Object value) {
    if (value == null) {
      return true;
    }
    return value instanceof String raw && raw.isBlank();
  }

  private static int integer(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(PAGE);
    }
  }

  private static String media(String contentType) {
    if (contentType == null) {
      return "";
    }
    String base = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
    if ("image/jpg".equals(base)) {
      return "image/jpeg";
    }
    return base;
  }
}
