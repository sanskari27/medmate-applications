package in.medmate.pharmacy.domain.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class RiderRules {

  public static final int MAX_BYTES = 2 * 1024 * 1024;
  public static final int IDLE_SECONDS = 180;
  public static final int PING_GAP_SECONDS = 2;
  public static final int NEXT_PING_SECONDS = 10;
  public static final UUID FILES = UUID.fromString("00000000-0000-4000-8000-0000000000e0");

  public static final String RIDER_ACCESS = "Rider access is required";
  public static final String RIDER_ACCOUNT = "A rider account is required";
  public static final String STAFF_ACCESS = "This action is not allowed.";
  public static final String NOT_APPROVED = "Rider is not approved";
  public static final String RIDE = "Your ride is in progress";
  public static final String ONLINE_REQUIRED = "Online is required";
  public static final String GO_ONLINE = "Go online before sending a location";
  public static final String LAT_REQUIRED = "Latitude and longitude are required";
  public static final String LAT_INVALID = "Latitude or longitude is not valid";
  public static final String ACCURACY = "Accuracy is not valid";
  public static final String SPEED = "Speed is not valid";
  public static final String HEADING = "Heading is not valid";
  public static final String TOO_SOON = "Location was sent too recently";
  public static final String SLOT = "Document slot is not valid";
  public static final String NOT_FOUND = "Rider was not found";
  public static final String DOCUMENT = "Document was not found";
  public static final String PHOTO = "Photo was not found";
  public static final String DECISION = "Decision is required";
  public static final String COMMENT_REQUIRED = "A comment is required";
  public static final String COMMENT_LONG = "Comment is too long";
  public static final String NOT_WAITING = "The rider is not waiting for this decision";
  public static final String PAGE = "Page is not valid";
  public static final String STATUS = "Status is not valid";
  public static final String RATES = "Rates are required";
  public static final String RATE_RANGE =
      "A rate must be a whole number of rupees from 0 to 100000";
  public static final String STAGES = "Daily bonus stages are required";
  public static final String STAGE_LIMIT = "At most 20 stages";
  public static final String ORDER_COUNT =
      "Each order count is an integer from 1 through 10000, unique";
  public static final String BONUS = "Each bonus is a whole number of rupees from 0 to 100000";
  public static final String PAYOUT_SAVE =
      "Save a confirmed bank account or UPI id before cashing out";

  /** In the list: approved riders whose new payout details nobody has confirmed. */
  public static final String BANK_HOLD = "bank_hold";

  public static final String WALLET_ZERO = "Wallet balance is zero";
  public static final String AMOUNT = "Enter an amount in rupees";
  public static final String AMOUNT_HIGH = "Amount is more than the wallet balance";
  public static final String CASH_HELD =
      "Hand in the cash you hold, and pay what you owe MedMate, before you withdraw this amount";
  public static final String DEPOSIT_HIGH = "Amount is more than the cash the rider holds";
  public static final String REPAYMENT_HIGH = "Amount is more than the rider owes";
  public static final String METHOD = "Choose how the money came: cash, bank or UPI";
  public static final String APPROVED_TITLE = "You're approved";
  public static final String APPROVED_BODY = "You can go on duty.";
  public static final String REJECTED_TITLE = "Rider profile needs changes";

  public static final List<String> SLOTS =
      List.of("aadhaar", "pan", "driving_licence", "registration_certificate", "insurance");

  /**
   * A collection that is older than this and not handed in makes the deposit late. The queue of
   * work reads the same constant.
   */
  // shortcut: the same for everybody and fixed here, the settings (doc 21) make it editable
  public static final Duration DEPOSIT_LATE = Duration.ofHours(24);

  RiderRules() {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public static final class Conflict extends RuntimeException {
    public Conflict(String message) {
      super(message);
    }
  }

  public static final class Denied extends RuntimeException {
    public Denied(String message) {
      super(message);
    }
  }

  public static final class Limited extends RuntimeException {
    public Limited(String message) {
      super(message);
    }
  }

  public record Page(int page, int size) {}

  public record Fix(
      double latitude, double longitude, Double accuracy, Double speed, Double heading) {}

  public record Decision(boolean reject, String comment) {}

  public record Copy(String title, String body) {}

  public record Stage(int orderCount, int bonusRupees) {}

  public record Work(Integer perOrderRupees, Integer perKmRupees, List<Stage> dailyBonuses) {}

  private static final Set<String> IDENTITY =
      Set.of("aadhaarNumber", "panNumber", "drivingLicenceNumber", "registrationCertificateNumber");

  public static void rider(Principal principal, String denied) {
    if (principal == null || principal.disabled() || principal.kind() != AccountKind.RIDER) {
      throw new Denied(denied);
    }
  }

  public static boolean online(String status, boolean busy, boolean requested) {
    if (!requested) {
      if (busy) {
        throw new Conflict(RIDE);
      }
      return false;
    }
    if (!"approved".equals(status)) {
      throw new Conflict(NOT_APPROVED);
    }
    return true;
  }

  public static boolean presence(JsonNode body) {
    if (body == null
        || !body.isObject()
        || !body.has("online")
        || !body.get("online").isBoolean()) {
      throw new Invalid(ONLINE_REQUIRED);
    }
    return body.get("online").booleanValue();
  }

  public static void ping(boolean approved, boolean online) {
    if (!approved) {
      throw new Denied(NOT_APPROVED);
    }
    if (!online) {
      throw new Conflict(GO_ONLINE);
    }
  }

  public static Fix location(JsonNode body) {
    if (body == null
        || !body.isObject()
        || !body.hasNonNull("latitude")
        || !body.hasNonNull("longitude")) {
      throw new Invalid(LAT_REQUIRED);
    }
    double latitude = finite(body.get("latitude"));
    double longitude = finite(body.get("longitude"));
    if (Double.isNaN(latitude)
        || Double.isNaN(longitude)
        || latitude < -90
        || latitude > 90
        || longitude < -180
        || longitude > 180) {
      throw new Invalid(LAT_INVALID);
    }
    return new Fix(
        latitude,
        longitude,
        optional(body, "accuracy", 0, 1000, ACCURACY),
        optional(body, "speed", 0, 60, SPEED),
        optional(body, "heading", 0, 360, HEADING));
  }

  public static void gap(Instant previous, Instant now) {
    if (previous != null && now.isBefore(previous.plusSeconds(PING_GAP_SECONDS))) {
      throw new Limited(TOO_SOON);
    }
  }

  public static boolean idle(Instant recordedAt, Instant now) {
    if (recordedAt == null) {
      return true;
    }
    return recordedAt.isBefore(now.minusSeconds(IDLE_SECONDS));
  }

  public static String slot(String raw) {
    if (raw == null) {
      throw new Invalid(SLOT);
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if (!SLOTS.contains(value)) {
      throw new Invalid(SLOT);
    }
    return value;
  }

  public static Page page(String page, String size) {
    return new Page(number(page, 1, false), number(size, 25, true));
  }

  public static String listStatus(String raw) {
    if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
      return null;
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if ("incomplete".equals(value)
        || "pending".equals(value)
        || "approved".equals(value)
        || "rejected".equals(value)
        || BANK_HOLD.equals(value)) {
      return value;
    }
    throw new Invalid(STATUS);
  }

  public static Decision review(String status, String decisionRaw, String commentRaw) {
    String current = status == null ? "" : status;
    if (!"pending".equals(current) && !"rejected".equals(current) && !"approved".equals(current)) {
      throw new Conflict(NOT_WAITING);
    }
    String decision = decisionRaw == null ? "" : decisionRaw.trim().toLowerCase(Locale.ROOT);
    String comment = blank(commentRaw);
    if ("approve".equals(decision)) {
      if (!"pending".equals(current) && !"rejected".equals(current)) {
        throw new Conflict(NOT_WAITING);
      }
      length(comment);
      return new Decision(false, comment);
    }
    if ("reject".equals(decision)) {
      if (comment == null) {
        throw new Invalid(COMMENT_REQUIRED);
      }
      length(comment);
      return new Decision(true, comment);
    }
    if ("pending".equals(current) || "rejected".equals(current)) {
      throw new Invalid(DECISION);
    }
    throw new Conflict(NOT_WAITING);
  }

  public static Copy notice(boolean rejected, String comment) {
    if (rejected) {
      return new Copy(REJECTED_TITLE, comment);
    }
    return new Copy(APPROVED_TITLE, APPROVED_BODY);
  }

  public static Work rates(JsonNode body) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw new Invalid(RATES);
    }
    Integer perOrder = rate(body, "perOrderRupees");
    Integer perKm = rate(body, "perKmRupees");
    if (!body.has("dailyBonuses") || body.get("dailyBonuses").isNull()) {
      throw new Invalid(STAGES);
    }
    JsonNode stages = body.get("dailyBonuses");
    if (!stages.isArray()) {
      throw new Invalid(STAGES);
    }
    if (stages.size() > 20) {
      throw new Invalid(STAGE_LIMIT);
    }
    List<Stage> parsed = new ArrayList<>();
    Set<Integer> seen = new HashSet<>();
    for (JsonNode stage : stages) {
      if (stage.isNull() || !stage.isObject()) {
        throw new Invalid(ORDER_COUNT);
      }
      int count = whole(stage.get("orderCount"), ORDER_COUNT, 1, 10_000);
      if (!seen.add(count)) {
        throw new Invalid(ORDER_COUNT);
      }
      parsed.add(new Stage(count, whole(stage.get("bonusRupees"), BONUS, 0, 100_000)));
    }
    parsed.sort(Comparator.comparingInt(Stage::orderCount));
    return new Work(perOrder, perKm, List.copyOf(parsed));
  }

  public static void payoutReady(
      String kind, boolean accepted, String holder, String number, String ifsc, String upi) {
    if (accepted && "bank".equals(kind) && filled(holder) && filled(number) && filled(ifsc)) {
      return;
    }
    if (accepted && "upi".equals(kind) && filled(upi)) {
      return;
    }
    throw new Invalid(PAYOUT_SAVE);
  }

  /**
   * @param due the cash that the rider holds and the money that the rider owes, together. Paise
   *     round against the rider, because the wallet has whole rupees only. It is below zero when an
   *     old deposit was recorded twice, and that is no pay of the rider
   */
  public static int cashoutAmount(JsonNode body, int wallet, BigDecimal due) {
    if (wallet < 1) {
      throw new Invalid(WALLET_ZERO);
    }
    int balance =
        BigDecimal.valueOf(wallet)
            .subtract(due.max(BigDecimal.ZERO))
            .setScale(0, RoundingMode.DOWN)
            .intValue();
    if (balance < 1) {
      throw new Invalid(CASH_HELD);
    }
    if (body == null || body.isNull() || !body.has("amount") || body.get("amount").isNull()) {
      return balance;
    }
    int amount = whole(body.get("amount"), AMOUNT, 1, Integer.MAX_VALUE);
    if (amount > balance) {
      throw new Invalid(amount > wallet ? AMOUNT_HIGH : CASH_HELD);
    }
    return amount;
  }

  /** Finance pays the rider and may see the bank numbers in full, but not one of these. */
  public static boolean identityField(String field) {
    return field != null && IDENTITY.contains(field);
  }

  /** The reviewer compares the last digits with the document, so the full number stays hidden. */
  public static String maskedAadhaar(String number) {
    return number == null ? null : "XXXXXXXX" + number.substring(number.length() - 4);
  }

  public static String depositKey(String raw) {
    if (raw == null || raw.isBlank() || raw.trim().length() > 64) {
      throw new Invalid("Send an Idempotency-Key with 64 characters or less");
    }
    return raw.trim();
  }

  /**
   * @param most what the rider holds, or what the rider owes
   * @param high the answer to a larger amount
   */
  public static BigDecimal handIn(String raw, BigDecimal most, String high) {
    String text = raw == null ? "" : raw.trim();
    if (!text.matches("[0-9]{1,9}(\\.[0-9]{1,2})?") || new BigDecimal(text).signum() == 0) {
      throw new Invalid(AMOUNT);
    }
    BigDecimal amount = new BigDecimal(text).setScale(2);
    if (amount.compareTo(most) > 0) {
      throw new Invalid(high);
    }
    return amount;
  }

  public static String method(String raw) {
    if (raw == null || !Set.of("cash", "bank", "upi").contains(raw)) {
      throw new Invalid(METHOD);
    }
    return raw;
  }

  public static String rupees(int whole) {
    return BigDecimal.valueOf(whole).setScale(2).toPlainString();
  }

  public static String text(JsonNode body, String field) {
    if (body == null || !body.has(field) || body.get(field).isNull()) {
      return null;
    }
    return body.get(field).asText();
  }

  private static void length(String comment) {
    if (comment != null && comment.length() > 2000) {
      throw new Invalid(COMMENT_LONG);
    }
  }

  private static String blank(String raw) {
    if (raw == null) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    return trimmed;
  }

  private static Integer rate(JsonNode body, String field) {
    if (!body.has(field) || body.get(field).isNull()) {
      return null;
    }
    return whole(body.get(field), RATE_RANGE, 0, 100_000);
  }

  private static int whole(JsonNode node, String invalid, int min, int max) {
    BigDecimal value = decimal(node, invalid);
    if (value.stripTrailingZeros().scale() > 0) {
      throw new Invalid(invalid);
    }
    int rupees;
    try {
      rupees = value.intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(invalid);
    }
    if (rupees < min || rupees > max) {
      throw new Invalid(invalid);
    }
    return rupees;
  }

  private static BigDecimal decimal(JsonNode node, String invalid) {
    if (node == null || node.isNull()) {
      throw new Invalid(invalid);
    }
    if (node.isNumber()) {
      return node.decimalValue();
    }
    if (!node.isTextual()) {
      throw new Invalid(invalid);
    }
    String text = node.asText().trim();
    if (!text.matches("^[0-9]+(\\.[0-9]+)?$")) {
      throw new Invalid(invalid);
    }
    return new BigDecimal(text);
  }

  private static int number(String raw, int fallback, boolean size) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1 || (size && value > 100)) {
        throw new Invalid(PAGE);
      }
      return value;
    } catch (NumberFormatException ex) {
      throw new Invalid(PAGE);
    }
  }

  private static double finite(JsonNode node) {
    if (!node.isNumber()) {
      return Double.NaN;
    }
    return node.doubleValue();
  }

  private static Double optional(
      JsonNode body, String field, double min, double max, String message) {
    if (!body.has(field) || body.get(field).isNull()) {
      return null;
    }
    double value = finite(body.get(field));
    if (Double.isNaN(value) || value < min || value > max) {
      throw new Invalid(message);
    }
    return value;
  }

  private static boolean filled(String value) {
    return value != null && !value.isBlank();
  }
}
