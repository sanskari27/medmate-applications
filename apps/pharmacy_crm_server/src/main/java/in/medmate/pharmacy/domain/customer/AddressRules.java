package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class AddressRules {

  public static final int MAX = 10;
  public static final String DETAILS = "Address details are required";
  public static final String CAP = "You can save up to 10 addresses";
  public static final String NOT_FOUND = "Address was not found";
  public static final String LABEL = "Save as Home, Work, or Other";
  public static final String LINE1_REQUIRED = "Flat, house or building is required";
  public static final String LINE1_LONG = "Flat, house or building is too long";
  public static final String LINE2_REQUIRED = "Area and street is required";
  public static final String LINE2_LONG = "Area and street is too long";
  public static final String LANDMARK_LONG = "Landmark is too long";
  public static final String CITY_REQUIRED = "City is required";
  public static final String CITY_LONG = "City is too long";
  public static final String PINCODE = "We deliver across Bengaluru (pincodes starting 560)";
  public static final String PIN_REQUIRED = "Pin the delivery spot on the map";
  public static final String BOTH = "A pin needs both latitude and longitude";
  public static final String LATITUDE = "Latitude is out of range";
  public static final String LONGITUDE = "Longitude is out of range";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String NAME_LONG = "Name is too long";
  public static final String PHONE = "Enter an Indian mobile number";
  public static final String FLAG = "Flag is not recognised";
  public static final String NOTE = "Rider note is too long";

  private static final Set<String> LABELS = Set.of("home", "work", "other");
  private static final Pattern PIN = Pattern.compile("^560[0-9]{3}$");

  AddressRules() {}

  public record Mark(UUID id, boolean selected) {}

  public record Draft(
      String label,
      String line1,
      String line2,
      String landmark,
      String city,
      String pincode,
      double latitude,
      double longitude,
      String receiverName,
      String receiverPhone,
      boolean callOnArrival,
      boolean leaveWithSecurity,
      boolean dontRingBell,
      boolean liftNotWorking,
      boolean selected,
      String riderNote) {}

  // Leaving Bengaluru is a product decision.
  public static boolean delivers(String pincode) {
    return pincode != null && PIN.matcher(pincode).matches();
  }

  public static String pincode(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(PINCODE);
    }
    String compact = raw.replace(" ", "");
    if (!delivers(compact)) {
      throw new Invalid(PINCODE);
    }
    return compact;
  }

  // Selecting one address clears every other selected row for that account.
  public static List<UUID> unselectOthers(UUID chosen, boolean select, List<Mark> marks) {
    if (!select) {
      return List.of();
    }
    List<UUID> clear = new ArrayList<>();
    for (Mark mark : marks) {
      if (mark.selected() && !mark.id().equals(chosen)) {
        clear.add(mark.id());
      }
    }
    return clear;
  }

  public static Draft prepare(Map<String, Object> body) {
    Double latitude = coordinate(body.get("latitude"), -90, 90, LATITUDE);
    Double longitude = coordinate(body.get("longitude"), -180, 180, LONGITUDE);
    if (latitude == null && longitude == null) {
      throw new Invalid(PIN_REQUIRED);
    }
    if (latitude == null || longitude == null) {
      throw new Invalid(BOTH);
    }
    return new Draft(
        label(body.get("label")),
        required(body.get("line1"), 120, LINE1_REQUIRED, LINE1_LONG),
        required(body.get("line2"), 160, LINE2_REQUIRED, LINE2_LONG),
        optional(body.get("landmark"), 120, LANDMARK_LONG),
        required(body.get("city"), 80, CITY_REQUIRED, CITY_LONG),
        pincode(body.get("pincode")),
        latitude,
        longitude,
        required(body.get("receiverName"), 80, NAME_REQUIRED, NAME_LONG),
        phone(body.get("receiverPhone")),
        flag(body.get("callOnArrival")),
        flag(body.get("leaveWithSecurity")),
        flag(body.get("dontRingBell")),
        flag(body.get("liftNotWorking")),
        flag(body.get("selected")),
        optional(body.get("riderNote"), 140, NOTE));
  }

  public static Draft merge(Draft current, Map<String, Object> body) {
    Map<String, Object> full = new java.util.LinkedHashMap<>();
    full.put("label", current.label());
    full.put("line1", current.line1());
    full.put("line2", current.line2());
    full.put("landmark", current.landmark());
    full.put("city", current.city());
    full.put("pincode", current.pincode());
    full.put("latitude", current.latitude());
    full.put("longitude", current.longitude());
    full.put("receiverName", current.receiverName());
    full.put("receiverPhone", current.receiverPhone());
    full.put("callOnArrival", current.callOnArrival());
    full.put("leaveWithSecurity", current.leaveWithSecurity());
    full.put("dontRingBell", current.dontRingBell());
    full.put("liftNotWorking", current.liftNotWorking());
    full.put("selected", current.selected());
    full.put("riderNote", current.riderNote());
    if (body != null) {
      full.putAll(body);
    }
    return prepare(full);
  }

  private static String label(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(LABEL);
    }
    String stored = raw.trim().toLowerCase(Locale.ROOT);
    if (!LABELS.contains(stored)) {
      throw new Invalid(LABEL);
    }
    return stored;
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

  private static Double coordinate(Object value, double min, double max, String range) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof Number number)) {
      throw new Invalid(range);
    }
    double parsed = number.doubleValue();
    if (!Double.isFinite(parsed) || parsed < min || parsed > max) {
      throw new Invalid(range);
    }
    return parsed;
  }

  private static String phone(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(PHONE);
    }
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw new Invalid(PHONE);
    }
    return normalized;
  }

  private static boolean flag(Object value) {
    if (value == null) {
      return false;
    }
    if (value instanceof Boolean bit) {
      return bit;
    }
    throw new Invalid(FLAG);
  }
}
