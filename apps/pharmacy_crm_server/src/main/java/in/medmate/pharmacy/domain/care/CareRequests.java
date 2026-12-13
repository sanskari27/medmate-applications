package in.medmate.pharmacy.domain.care;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CareRequests {

  public static final String MEMBER = "Family member details are required";
  public static final String RELATION = "Choose a family relation";
  public static final String SELF = "The account holder stays on the schedule";
  public static final String NAME = "Name is required";
  public static final String NAME_LONG = "Name must be 80 characters or fewer";
  public static final String AGE = "Age must be between 0 and 120";
  public static final String BIRTHDAY = "Birthday is not valid";
  public static final String BOTH = "Give an age or a birthday, not both";
  public static final String EITHER = "Age or birthday is required";
  public static final String CONDITION = "Choose a condition from the list";
  public static final String ALLERGY = "Choose an allergy from the list";
  public static final String MOBILE = "Mobile number must be an Indian mobile";
  public static final String CONSENT = "Add this person only with their permission";
  public static final String MEDICINE = "Medicine details are required";
  public static final String WHO = "Choose who this medicine is for";
  public static final String MEDICINE_NAME = "Medicine name is required";
  public static final String MEDICINE_LONG = "Medicine name must be 120 characters or fewer";
  public static final String DOSE = "Choose a dose";
  public static final String FOOD = "Choose when the dose is taken";
  public static final String DAYS = "Choose at least one day";
  public static final String START = "Start date is required";
  public static final String START_BAD = "Start date is not valid";
  public static final String END_BAD = "End date is not valid";
  public static final String END_BEFORE = "End date is before the start";
  public static final String STOCK = "Stock cannot be negative";
  public static final String NOTE = "Note must be 120 characters or fewer";
  public static final String TIME = "Add a time";
  public static final String TIMES = "A medicine can have at most 6 times";
  public static final String PRESCRIPTION = "Prescription details are required";
  public static final String SOURCE = "Source is required";
  public static final String SOURCE_LONG = "Source must be 80 characters or fewer";
  public static final String ISSUED = "Issued date is required";
  public static final String ISSUED_BAD = "Issued date is not valid";
  public static final String LINE = "Add a medicine";
  public static final String LABEL = "Dose label is required";
  public static final String LABEL_LONG = "Dose label must be 80 characters or fewer";
  public static final String SCHEDULE = "Choose at least one medicine";
  public static final String SCHEDULE_WHO = "Choose who these medicines are for";
  public static final String COURSE = "Days must be between 1 and 365";
  public static final String BOARD_WHO = "Choose who this schedule is for";

  private static final ObjectMapper JSON =
      new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
  private static final BigDecimal MAX = new BigDecimal("1000");
  private static final Pattern WEEK = Pattern.compile("^[01]{7}$");
  private static final Pattern CLOCK = Pattern.compile("^([01][0-9]|2[0-3]):[0-5][0-9]$");
  private static final Set<String> RELATIONS =
      Set.of(
          "mother",
          "father",
          "spouse",
          "son",
          "daughter",
          "brother",
          "sister",
          "grandmother",
          "grandfather",
          "other");
  private static final Set<String> CONDITIONS =
      Set.of("diabetes", "high_bp", "thyroid", "asthma", "heart", "cholesterol", "arthritis");
  private static final Set<String> ALLERGIES =
      Set.of("penicillin", "sulfa", "aspirin", "painkillers");
  private static final Set<String> UNITS = Set.of("tablet", "capsule", "ml");
  private static final Set<String> FOODS = Set.of("before", "after", "any");

  CareRequests() {}

  public static MemberDraft member(JsonNode body, LocalDate today) {
    Map<String, Object> fields = object(body, MEMBER);
    return member(fields, null, false, today);
  }

  public static MemberDraft member(JsonNode body, MemberDraft current, LocalDate today) {
    Map<String, Object> fields = object(body, MEMBER);
    return member(fields, current, "self".equals(current.relation()), today);
  }

  public static MedicineDraft medicine(JsonNode body, LocalDate today) {
    return medicine(object(body, MEDICINE), null, today);
  }

  public static MedicineDraft medicine(JsonNode body, MedicineDraft current, LocalDate today) {
    return medicine(object(body, MEDICINE), current, today);
  }

  public static PrescriptionDraft prescription(JsonNode body) {
    Map<String, Object> fields = object(body, PRESCRIPTION);
    List<LineDraft> lines = lines(fields.get("lines"));
    if (lines.isEmpty()) {
      throw new Invalid(LINE);
    }
    return new PrescriptionDraft(
        text(fields.get("source"), 80, SOURCE, SOURCE_LONG),
        date(fields.get("issuedOn"), ISSUED, ISSUED_BAD, null),
        lines);
  }

  public static ScheduleDraft schedule(JsonNode body) {
    Map<String, Object> fields = object(body, SCHEDULE);
    List<ScheduleLine> parsed = scheduleLines(fields.get("lines"));
    return new ScheduleDraft(id(fields.get("memberId"), SCHEDULE_WHO), parsed);
  }

  public static UUID memberFilter(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new Invalid(BOARD_WHO);
    }
  }

  public static List<String> split(String stored) {
    if (stored == null || stored.isBlank()) {
      return List.of();
    }
    return List.of(stored.split(",", -1));
  }

  public static String join(List<String> values) {
    return String.join(",", values);
  }

  private static MemberDraft member(
      Map<String, Object> fields, MemberDraft current, boolean self, LocalDate today) {
    String relation = relation(fields, current, self);
    String name =
        fields.containsKey("displayName") || current == null
            ? text(fields.get("displayName"), 80, NAME, NAME_LONG)
            : current.displayName();
    Integer age = current == null ? null : current.ageYears();
    LocalDate birthday = current == null ? null : current.birthday();
    if (self) {
      age = null;
      birthday = null;
    } else if (fields.containsKey("ageYears") || fields.containsKey("birthday")) {
      age = fields.containsKey("ageYears") ? age(fields.get("ageYears")) : null;
      birthday =
          fields.containsKey("birthday") && fields.get("birthday") != null
              ? date(fields.get("birthday"), BIRTHDAY, BIRTHDAY, today)
              : null;
      if (age != null && birthday != null) {
        throw new Invalid(BOTH);
      }
      if (age == null && birthday == null) {
        throw new Invalid(EITHER);
      }
    } else if (current == null) {
      throw new Invalid(EITHER);
    }
    List<String> conditions =
        fields.containsKey("conditions") || current == null
            ? tags(fields.get("conditions"), CONDITIONS, CONDITION)
            : current.conditions();
    List<String> allergies =
        fields.containsKey("allergies") || current == null
            ? tags(fields.get("allergies"), ALLERGIES, ALLERGY)
            : current.allergies();
    String mobile =
        fields.containsKey("mobile") || current == null
            ? mobile(fields.get("mobile"))
            : current.mobile();
    boolean consent = self ? true : consent(fields, current);
    return new MemberDraft(name, relation, age, birthday, conditions, allergies, mobile, consent);
  }

  private static String relation(Map<String, Object> fields, MemberDraft current, boolean self) {
    if (!fields.containsKey("relation") && current != null) {
      return current.relation();
    }
    if (!(fields.get("relation") instanceof String raw) || !RELATIONS.contains(raw)) {
      throw new Invalid(current == null ? RELATION : SELF);
    }
    if (self) {
      throw new Invalid(SELF);
    }
    return raw;
  }

  private static boolean consent(Map<String, Object> fields, MemberDraft current) {
    if (!fields.containsKey("consent") && current != null) {
      return current.consent();
    }
    if (!Boolean.TRUE.equals(fields.get("consent"))) {
      throw new Invalid(CONSENT);
    }
    return true;
  }

  private static MedicineDraft medicine(
      Map<String, Object> fields, MedicineDraft current, LocalDate today) {
    boolean create = current == null;
    UUID memberId =
        fields.containsKey("memberId") || create
            ? id(fields.get("memberId"), WHO)
            : current.memberId();
    boolean checkProduct = fields.containsKey("productId") || create;
    String productId = checkProduct ? blank(fields.get("productId")) : current.productId();
    String name =
        fields.containsKey("name") || create
            ? text(fields.get("name"), 120, MEDICINE_NAME, MEDICINE_LONG)
            : current.name();
    BigDecimal dose =
        fields.containsKey("doseAmount") || create
            ? quantity(fields.get("doseAmount"), true, DOSE)
            : current.doseAmount();
    String unit =
        fields.containsKey("doseUnit") || create
            ? choice(fields.get("doseUnit"), UNITS, DOSE)
            : current.doseUnit();
    String food =
        fields.containsKey("food") || create
            ? choice(fields.get("food"), FOODS, FOOD)
            : current.food();
    String weekdays =
        fields.containsKey("weekdays") || create
            ? weekdays(fields.get("weekdays"))
            : current.weekdays();
    LocalDate starts =
        fields.containsKey("startsOn") || create
            ? date(fields.get("startsOn"), START, START_BAD, null)
            : current.startsOn();
    LocalDate ends =
        fields.containsKey("endsOn") || create
            ? optionalDate(fields.get("endsOn"))
            : current.endsOn();
    if (ends != null && ends.isBefore(starts)) {
      throw new Invalid(END_BEFORE);
    }
    BigDecimal stock =
        fields.containsKey("stockUnits") || create
            ? quantity(fields.get("stockUnits"), false, STOCK)
            : current.stockUnits();
    boolean reminders =
        fields.containsKey("reminders") || create
            ? reminders(fields.get("reminders"), create)
            : current.reminders();
    String note = fields.containsKey("note") || create ? note(fields.get("note")) : current.note();
    List<LocalTime> times =
        fields.containsKey("times") || create ? times(fields.get("times")) : current.times();
    return new MedicineDraft(
        memberId,
        productId,
        checkProduct && productId != null,
        name,
        dose,
        unit,
        food,
        weekdays,
        starts,
        ends,
        stock,
        reminders,
        note,
        times);
  }

  private static List<LineDraft> lines(Object value) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(LINE);
    }
    List<LineDraft> lines = new ArrayList<>();
    for (Object item : raw) {
      if (!(item instanceof Map<?, ?> map)) {
        throw new Invalid(LINE);
      }
      lines.add(
          new LineDraft(
              blank(map.get("productId")),
              text(map.get("name"), 120, MEDICINE_NAME, MEDICINE_LONG),
              text(map.get("doseLabel"), 80, LABEL, LABEL_LONG)));
    }
    return lines;
  }

  private static List<ScheduleLine> scheduleLines(Object value) {
    if (!(value instanceof List<?> raw) || raw.isEmpty()) {
      throw new Invalid(SCHEDULE);
    }
    List<ScheduleLine> lines = new ArrayList<>();
    for (Object item : raw) {
      if (!(item instanceof Map<?, ?> map)) {
        throw new Invalid(SCHEDULE);
      }
      int days = days(map.get("days"));
      lines.add(
          new ScheduleLine(
              id(map.get("lineId"), SCHEDULE),
              quantity(map.get("doseAmount"), true, DOSE),
              choice(map.get("doseUnit"), UNITS, DOSE),
              choice(map.get("food"), FOODS, FOOD),
              weekdays(map.get("weekdays")),
              days,
              quantity(map.get("stockUnits"), false, STOCK),
              times(map.get("times"))));
    }
    return lines;
  }

  private static Map<String, Object> object(JsonNode body, String message) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw new Invalid(message);
    }
    return JSON.convertValue(body, MAP);
  }

  private static String text(Object value, int max, String missing, String tooLong) {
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

  private static Integer age(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof Number number)) {
      throw new Invalid(AGE);
    }
    BigDecimal decimal = new BigDecimal(number.toString());
    int years;
    try {
      years = decimal.intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(AGE);
    }
    if (years < 0 || years > 120) {
      throw new Invalid(AGE);
    }
    return years;
  }

  private static LocalDate date(Object value, String missing, String invalid, LocalDate today) {
    if (value == null) {
      throw new Invalid(missing);
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    try {
      LocalDate day = LocalDate.parse(raw.trim());
      if (today != null && day.isAfter(today)) {
        throw new Invalid(invalid);
      }
      return day;
    } catch (DateTimeParseException ex) {
      throw new Invalid(invalid);
    }
  }

  private static LocalDate optionalDate(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof String raw && raw.isBlank()) {
      return null;
    }
    return date(value, END_BAD, END_BAD, null);
  }

  private static String blank(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid("Medicine was not found in the catalogue");
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String choice(Object value, Set<String> allowed, String message) {
    if (!(value instanceof String raw) || !allowed.contains(raw)) {
      throw new Invalid(message);
    }
    return raw;
  }

  private static String weekdays(Object value) {
    if (!(value instanceof String raw) || !WEEK.matcher(raw).matches() || "0000000".equals(raw)) {
      throw new Invalid(DAYS);
    }
    return raw;
  }

  private static BigDecimal quantity(Object value, boolean dose, String message) {
    BigDecimal number = decimal(value);
    if (number == null) {
      throw new Invalid(message);
    }
    BigDecimal stripped = number.stripTrailingZeros();
    if (stripped.scale() < 0) {
      stripped = stripped.setScale(0);
    }
    if (stripped.scale() > 2) {
      throw new Invalid(message);
    }
    boolean below = dose ? stripped.signum() <= 0 : stripped.signum() < 0;
    if (below || stripped.compareTo(MAX) > 0) {
      throw new Invalid(message);
    }
    return stripped;
  }

  private static BigDecimal decimal(Object value) {
    if (value instanceof BigDecimal number) {
      return number;
    }
    if (value instanceof Integer number) {
      return new BigDecimal(number.toString());
    }
    if (value instanceof String raw) {
      try {
        return new BigDecimal(raw.trim());
      } catch (NumberFormatException ex) {
        return null;
      }
    }
    return null;
  }

  private static boolean reminders(Object value, boolean create) {
    if (value == null) {
      return create;
    }
    if (!(value instanceof Boolean bit)) {
      throw new Invalid(MEDICINE);
    }
    return bit;
  }

  private static String note(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(NOTE);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 120) {
      throw new Invalid(NOTE);
    }
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static List<LocalTime> times(Object value) {
    if (!(value instanceof List<?> raw) || raw.isEmpty()) {
      throw new Invalid(TIME);
    }
    LinkedHashSet<String> clock = new LinkedHashSet<>();
    for (Object item : raw) {
      if (!(item instanceof String text) || !CLOCK.matcher(text).matches()) {
        throw new Invalid(TIME);
      }
      clock.add(text);
    }
    if (clock.size() > 6) {
      throw new Invalid(TIMES);
    }
    List<LocalTime> times = new ArrayList<>();
    for (String text : clock) {
      times.add(LocalTime.parse(text));
    }
    times.sort(LocalTime::compareTo);
    return List.copyOf(times);
  }

  private static int days(Object value) {
    if (!(value instanceof Number number)) {
      throw new Invalid(COURSE);
    }
    int days;
    try {
      days = new BigDecimal(number.toString()).intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(COURSE);
    }
    if (days < 1 || days > 365) {
      throw new Invalid(COURSE);
    }
    return days;
  }

  private static UUID id(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new Invalid(message);
    }
  }

  private static String mobile(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(MOBILE);
    }
    if (raw.isBlank()) {
      return null;
    }
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw new Invalid(MOBILE);
    }
    return normalized;
  }

  private static List<String> tags(Object value, Set<String> allowed, String message) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(message);
    }
    LinkedHashSet<String> tags = new LinkedHashSet<>();
    for (Object item : raw) {
      if (!(item instanceof String text) || !allowed.contains(text)) {
        throw new Invalid(message);
      }
      tags.add(text);
    }
    return List.copyOf(tags);
  }

  public record MemberDraft(
      String displayName,
      String relation,
      Integer ageYears,
      LocalDate birthday,
      List<String> conditions,
      List<String> allergies,
      String mobile,
      boolean consent) {}

  public record MedicineDraft(
      UUID memberId,
      String productId,
      boolean checkProduct,
      String name,
      BigDecimal doseAmount,
      String doseUnit,
      String food,
      String weekdays,
      LocalDate startsOn,
      LocalDate endsOn,
      BigDecimal stockUnits,
      boolean reminders,
      String note,
      List<LocalTime> times) {}

  public record LineDraft(String productId, String name, String doseLabel) {}

  public record PrescriptionDraft(String source, LocalDate issuedOn, List<LineDraft> lines) {}

  public record ScheduleLine(
      UUID lineId,
      BigDecimal doseAmount,
      String doseUnit,
      String food,
      String weekdays,
      int days,
      BigDecimal stockUnits,
      List<LocalTime> times) {}

  public record ScheduleDraft(UUID memberId, List<ScheduleLine> lines) {}
}
