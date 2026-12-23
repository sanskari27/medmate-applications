package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.StaffRules;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class ProfileRules {

  public static final String DETAILS = "Profile details are required";
  public static final String OPEN_ORDER =
      "Your order is not finished. Cancel it or wait for the delivery first";
  public static final String ACCOUNT = "Account was not found";
  public static final String NAME_REQUIRED = "Full name is required";
  public static final String NAME_LONG = "Full name is too long";
  public static final String EMAIL = "Email is not valid";
  public static final String BIRTHDAY = "Date of birth is not a valid date";
  public static final String GENDER = "Choose Female, Male, or Other";
  public static final String BLOOD = "Choose a blood group";
  public static final String ALLERGY = "Allergy is not recognised";
  public static final String ALLERGY_NONE = "None known cannot be combined with another allergy";
  public static final String ALLERGY_NOTE = "Any other allergy is too long";
  public static final String EMERGENCY_NAME = "Emergency contact name is required";
  public static final String EMERGENCY_LONG = "Emergency contact name is too long";
  public static final String EMERGENCY_PHONE = "Emergency mobile number is not valid";
  public static final String PRIVACY = "Privacy settings are required";
  public static final String PARTNER = "Pharmacy details are required";
  public static final String PHARMACY_REQUIRED = "Pharmacy name is required";
  public static final String PHARMACY_LONG = "Pharmacy name is too long";
  public static final String AREA_REQUIRED = "Area in Bengaluru is required";
  public static final String AREA_LONG = "Area in Bengaluru is too long";
  public static final String PARTNER_PHONE = "Mobile number is not valid";

  private static final Pattern MAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final LocalDate FIRST = LocalDate.of(1900, 1, 1);
  private static final Set<String> GENDERS = Set.of("female", "male", "other");
  private static final Set<String> BLOODS =
      Set.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
  private static final Set<String> ALLERGIES =
      Set.of("penicillin", "sulfa", "aspirin", "painkillers", "none");

  ProfileRules() {}

  public record Profile(
      String displayName,
      String email,
      LocalDate birthday,
      String gender,
      String bloodGroup,
      List<String> allergies,
      String allergyNote,
      String emergencyName,
      String emergencyPhone) {}

  public record Privacy(
      boolean location,
      boolean notifications,
      boolean camera,
      boolean health,
      boolean usage,
      boolean offers,
      boolean payments) {}

  public record Partner(String pharmacyName, String area, String phone) {}

  public static Profile profile(Map<String, Object> body, LocalDate today) {
    String emergencyName = optional(body.get("emergencyName"), 80, EMERGENCY_LONG);
    String emergencyPhone = emergencyPhone(body.get("emergencyPhone"));
    if (emergencyName == null && emergencyPhone != null) {
      throw new Invalid(EMERGENCY_NAME);
    }
    if (emergencyName != null && emergencyPhone == null) {
      throw new Invalid(EMERGENCY_PHONE);
    }
    return new Profile(
        displayName(body.get("displayName")),
        email(body.get("email")),
        birthday(body.get("birthday"), today),
        choice(body.get("gender"), GENDERS, false, GENDER),
        choice(body.get("bloodGroup"), BLOODS, true, BLOOD),
        allergies(body.get("allergies")),
        optional(body.get("allergyNote"), 120, ALLERGY_NOTE),
        emergencyName,
        emergencyPhone);
  }

  public static Privacy privacy(Map<String, Object> body) {
    Map<String, Object> permissions = map(body.get("permissions"));
    Map<String, Object> consents = map(body.get("consents"));
    return new Privacy(
        flag(permissions, "location"),
        flag(permissions, "notifications"),
        flag(permissions, "camera"),
        flag(consents, "health"),
        flag(consents, "usage"),
        flag(consents, "offers"),
        flag(consents, "payments"));
  }

  public static Partner partner(Map<String, Object> body) {
    return new Partner(
        required(body.get("pharmacyName"), 120, PHARMACY_REQUIRED, PHARMACY_LONG),
        required(body.get("area"), 120, AREA_REQUIRED, AREA_LONG),
        mobile(body.get("phone")));
  }

  public static String join(List<String> allergies) {
    return String.join(",", allergies);
  }

  public static List<String> split(String stored) {
    if (stored == null || stored.isBlank()) {
      return List.of();
    }
    return List.of(stored.split(",", -1));
  }

  public static String national(String phone) {
    if (phone != null && phone.startsWith("+91") && phone.length() == 13) {
      return phone.substring(3);
    }
    return null;
  }

  private static String displayName(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(NAME_REQUIRED);
    }
    String name = StaffRules.displayName(raw);
    if (name == null) {
      throw new Invalid(raw.isBlank() ? NAME_REQUIRED : NAME_LONG);
    }
    return name;
  }

  private static String email(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(EMAIL);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > 160 || !MAIL.matcher(trimmed).matches()) {
      throw new Invalid(EMAIL);
    }
    return trimmed.toLowerCase(Locale.ROOT);
  }

  private static LocalDate birthday(Object value, LocalDate today) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(BIRTHDAY);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    LocalDate date;
    try {
      date = LocalDate.parse(trimmed);
    } catch (DateTimeException ex) {
      throw new Invalid(BIRTHDAY);
    }
    if (date.isBefore(FIRST) || date.isAfter(today)) {
      throw new Invalid(BIRTHDAY);
    }
    return date;
  }

  private static String choice(Object value, Set<String> allowed, boolean upper, String message) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    String stored = upper ? trimmed.toUpperCase(Locale.ROOT) : trimmed.toLowerCase(Locale.ROOT);
    if (!allowed.contains(stored)) {
      throw new Invalid(message);
    }
    return stored;
  }

  private static List<String> allergies(Object value) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(ALLERGY);
    }
    LinkedHashSet<String> chosen = new LinkedHashSet<>();
    for (Object item : raw) {
      if (!(item instanceof String text) || !ALLERGIES.contains(text)) {
        throw new Invalid(ALLERGY);
      }
      chosen.add(text);
    }
    if (chosen.contains("none") && chosen.size() > 1) {
      throw new Invalid(ALLERGY_NONE);
    }
    return List.copyOf(chosen);
  }

  private static String emergencyPhone(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(EMERGENCY_PHONE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    String normalized = PhoneNumbers.normalize(trimmed);
    if (normalized == null) {
      throw new Invalid(EMERGENCY_PHONE);
    }
    return normalized;
  }

  private static String optional(Object value, int max, String tooLong) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(tooLong);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > max) {
      throw new Invalid(tooLong);
    }
    return trimmed;
  }

  private static String required(Object value, int max, String missing, String tooLong) {
    if (!(value instanceof String raw)) {
      throw new Invalid(missing);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(missing);
    }
    if (trimmed.length() > max) {
      throw new Invalid(tooLong);
    }
    return trimmed;
  }

  private static String mobile(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(PARTNER_PHONE);
    }
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw new Invalid(PARTNER_PHONE);
    }
    return normalized;
  }

  private static Map<String, Object> map(Object value) {
    if (!(value instanceof Map<?, ?> raw)) {
      throw new Invalid(PRIVACY);
    }
    java.util.LinkedHashMap<String, Object> copy = new java.util.LinkedHashMap<>();
    for (Map.Entry<?, ?> entry : raw.entrySet()) {
      if (!(entry.getKey() instanceof String key)) {
        throw new Invalid(PRIVACY);
      }
      copy.put(key, entry.getValue());
    }
    return copy;
  }

  private static boolean flag(Map<String, Object> body, String key) {
    Object value = body.get(key);
    if (!body.containsKey(key) || !(value instanceof Boolean bit)) {
      throw new Invalid(PRIVACY);
    }
    return bit;
  }
}
