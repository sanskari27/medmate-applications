package in.medmate.pharmacy.domain.prescriptions;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PrescriptionRules {

  public static final int MAX_BYTES = 6 * 1024 * 1024;
  public static final int MAX_PAGES = 10;
  public static final UUID FILES = UUID.fromString("00000000-0000-4000-8000-0000000000d0");

  public static final int UPLOADS_A_DAY = 20;
  public static final String TOO_MANY_UPLOADS =
      "You can upload 20 prescriptions a day. Try again tomorrow";
  public static final String CHOOSE = "Choose a prescription file";
  public static final String TYPE = "Prescription must be a PDF or image";
  public static final String TOO_LARGE = "Prescription file is too large";
  public static final String TOO_MANY_FILES = "A prescription can include at most 10 files";
  public static final String DOCTOR = "Enter the doctor named on the prescription";
  public static final String NOT_FOUND = "Prescription was not found";
  public static final String DECISION_REQUIRED = "Decision is required";
  public static final String DECISION_UNKNOWN = "Decision is not recognised";
  public static final String REASON = "A rejection reason is required";
  public static final String CHOOSE_MEDICINE = "Choose at least one medicine";
  public static final String TOO_MANY = "A prescription can include at most 50 medicines";
  public static final String MEDICINE = "Medicine is required";
  public static final String DUPLICATE = "Each medicine is listed once";
  public static final String QTY_WHOLE = "Quantity must be a whole number";
  public static final String QTY_RANGE = "Quantity must be from 1 to 99";
  public static final String EXPIRES = "Choose an expiry date";
  public static final String EXPIRES_PAST = "Choose today or a later expiry";
  public static final String STATUS = "Status is not recognised";
  public static final String NOT_APPROVED = "This prescription is not approved";
  public static final String NO_MEDICINES = "This prescription has no medicines";
  public static final String ALREADY = "This prescription is already reviewed";
  public static final String CATALOG = "Medicine was not found in the catalogue";
  public static final String STOCK = "Medicine is not stocked at a pharmacy";

  private static final ObjectMapper JSON =
      new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
  private static final byte[] PDF = {'%', 'P', 'D', 'F'};
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
  private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
  private static final byte[] WEBP = {'W', 'E', 'B', 'P'};

  PrescriptionRules() {}

  public record Chosen(String productId, int qty) {}

  public record UploadDecision(
      boolean approve,
      String reason,
      List<Chosen> lines,
      LocalDate expiresOn,
      String prescribedBy) {}

  public static String type(byte[] body) {
    if (body == null || body.length == 0) {
      throw new Invalid(CHOOSE);
    }
    if (body.length > MAX_BYTES) {
      throw new Invalid(TOO_LARGE);
    }
    if (matches(body, 0, PDF)) {
      return "application/pdf";
    }
    if (matches(body, 0, JPEG)) {
      return "image/jpeg";
    }
    if (matches(body, 0, PNG)) {
      return "image/png";
    }
    if (matches(body, 0, RIFF) && matches(body, 8, WEBP)) {
      return "image/webp";
    }
    throw new Invalid(TYPE);
  }

  public static String fileName(String raw) {
    String name = raw == null ? "" : raw;
    int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
    if (slash >= 0) {
      name = name.substring(slash + 1);
    }
    StringBuilder cleaned = new StringBuilder();
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      if (!Character.isISOControl(c)) {
        cleaned.append(c);
      }
    }
    name = cleaned.toString().trim();
    if (name.isEmpty()) {
      return "prescription";
    }
    if (name.length() > 120) {
      return name.substring(name.length() - 120);
    }
    return name;
  }

  public static String slot(UUID accountId, UUID uploadId) {
    return slot(accountId, uploadId, 0);
  }

  public static String slot(UUID accountId, UUID uploadId, int page) {
    String base = "prescriptions/" + accountId + "/" + uploadId;
    if (page == 0) {
      return base;
    }
    return base + "/" + page;
  }

  public static boolean mayRead(Principal actor, UUID ownerId) {
    if (actor == null || actor.disabled() || ownerId == null) {
      return false;
    }
    if (actor.kind() == AccountKind.CUSTOMER && ownerId.equals(actor.accountId())) {
      return true;
    }
    if (actor.kind() == AccountKind.ADMIN) {
      return true;
    }
    return actor.kind() == AccountKind.PLATFORM_STAFF && actor.subtypes().contains("pharmacist");
  }

  public static boolean reviewer(Principal actor) {
    if (actor == null || actor.disabled()) {
      return false;
    }
    if (actor.kind() == AccountKind.ADMIN) {
      return true;
    }
    return actor.kind() == AccountKind.PLATFORM_STAFF && actor.subtypes().contains("pharmacist");
  }

  public static boolean current(
      String expected, String status, LocalDate expiresOn, LocalDate today) {
    return expected.equals(status) && expiresOn != null && !today.isAfter(expiresOn);
  }

  public static String status(String raw, String... allowed) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim();
    for (String option : allowed) {
      if (option.equals(value)) {
        return value;
      }
    }
    throw new Invalid(STATUS);
  }

  public static String medicineName(String display, String product, String id) {
    String name = text(display);
    if (name == null) {
      name = text(product);
    }
    if (name == null) {
      name = id;
    }
    if (name.length() > 120) {
      return name.substring(0, 120);
    }
    return name;
  }

  public static UploadDecision decision(JsonNode body, LocalDate today) {
    Map<String, Object> fields = object(body, DECISION_REQUIRED);
    String decision = token(fields.get("decision"));
    if (decision == null) {
      throw new Invalid(DECISION_REQUIRED);
    }
    if ("reject".equals(decision)) {
      return new UploadDecision(false, reason(fields.get("reason")), List.of(), null, null);
    }
    if (!"approve".equals(decision)) {
      throw new Invalid(DECISION_UNKNOWN);
    }
    return new UploadDecision(
        true,
        null,
        lines(fields.get("lines")),
        expiry(fields.get("expiresOn"), today),
        doctor(fields.get("prescribedBy")));
  }

  static Map<String, Object> object(JsonNode body, String message) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw new Invalid(message);
    }
    return JSON.convertValue(body, MAP);
  }

  static int qty(Object value) {
    if (!(value instanceof Number number)) {
      throw new Invalid(QTY_WHOLE);
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(number.toString());
    } catch (NumberFormatException ex) {
      throw new Invalid(QTY_WHOLE);
    }
    if (parsed.scale() > 0) {
      throw new Invalid(QTY_WHOLE);
    }
    int qty;
    try {
      qty = parsed.intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(QTY_RANGE);
    }
    if (qty < 1 || qty > 99) {
      throw new Invalid(QTY_RANGE);
    }
    return qty;
  }

  static String reason(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(REASON);
    }
    String text = raw.trim();
    if (text.isEmpty() || text.length() > 240) {
      throw new Invalid(REASON);
    }
    return text;
  }

  static String doctor(Object value) {
    String name = value instanceof String raw ? raw.trim() : "";
    if (name.isEmpty() || name.length() > 120) {
      throw new Invalid(DOCTOR);
    }
    return name;
  }

  static LocalDate expiry(Object value, LocalDate today) {
    if (!(value instanceof String raw)) {
      throw new Invalid(EXPIRES);
    }
    LocalDate date;
    try {
      date = LocalDate.parse(raw.trim());
    } catch (DateTimeParseException ex) {
      throw new Invalid(EXPIRES);
    }
    if (date.isBefore(today)) {
      throw new Invalid(EXPIRES_PAST);
    }
    return date;
  }

  static String product(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String id = raw.trim();
    if (id.isEmpty() || id.length() > 80) {
      throw new Invalid(message);
    }
    return id;
  }

  static String bounded(Object value, int max, String missing, String tooLong) {
    if (!(value instanceof String raw)) {
      throw new Invalid(missing);
    }
    String text = raw.trim();
    if (text.isEmpty()) {
      throw new Invalid(missing);
    }
    if (text.length() > max) {
      throw new Invalid(tooLong);
    }
    return text;
  }

  static String optional(Object value, int max, String tooLong) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(tooLong);
    }
    String text = raw.trim();
    if (text.isEmpty()) {
      return null;
    }
    if (text.length() > max) {
      throw new Invalid(tooLong);
    }
    return text;
  }

  static UUID id(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new Invalid(message);
    }
  }

  static UUID optionalId(Object value, String message) {
    if (value == null) {
      return null;
    }
    return id(value, message);
  }

  private static boolean matches(byte[] body, int offset, byte[] magic) {
    int end = offset + magic.length;
    return body.length >= end && Arrays.equals(body, offset, end, magic, 0, magic.length);
  }

  private static String text(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private static String token(Object value) {
    if (!(value instanceof String raw)) {
      return null;
    }
    String text = raw.trim();
    if (text.isEmpty()) {
      return null;
    }
    return text;
  }

  private static List<Chosen> lines(Object value) {
    if (!(value instanceof List<?> raw) || raw.isEmpty()) {
      throw new Invalid(CHOOSE_MEDICINE);
    }
    if (raw.size() > 50) {
      throw new Invalid(TOO_MANY);
    }
    LinkedHashSet<String> seen = new LinkedHashSet<>();
    List<Chosen> lines = new ArrayList<>();
    for (Object item : raw) {
      if (!(item instanceof Map<?, ?> map)) {
        throw new Invalid(MEDICINE);
      }
      String id = product(map.get("productId"), MEDICINE);
      if (!seen.add(id)) {
        throw new Invalid(DUPLICATE);
      }
      lines.add(new Chosen(id, qty(map.get("qty"))));
    }
    return List.copyOf(lines);
  }
}
