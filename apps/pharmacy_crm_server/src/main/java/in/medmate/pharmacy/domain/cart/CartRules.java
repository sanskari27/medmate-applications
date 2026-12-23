package in.medmate.pharmacy.domain.cart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CartRules {

  public static final int MAX_QTY = 99;
  public static final int MAX_LINES = 50;
  public static final int MAX_PHARMACIES = 20;

  public static final String PRODUCT = "Product is required";
  public static final String QTY_WHOLE = "Quantity must be a whole number";
  public static final String QTY_RANGE = "Quantity must be from 1 to 99";
  public static final String NOT_FOUND = "Product was not found";
  public static final String FULL = "Cart is full";
  public static final String CHOOSE = "Choose pharmacies";
  public static final String PHARMACY_INVALID = "Pharmacy is not valid";
  public static final String TOO_MANY = "Choose fewer pharmacies";
  public static final String PHARMACY = "Pharmacy was not found";
  public static final String CODE_REQUIRED = "Coupon code is required";
  public static final String CODE_INVALID = "Coupon code is not valid";
  public static final String PAYMENT_REQUIRED = "Payment method is required";
  public static final String PAYMENT = "Payment method is not recognised";
  public static final String DELIVERY_REQUIRED = "Delivery type is required";
  public static final String DELIVERY = "Delivery type is not recognised";
  public static final String NOTICE = "Select a delivery address";
  public static final String MOVED =
      "Your chosen pharmacy can't take this order right now, so we picked another. Check the price before you order";
  public static final String NOT_SERVICEABLE = "NOT_SERVICEABLE";
  public static final String PHARMACIES_PAUSED = "PHARMACIES_PAUSED";
  public static final String PHARMACY_CLOSED = "PHARMACY_CLOSED";
  public static final String CURRENCY = "INR";
  public static final String UPLOAD = "Prescription is required";

  private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{4,20}");
  private static final BigDecimal ZERO = new BigDecimal("0.00");

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Item(String productId, int qty) {}

  public record Offer(UUID pharmacyId, String name, BigDecimal mrp, BigDecimal price) {}

  public record Group(UUID pharmacyId, BigDecimal merchandise, List<String> productIds) {}

  public record StackMoney(BigDecimal discount, BigDecimal estimated, List<BigDecimal> payables) {}

  CartRules() {}

  public static Item line(Map<String, Object> fields) {
    return new Item(productId(fields.get("productId")), qty(fields.get("qty")));
  }

  public static UUID upload(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(UPLOAD);
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException exception) {
      throw new Invalid(UPLOAD);
    }
  }

  public static String productKey(String raw) {
    if (raw == null) {
      return "";
    }
    return raw.trim();
  }

  public static List<UUID> pharmacies(Object value) {
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(CHOOSE);
    }
    LinkedHashSet<UUID> ids = new LinkedHashSet<>();
    for (Object item : raw) {
      if (!(item instanceof String text)) {
        throw new Invalid(PHARMACY_INVALID);
      }
      try {
        ids.add(UUID.fromString(text.trim()));
      } catch (IllegalArgumentException exception) {
        throw new Invalid(PHARMACY_INVALID);
      }
    }
    if (ids.size() > MAX_PHARMACIES) {
      throw new Invalid(TOO_MANY);
    }
    return List.copyOf(ids);
  }

  public static String coupon(Object value) {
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

  public static String payment(Object value) {
    return token(value, PAYMENT_REQUIRED, PAYMENT, "COD", "CARD", "UPI");
  }

  public static String delivery(Object value) {
    return token(value, DELIVERY_REQUIRED, DELIVERY, "STANDARD", "INSTANT");
  }

  public static int merged(int current, int added) {
    int sum = current + added;
    if (sum > MAX_QTY) {
      return MAX_QTY;
    }
    return sum;
  }

  public static void room(long lines, boolean replacing) {
    if (!replacing && lines >= MAX_LINES) {
      throw new Invalid(FULL);
    }
  }

  public static void known(int requested, long found) {
    if (requested != found) {
      throw new Invalid(PHARMACY);
    }
  }

  public static List<UUID> quotePharmacies(List<UUID> stored, List<UUID> assigned) {
    List<UUID> used = assigned == null ? List.of() : List.copyOf(assigned);
    // A coupon must not follow a chosen pharmacy that the cart had to leave.
    if (stored != null && !stored.isEmpty() && stored.containsAll(used)) {
      return List.copyOf(stored);
    }
    return used;
  }

  public static Offer pick(List<Offer> offers) {
    Offer best = null;
    for (Offer offer : offers) {
      if (best == null || cheaper(offer, best)) {
        best = offer;
      }
    }
    return best;
  }

  public static int compareOffers(Offer left, Offer right) {
    int price = left.price().compareTo(right.price());
    if (price != 0) {
      return price;
    }
    return left.pharmacyId().compareTo(right.pharmacyId());
  }

  public static BigDecimal lineTotal(BigDecimal price, int qty) {
    return price.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
  }

  public static BigDecimal once(BigDecimal discount, BigDecimal merchandise) {
    if (discount == null || merchandise.signum() <= 0) {
      return ZERO;
    }
    BigDecimal off = discount.setScale(2, RoundingMode.HALF_UP);
    if (off.compareTo(merchandise) > 0) {
      return merchandise.setScale(2, RoundingMode.HALF_UP);
    }
    return off;
  }

  public static StackMoney stack(List<Group> groups, BigDecimal discount) {
    BigDecimal merchandise = ZERO;
    List<BigDecimal> payables = new ArrayList<>();
    for (Group group : groups) {
      BigDecimal goods = group.merchandise().setScale(2, RoundingMode.HALF_UP);
      merchandise = merchandise.add(goods);
      payables.add(goods);
    }
    BigDecimal off = once(discount, merchandise);
    return new StackMoney(
        off, merchandise.subtract(off).setScale(2, RoundingMode.HALF_UP), List.copyOf(payables));
  }

  public static BigDecimal applied(BigDecimal configured, boolean on) {
    if (!on || configured == null) {
      return ZERO;
    }
    return configured.setScale(2, RoundingMode.HALF_UP);
  }

  public static String money(BigDecimal amount) {
    if (amount == null) {
      return null;
    }
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static String label(String display, String name, String productId) {
    if (display != null && !display.isBlank()) {
      return display.trim();
    }
    if (name != null && !name.isBlank()) {
      return name.trim();
    }
    return productId;
  }

  public static String image(List<String> images) {
    if (images == null) {
      return null;
    }
    for (String image : images) {
      if (image != null && !image.isBlank()) {
        return image;
      }
    }
    return null;
  }

  public static String rxStatus(String port) {
    if ("pending".equals(port)) {
      return "PENDING_VERIFICATION";
    }
    if ("approved".equals(port)) {
      return "VERIFIED";
    }
    if ("rejected".equals(port)) {
      return "REJECTED";
    }
    return "NOT_UPLOADED";
  }

  public static boolean prescriptionBlocks(boolean required, String status) {
    if (!required) {
      return false;
    }
    return !"PENDING_VERIFICATION".equals(status) && !"VERIFIED".equals(status);
  }

  public static List<String> blockers(
      boolean empty,
      boolean address,
      boolean stack,
      boolean payment,
      boolean delivery,
      boolean prescription,
      String unavailable) {
    List<String> codes = new ArrayList<>();
    if (empty) {
      codes.add("EMPTY_CART");
    }
    if (!address) {
      codes.add("SELECT_ADDRESS");
    }
    if (unavailable != null) {
      codes.add(unavailable);
    }
    if (!empty && !stack) {
      codes.add("NO_STACK");
    }
    if (!empty && !payment) {
      codes.add("SELECT_PAYMENT_METHOD");
    }
    if (!empty && !delivery) {
      codes.add("SELECT_DELIVERY_TYPE");
    }
    if (prescription) {
      codes.add("PRESCRIPTION_REQUIRED");
    }
    return List.copyOf(codes);
  }

  /** Why no nearby pharmacy can take the order now, or null when one can. */
  public static String unavailable(
      boolean address, boolean nearby, boolean accepting, boolean closed) {
    if (address && !nearby) {
      return NOT_SERVICEABLE;
    }
    if (address && !accepting) {
      return PHARMACIES_PAUSED;
    }
    return closed ? PHARMACY_CLOSED : null;
  }

  /** The sentence checkout answers with, or the fallback when availability is not the cause. */
  public static String refusal(List<String> blockers, String fallback) {
    if (blockers.contains(NOT_SERVICEABLE)) {
      return "We don't deliver to this address yet";
    }
    if (blockers.contains(PHARMACIES_PAUSED)) {
      return "Pharmacies near you aren't taking orders right now";
    }
    if (blockers.contains(PHARMACY_CLOSED)) {
      return "The pharmacy is closed right now";
    }
    return fallback;
  }

  private static boolean cheaper(Offer offer, Offer best) {
    int price = offer.price().compareTo(best.price());
    if (price != 0) {
      return price < 0;
    }
    return offer.pharmacyId().compareTo(best.pharmacyId()) < 0;
  }

  private static String productId(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(PRODUCT);
    }
    String id = raw.trim();
    if (id.isEmpty() || id.length() > 80) {
      throw new Invalid(PRODUCT);
    }
    return id;
  }

  private static int qty(Object value) {
    if (value instanceof Integer number) {
      return range(number);
    }
    if (value instanceof Long number) {
      if (number < 1 || number > MAX_QTY) {
        throw new Invalid(QTY_RANGE);
      }
      return number.intValue();
    }
    if (value instanceof BigDecimal number) {
      if (number.stripTrailingZeros().scale() > 0) {
        throw new Invalid(QTY_WHOLE);
      }
      try {
        return range(number.intValueExact());
      } catch (ArithmeticException exception) {
        throw new Invalid(QTY_RANGE);
      }
    }
    if (value instanceof Double number) {
      if (!Double.isFinite(number) || number % 1 != 0) {
        throw new Invalid(QTY_WHOLE);
      }
      return range(number.intValue());
    }
    throw new Invalid(QTY_WHOLE);
  }

  private static int range(int qty) {
    if (qty < 1 || qty > MAX_QTY) {
      throw new Invalid(QTY_RANGE);
    }
    return qty;
  }

  private static String token(Object value, String required, String unknown, String... allowed) {
    if (!(value instanceof String raw)) {
      throw new Invalid(required);
    }
    String token = raw.trim().toUpperCase(Locale.ROOT);
    if (token.isEmpty()) {
      throw new Invalid(required);
    }
    for (String option : allowed) {
      if (option.equals(token)) {
        return token;
      }
    }
    throw new Invalid(unknown);
  }
}
