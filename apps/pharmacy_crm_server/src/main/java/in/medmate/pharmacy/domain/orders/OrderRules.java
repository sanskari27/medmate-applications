package in.medmate.pharmacy.domain.orders;

import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class OrderRules {

  public static final String PAYMENT_PENDING = "PAYMENT_PENDING";
  public static final String PRESCRIPTION_PENDING = "PRESCRIPTION_PENDING";
  public static final String CONFIRMATION_PENDING = "CONFIRMATION_PENDING";
  public static final String ASSIGNING_RIDER = "ASSIGNING_RIDER";
  public static final String RIDER_ASSIGNED = "RIDER_ASSIGNED";
  public static final String RIDER_ARRIVED_PHARMACY = "RIDER_ARRIVED_PHARMACY";
  public static final String RIDER_ON_THE_WAY = "RIDER_ON_THE_WAY";
  public static final String RIDER_ARRIVED_CUSTOMER = "RIDER_ARRIVED_CUSTOMER";
  public static final String DELIVERED = "DELIVERED";
  public static final String CANCELLED = "CANCELLED";

  public static final String NOT_REQUIRED = "NOT_REQUIRED";
  public static final String PENDING = "PENDING";
  public static final String PAID = "PAID";
  public static final String FAILED = "FAILED";
  public static final String REFUNDED = "REFUNDED";

  public static final String NEAR = "NEAR";
  public static final String WIDE = "WIDE";
  public static final String GRACE = "GRACE";
  public static final String WIDE_RETRY = "WIDE_RETRY";

  public static final BigDecimal ONE = new BigDecimal("1.00");
  public static final double ARRIVAL_KM = 0.1;
  public static final int OTP_LOCK = 5;
  public static final int DENIAL_SECONDS = 300;
  public static final int FIX_SECONDS = 30;
  public static final int KEY_MAX = 80;

  public static final String KEY = "Idempotency-Key is required";
  public static final String KEY_LONG = "Idempotency-Key is too long";
  public static final String BLOCKED = "Checkout blocked";
  public static final String CHANGED = "The cart total changed. Check it and order again";
  public static final String MIN_ONLINE = "Online payment needs at least 1.00";

  /** The app promises the referral for health products in a first order above this. */
  public static final BigDecimal REFERRAL_ABOVE = new BigDecimal("199");

  public static final String TOO_MANY =
      "You have too many open orders. Wait until one is delivered.";
  public static final String METHOD = "Payment method is not enabled";
  public static final String UNCONFIGURED = "Cashfree is not configured";
  public static final String PHONE = "A 10-digit mobile number is required";
  public static final String STOCK = "Not enough stock";
  public static final String EMPTY = "Cart cannot be fulfilled";
  public static final String CANCEL = "Order cannot be cancelled now";
  public static final String OTP_WRONG = "Delivery code does not match";
  public static final String OTP_LOCKED = "Delivery code is locked";
  public static final String UNPAID = "Collect payment before delivery";

  /** What the customer reads while staff look for another rider. Staff keep the reason. */
  public static final String NEXT_RIDER = "We are looking for another rider.";

  public static final String STEP = "Order cannot move to that status";
  public static final String FAR = "Rider is too far from the stop";
  public static final String STALE = "Rider location is too old";
  public static final String BUSY = "Rider already has an order";
  public static final String CASH = "Hand in the cash you hold before you take another COD order";
  public static final String AMOUNT = "Payment amount does not match";
  public static final String SIGNATURE = "Signature was not accepted";
  public static final String DECISION = "Decision was not accepted";
  public static final String REASON = "A reason is required";
  public static final String DOCTOR = "Enter the doctor named on the prescription";
  public static final String MISSING = "Order was not found";
  public static final String WAVE = "Offer wave is not known";
  public static final String PHOTO = "Photo is required";
  public static final String PHOTO_TYPE = "File type is not allowed";
  public static final String PHOTO_SIZE = "File is too large";
  public static final String PHOTO_STATUS = "Photograph the sealed parcel at the pharmacy";
  public static final String PHOTO_MISSING = "Sealed parcel photo was not found";
  public static final String PAGE = "Page is not valid";
  public static final String FILTER_STATUS = "Status filter is not recognised";
  public static final String DATE = "Date filter is not valid";
  public static final String FROM_AFTER = "From must be before to";
  public static final int PHOTO_BYTES = 5 * 1024 * 1024;

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  OrderRules() {}

  public enum Winner {
    REFUND,
    SETTLE,
    IGNORE
  }

  public record Part(UUID pharmacyId, BigDecimal merchandise) {}

  public record Slice(
      UUID pharmacyId,
      BigDecimal merchandise,
      BigDecimal discount,
      BigDecimal platform,
      BigDecimal extra,
      int wallet,
      BigDecimal payable) {}

  public record Lot(String batchNo, String expiry, int qty, int gst, BigDecimal onlinePrice) {}

  public record Take(String batchNo, int qty) {}

  public static final class Invalid extends IllegalArgumentException {
    public Invalid(String message) {
      super(message);
    }
  }

  /** A capture on a cancelled order is refunded. A pending checkout can still settle. */
  public static Winner capture(String status) {
    if (CANCELLED.equals(status)) {
      return Winner.REFUND;
    }
    if (PAYMENT_PENDING.equals(status)) {
      return Winner.SETTLE;
    }
    return Winner.IGNORE;
  }

  public static String expired(String status) {
    return switch (status) {
      case PAYMENT_PENDING -> "Payment was not completed in time";
      case PRESCRIPTION_PENDING -> "The prescription was not approved in time";
      default -> "The pharmacy did not answer in time";
    };
  }

  /** Support can stop any order that has not ended. */
  public static boolean open(String status) {
    return !CANCELLED.equals(status) && !DELIVERED.equals(status);
  }

  /** After pickup the parcel is with the rider, so another rider cannot take over. */
  public static boolean reassignable(String status) {
    return ASSIGNING_RIDER.equals(status)
        || RIDER_ASSIGNED.equals(status)
        || RIDER_ARRIVED_PHARMACY.equals(status);
  }

  public static String reason(String value) {
    if (value == null || value.isBlank() || value.trim().length() > 240) {
      throw new Invalid(REASON);
    }
    return value.trim();
  }

  public static String doctor(String raw) {
    String name = raw == null ? "" : raw.trim();
    if (name.isEmpty() || name.length() > 120) {
      throw new Invalid(DOCTOR);
    }
    return name;
  }

  public static BigDecimal amount(String value) {
    try {
      return new BigDecimal(value.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(AMOUNT);
    }
  }

  public static boolean cancellable(String status) {
    return PAYMENT_PENDING.equals(status)
        || PRESCRIPTION_PENDING.equals(status)
        || CONFIRMATION_PENDING.equals(status);
  }

  /** Pharmacy desk keeps an order until the rider leaves with the parcel. */
  public static List<String> pharmacyDesk() {
    return List.of(
        PAYMENT_PENDING,
        PRESCRIPTION_PENDING,
        CONFIRMATION_PENDING,
        ASSIGNING_RIDER,
        RIDER_ASSIGNED,
        RIDER_ARRIVED_PHARMACY);
  }

  /** COD stays at the door until payment_status is PAID. NOT_REQUIRED is still unpaid. */
  public static boolean unpaidCod(String method, String paymentStatus) {
    return "COD".equals(method) && !PAID.equals(paymentStatus);
  }

  public static String opening(boolean covered) {
    return covered ? CONFIRMATION_PENDING : PRESCRIPTION_PENDING;
  }

  public static String codPayment(BigDecimal payable) {
    if (payable == null || payable.signum() < 0) {
      throw new Invalid(MIN_ONLINE);
    }
    if (payable.signum() == 0) {
      return PAID;
    }
    return PENDING;
  }

  public static boolean online(String method) {
    return "CARD".equals(method) || "UPI".equals(method);
  }

  public static void onlinePayable(String method, BigDecimal payable) {
    if (online(method) && (payable == null || payable.compareTo(ONE) < 0)) {
      throw new Invalid(MIN_ONLINE);
    }
  }

  /** Whole credits, one credit per rupee. Card and UPI keep at least 1.00 to charge. */
  public static int walletRoom(BigDecimal payable, boolean online) {
    if (payable == null || payable.signum() <= 0) {
      return 0;
    }
    BigDecimal room = online ? payable.subtract(ONE) : payable;
    if (room.signum() <= 0) {
      return 0;
    }
    return room.setScale(0, RoundingMode.DOWN).intValue();
  }

  /**
   * Prepaid refund keeps the fee it is given. Null means there is nothing to refund. Zero means the
   * capture is only the fee, so the payment is marked refunded without calling the port.
   */
  public static BigDecimal refundAmount(
      String method, String paymentStatus, BigDecimal payable, BigDecimal platformFee) {
    if (!online(method) || !PAID.equals(paymentStatus) || payable == null) {
      return null;
    }
    BigDecimal platform = platformFee == null ? ZERO : money(platformFee);
    BigDecimal amount = money(payable).subtract(platform);
    if (amount.signum() < 0) {
      return ZERO;
    }
    return amount;
  }

  public static String idempotency(String key) {
    if (key == null) {
      throw new Invalid(KEY);
    }
    String trimmed = key.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(KEY);
    }
    if (trimmed.length() > KEY_MAX) {
      throw new Invalid(KEY_LONG);
    }
    return trimmed;
  }

  public static String nationalPhone(String phone) {
    if (phone == null) {
      throw new Invalid(PHONE);
    }
    StringBuilder digits = new StringBuilder();
    for (int index = 0; index < phone.length(); index++) {
      char character = phone.charAt(index);
      if (character >= '0' && character <= '9') {
        digits.append(character);
      }
    }
    if (digits.length() < 10) {
      throw new Invalid(PHONE);
    }
    return digits.substring(digits.length() - 10);
  }

  public static String lineName(String name, String productId) {
    String value = name == null || name.isBlank() ? productId : name.trim();
    if (value.length() > 120) {
      return value.substring(0, 120);
    }
    return value;
  }

  public static String customerName(String display) {
    if (display == null || display.isBlank()) {
      return "Customer";
    }
    String trimmed = display.trim();
    if (trimmed.length() > 80) {
      return trimmed.substring(0, 80);
    }
    return trimmed;
  }

  public static String otp(Random random) {
    return "%04d".formatted(random.nextInt(10_000));
  }

  public static String otpResult(String expected, String given, int attempts) {
    if (attempts >= OTP_LOCK) {
      return OTP_LOCKED;
    }
    if (!matches(expected, given)) {
      if (attempts + 1 >= OTP_LOCK) {
        return OTP_LOCKED;
      }
      return OTP_WRONG;
    }
    return null;
  }

  public static boolean matches(String expected, String given) {
    if (expected == null || given == null) {
      return false;
    }
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
  }

  public static boolean fresh(Instant recorded, Instant now) {
    if (recorded == null || now == null) {
      return false;
    }
    if (recorded.isBefore(now.minusSeconds(FIX_SECONDS))) {
      return false;
    }
    return !recorded.isAfter(now.plusSeconds(5));
  }

  public static boolean arrived(double lat1, double lon1, double lat2, double lon2) {
    return km(lat1, lon1, lat2, lon2) <= ARRIVAL_KM;
  }

  public static double km(double lat1, double lon1, double lat2, double lon2) {
    double latitude = Math.toRadians(lat2 - lat1);
    double longitude = Math.toRadians(lon2 - lon1);
    double chord =
        Math.sin(latitude / 2) * Math.sin(latitude / 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(longitude / 2)
                * Math.sin(longitude / 2);
    return 6371.0 * 2 * Math.atan2(Math.sqrt(chord), Math.sqrt(1 - chord));
  }

  public static int earn(Integer perOrder, Integer perKm, double kilometers) {
    int orderRate = perOrder == null || perOrder < 0 ? 0 : perOrder;
    int distanceRate = perKm == null || perKm < 0 ? 0 : perKm;
    double distance = Double.isFinite(kilometers) && kilometers > 0 ? kilometers : 0;
    long total = (long) orderRate + Math.round(distanceRate * distance);
    if (total > Integer.MAX_VALUE) {
      return Integer.MAX_VALUE;
    }
    return (int) total;
  }

  public static String nextWave(String wave) {
    return switch (wave) {
      case NEAR -> WIDE;
      case WIDE -> GRACE;
      case GRACE -> WIDE_RETRY;
      case WIDE_RETRY -> NEAR;
      default -> throw new Invalid(WAVE);
    };
  }

  public static boolean offersRiders(String wave) {
    return !GRACE.equals(wave);
  }

  public static boolean carrying(String status) {
    return RIDER_ASSIGNED.equals(status)
        || RIDER_ARRIVED_PHARMACY.equals(status)
        || RIDER_ON_THE_WAY.equals(status)
        || RIDER_ARRIVED_CUSTOMER.equals(status);
  }

  public static void step(String from, String to) {
    String expected =
        switch (from) {
          case RIDER_ASSIGNED -> RIDER_ARRIVED_PHARMACY;
          case RIDER_ARRIVED_PHARMACY -> RIDER_ON_THE_WAY;
          case RIDER_ON_THE_WAY -> RIDER_ARRIVED_CUSTOMER;
          case RIDER_ARRIVED_CUSTOMER -> DELIVERED;
          default -> null;
        };
    if (to == null || !to.equals(expected)) {
      throw new Invalid(STEP);
    }
  }

  public static boolean denied(Instant deniedAt, Instant now) {
    if (deniedAt == null || now == null) {
      return false;
    }
    return deniedAt.plusSeconds(DENIAL_SECONDS).isAfter(now);
  }

  public static String refundId(UUID orderId) {
    return orderId.toString().replace("-", "");
  }

  public static String tender(String method) {
    return switch (method) {
      case "CARD" -> "card";
      case "UPI" -> "upi";
      case "COD" -> "cod";
      default -> throw new Invalid(METHOD);
    };
  }

  public static String decision(String value, String reason) {
    if ("accept".equals(value) || "approve".equals(value)) {
      return "accept";
    }
    if (!"reject".equals(value)) {
      throw new Invalid(DECISION);
    }
    if (reason == null || reason.isBlank() || reason.trim().length() > 240) {
      throw new Invalid(REASON);
    }
    return "reject";
  }

  public static BigDecimal money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  public static String text(BigDecimal value) {
    return money(value).toPlainString();
  }

  public static boolean sameMoney(BigDecimal left, BigDecimal right) {
    if (left == null || right == null) {
      return false;
    }
    return money(left).compareTo(money(right)) == 0;
  }

  public static void requireStock(long free, int qty) {
    if (free < qty) {
      throw new Invalid(STOCK);
    }
  }

  /** Placed orders that the pharmacy has not billed yet. Their stock is still on the shelf. */
  /** What the customer reads on the phone, or null when the step is not news to them. */
  public static String news(String status) {
    return switch (status) {
      case PRESCRIPTION_PENDING -> "We are checking your prescription";
      case CONFIRMATION_PENDING -> "We sent your order to the pharmacy";
      case ASSIGNING_RIDER -> "The pharmacy accepted your order";
      case RIDER_ASSIGNED -> "A rider will bring your order";
      case RIDER_ON_THE_WAY -> "Your order is on the way";
      case RIDER_ARRIVED_CUSTOMER -> "The rider is at your door";
      case DELIVERED -> "Your order is delivered";
      case CANCELLED -> "Your order is cancelled";
      default -> null;
    };
  }

  /** Orders that have left the shop, or never will. */
  public static List<String> pharmacyPast() {
    return List.of(RIDER_ON_THE_WAY, RIDER_ARRIVED_CUSTOMER, DELIVERED, CANCELLED);
  }

  public static int page(String raw) {
    if (raw == null || raw.isBlank()) {
      return 1;
    }
    if (!raw.trim().matches("[1-9][0-9]{0,5}")) {
      throw new Invalid("Page is not valid");
    }
    return Integer.parseInt(raw.trim());
  }

  /** A filter and not a real status: open orders where nothing happened for STUCK_AFTER. */
  public static final String STUCK = "STUCK";

  public static final Duration STUCK_AFTER = Duration.ofMinutes(30);

  public static List<String> finished() {
    return List.of(DELIVERED, CANCELLED);
  }

  /** Orders that have not used any of a prescription. */
  public static List<String> undispensed() {
    return List.of(PAYMENT_PENDING, PRESCRIPTION_PENDING, CANCELLED);
  }

  public static List<String> unbilled() {
    return List.of(PAYMENT_PENDING, PRESCRIPTION_PENDING, CONFIRMATION_PENDING);
  }

  public static List<Slice> split(
      List<Part> parts, BigDecimal discount, BigDecimal platform, BigDecimal extra, int wallet) {
    if (parts == null || parts.isEmpty()) {
      throw new Invalid(EMPTY);
    }
    List<Part> ordered = new ArrayList<>(parts);
    ordered.sort(Comparator.comparing(part -> part.pharmacyId().toString()));
    List<BigDecimal> weights = new ArrayList<>();
    for (Part part : ordered) {
      weights.add(part.merchandise());
    }
    List<BigDecimal> discounts = shares(weights, money(discount));
    List<BigDecimal> platforms = shares(weights, money(platform));
    List<BigDecimal> extras = shares(weights, money(extra));
    List<Integer> wallets = shareCount(weights, wallet);
    List<Slice> slices = new ArrayList<>();
    for (int index = 0; index < ordered.size(); index++) {
      Part part = ordered.get(index);
      BigDecimal payable =
          money(part.merchandise())
              .subtract(discounts.get(index))
              .subtract(BigDecimal.valueOf(wallets.get(index)).setScale(2))
              .add(platforms.get(index))
              .add(extras.get(index));
      slices.add(
          new Slice(
              part.pharmacyId(),
              money(part.merchandise()),
              discounts.get(index),
              platforms.get(index),
              extras.get(index),
              wallets.get(index),
              money(payable)));
    }
    return List.copyOf(slices);
  }

  public static List<Take> allocate(List<Lot> lots, int needed, YearMonth month) {
    List<Lot> ordered = new ArrayList<>();
    if (lots != null) {
      ordered.addAll(lots);
    }
    ordered.sort(
        Comparator.comparing(lot -> lot == null || lot.expiry() == null ? "" : lot.expiry()));
    List<Take> takes = new ArrayList<>();
    int left = needed;
    for (Lot lot : ordered) {
      if (left == 0) {
        break;
      }
      if (!sellable(lot, month)) {
        continue;
      }
      int take = Math.min(left, lot.qty());
      takes.add(new Take(lot.batchNo(), take));
      left -= take;
    }
    if (left > 0) {
      throw new Invalid(STOCK);
    }
    return List.copyOf(takes);
  }

  static boolean sellable(Lot lot, YearMonth month) {
    if (lot == null || lot.qty() < 1) {
      return false;
    }
    if (lot.onlinePrice() == null || lot.onlinePrice().signum() <= 0) {
      return false;
    }
    if (lot.gst() != 0 && lot.gst() != 5 && lot.gst() != 12 && lot.gst() != 18) {
      return false;
    }
    if (lot.expiry() == null || lot.expiry().isBlank()) {
      return false;
    }
    try {
      return !YearMonth.parse(lot.expiry()).isBefore(month);
    } catch (DateTimeException exception) {
      return false;
    }
  }

  static List<BigDecimal> shares(List<BigDecimal> weights, BigDecimal total) {
    BigDecimal whole = ZERO;
    for (BigDecimal weight : weights) {
      whole = whole.add(weight);
    }
    List<BigDecimal> out = new ArrayList<>();
    BigDecimal used = ZERO;
    for (int index = 0; index < weights.size(); index++) {
      if (index == weights.size() - 1) {
        out.add(money(total.subtract(used)));
      } else if (whole.signum() == 0) {
        out.add(ZERO);
      } else {
        BigDecimal share = weights.get(index).multiply(total).divide(whole, 2, RoundingMode.DOWN);
        out.add(share);
        used = used.add(share);
      }
    }
    return out;
  }

  static List<Integer> shareCount(List<BigDecimal> weights, int total) {
    BigDecimal whole = ZERO;
    for (BigDecimal weight : weights) {
      whole = whole.add(weight);
    }
    List<Integer> out = new ArrayList<>();
    int used = 0;
    for (int index = 0; index < weights.size(); index++) {
      if (index == weights.size() - 1) {
        out.add(total - used);
      } else if (whole.signum() == 0 || total == 0) {
        out.add(0);
      } else {
        int share =
            weights
                .get(index)
                .multiply(BigDecimal.valueOf(total))
                .divide(whole, 0, RoundingMode.DOWN)
                .intValue();
        out.add(share);
        used += share;
      }
    }
    return out;
  }

  /** Same pharmacy order as {@link #split}. The last pharmacy absorbs the remainder. */
  public static List<BigDecimal> weighted(List<Part> parts, BigDecimal total) {
    if (parts == null || parts.isEmpty()) {
      throw new Invalid(EMPTY);
    }
    List<Part> ordered = new ArrayList<>(parts);
    ordered.sort(Comparator.comparing(part -> part.pharmacyId().toString()));
    List<BigDecimal> weights = new ArrayList<>();
    for (Part part : ordered) {
      weights.add(part.merchandise());
    }
    return shares(weights, money(total == null ? ZERO : total));
  }

  /** 15 minutes for the first kilometre, then 5 for each further kilometre, rounded up. */
  public static Minutes eta(double kilometers) {
    if (!Double.isFinite(kilometers) || kilometers < 0) {
      return null;
    }
    int whole = (int) Math.ceil(kilometers);
    if (whole < 1) {
      whole = 1;
    }
    int low = 15 + 5 * (whole - 1);
    return new Minutes(low, low + 15);
  }

  public static String photoType(String contentType) {
    if (!"image/jpeg".equals(contentType) && !"image/png".equals(contentType)) {
      throw new Invalid(PHOTO_TYPE);
    }
    return contentType;
  }

  public static String photoName(String original) {
    if (original == null || original.isBlank()) {
      return "parcel.jpg";
    }
    int slash = Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\'));
    String name = (slash >= 0 ? original.substring(slash + 1) : original).trim();
    if (name.isEmpty()) {
      return "parcel.jpg";
    }
    if (name.length() > 120) {
      return name.substring(name.length() - 120);
    }
    return name;
  }

  public static List<String> prescriptionQueue(String status) {
    String value = status == null || status.isBlank() ? "pending" : status.trim().toLowerCase();
    return switch (value) {
      case "pending" -> List.of(PRESCRIPTION_PENDING);
      case "rejected" -> List.of(CANCELLED);
      case "forwarded" -> forwarded();
      case "all" -> {
        List<String> all = new ArrayList<>(forwarded());
        all.add(CANCELLED);
        all.add(PRESCRIPTION_PENDING);
        yield List.copyOf(all);
      }
      default -> throw new Invalid(FILTER_STATUS);
    };
  }

  public static DeskQuery desk(
      String page,
      String size,
      String query,
      String status,
      String paymentStatus,
      String paymentMethod,
      String deliveryType,
      String prescription,
      String from,
      String to,
      String sort) {
    Window window = window(page, size);
    Instant start = instant(from);
    Instant end = instant(to);
    if (start != null && end != null && start.isAfter(end)) {
      throw new Invalid(FROM_AFTER);
    }
    return new DeskQuery(
        window.page(),
        window.size(),
        blank(query) ? null : query.trim(),
        token(
            status,
            List.of(
                PAYMENT_PENDING,
                PRESCRIPTION_PENDING,
                CONFIRMATION_PENDING,
                ASSIGNING_RIDER,
                RIDER_ASSIGNED,
                RIDER_ARRIVED_PHARMACY,
                RIDER_ON_THE_WAY,
                RIDER_ARRIVED_CUSTOMER,
                DELIVERED,
                CANCELLED,
                STUCK),
            FILTER_STATUS),
        token(
            paymentStatus,
            List.of(NOT_REQUIRED, PENDING, PAID, FAILED, REFUNDED),
            "Payment status filter is not recognised"),
        token(
            paymentMethod,
            List.of("COD", "CARD", "UPI"),
            "Payment method filter is not recognised"),
        token(
            deliveryType, List.of("INSTANT", "STANDARD"), "Delivery type filter is not recognised"),
        rx(prescription),
        start,
        end,
        ordering(sort));
  }

  public static Window window(String page, String size) {
    int pageNo = whole(page, 1, 1, Integer.MAX_VALUE, PAGE);
    int pageSize = whole(size, 25, 1, 100, PAGE);
    if ((long) (pageNo - 1) * pageSize > Integer.MAX_VALUE) {
      throw new Invalid(PAGE);
    }
    return new Window(pageNo, pageSize);
  }

  public static String like(String raw) {
    return "%"
        + raw.toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        + "%";
  }

  private static List<String> forwarded() {
    return List.of(
        CONFIRMATION_PENDING,
        ASSIGNING_RIDER,
        RIDER_ASSIGNED,
        RIDER_ARRIVED_PHARMACY,
        RIDER_ON_THE_WAY,
        RIDER_ARRIVED_CUSTOMER,
        DELIVERED);
  }

  private static int whole(String raw, int fallback, int min, int max, String message) {
    if (raw == null) {
      return fallback;
    }
    if (raw.isBlank()) {
      throw new Invalid(message);
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < min || value > max) {
        throw new Invalid(message);
      }
      return value;
    } catch (NumberFormatException exception) {
      throw new Invalid(message);
    }
  }

  private static String token(String raw, List<String> allowed, String message) {
    if (blank(raw)) {
      return null;
    }
    String value = raw.trim().toUpperCase();
    if (!allowed.contains(value)) {
      throw new Invalid(message);
    }
    return value;
  }

  private static String rx(String raw) {
    if (blank(raw)) {
      return "any";
    }
    String value = raw.trim().toLowerCase();
    if (!value.equals("any") && !value.equals("required") && !value.equals("none")) {
      throw new Invalid("Prescription filter is not recognised");
    }
    return value;
  }

  private static String ordering(String raw) {
    if (blank(raw)) {
      return "newest";
    }
    String value = raw.trim().toLowerCase();
    if (!value.equals("newest") && !value.equals("oldest") && !value.equals("payable")) {
      throw new Invalid("Sort is not recognised");
    }
    return value;
  }

  private static Instant instant(String raw) {
    if (blank(raw)) {
      return null;
    }
    try {
      return Instant.parse(raw.trim());
    } catch (DateTimeException exception) {
      throw new Invalid(DATE);
    }
  }

  private static boolean blank(String raw) {
    return raw == null || raw.isBlank();
  }

  public record Minutes(int low, int high) {}

  public record Window(int page, int size) {}

  public record DeskQuery(
      int page,
      int size,
      String query,
      String status,
      String paymentStatus,
      String paymentMethod,
      String deliveryType,
      String prescription,
      Instant from,
      Instant to,
      String sort) {}

  public record OrderCsvRow(
      String id,
      String customer,
      String phone,
      String delivery,
      String payment,
      int items,
      String payable,
      String status,
      String placed) {}

  public static String csv(List<OrderCsvRow> rows) {
    StringBuilder out =
        new StringBuilder("id,customer,phone,delivery,payment,items,payable,status,placed\n");
    for (OrderCsvRow row : rows) {
      out.append(cell(row.id()))
          .append(',')
          .append(cell(row.customer()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.delivery()))
          .append(',')
          .append(cell(row.payment()))
          .append(',')
          .append(row.items())
          .append(',')
          .append(cell(row.payable()))
          .append(',')
          .append(cell(row.status()))
          .append(',')
          .append(cell(row.placed()))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
