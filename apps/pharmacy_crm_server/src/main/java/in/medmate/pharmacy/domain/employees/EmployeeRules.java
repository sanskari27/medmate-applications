package in.medmate.pharmacy.domain.employees;

import in.medmate.pharmacy.shared.text.Csv;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class EmployeeRules {

  public static final int MAX_BYTES = 2 * 1024 * 1024;
  private static final int EMAIL_MAX = 160;

  public static final String READ = "employees:read";
  public static final String CREATE = "employees:create";
  public static final String UPDATE = "employees:update";
  public static final String DELETE = "employees:delete";

  public static final String CANNOT_READ = "Employees cannot be read";
  public static final String CANNOT_CREATE = "Employees cannot be created";
  public static final String CANNOT_UPDATE = "Employees cannot be updated";
  public static final String CANNOT_SET_INACTIVE = "Employees cannot be set inactive";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String MISSING = "Employee was not found";
  public static final String DOCUMENT_MISSING = "Document was not found";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String PHONE_REQUIRED = "Phone is required";
  public static final String PHONE_INVALID = "Phone is invalid";
  public static final String EMERGENCY_PHONE_INVALID = "Emergency phone is invalid";
  public static final String POSITION = "Position is not recognised";
  public static final String EMPLOYMENT = "Employment type is not recognised";
  public static final String STATUS = "Status is not recognised";
  public static final String SALARY = "Salary must be zero or more";
  public static final String BLOOD = "Blood group is not recognised";
  public static final String DATE = "Date is invalid";
  public static final String IFSC_INVALID = "Invalid IFSC";
  public static final String EMAIL_INVALID = "Email is invalid";
  public static final String PAN_INVALID = "PAN is invalid";
  public static final String AADHAAR_INVALID = "Aadhaar is invalid";
  public static final String VALUE_INVALID = "Value is invalid";
  public static final String FILE_TYPE = "File type is not allowed";
  public static final String FILE_LARGE = "File is too large";
  public static final String DOCUMENT_TYPE = "Document type is not recognised";
  public static final String EACH_TYPE = "Each document needs a type";
  public static final String NOT_OBJECT = "Employee update must be a JSON object";

  static final Set<String> POSITIONS =
      Set.of(
          "Owner",
          "Manager",
          "Pharmacist",
          "Cashier",
          "Delivery Executive",
          "Store Helper",
          "Accountant",
          "Housekeeping");
  static final Set<String> EMPLOYMENTS = Set.of("Full-time", "Part-time", "Contract");
  static final Set<String> STATUSES = Set.of("active", "inactive");
  static final Set<String> BLOOD_GROUPS =
      Set.of("A+", "A\u2212", "B+", "B\u2212", "AB+", "AB\u2212", "O+", "O\u2212");
  static final Set<String> LABELS =
      Set.of(
          "Aadhaar card",
          "PAN card",
          "Pharmacist licence",
          "Appointment letter",
          "Educational certificate",
          "Experience letter",
          "Bank passbook",
          "Address proof",
          "Photograph",
          "Other");
  private static final Set<String> FIELDS =
      Set.of(
          "name",
          "phone",
          "position",
          "department",
          "email",
          "address",
          "dob",
          "joinedOn",
          "employment",
          "salary",
          "status",
          "pan",
          "aadhaar",
          "bankName",
          "accountName",
          "accountNumber",
          "ifsc",
          "upi",
          "emergencyName",
          "emergencyPhone",
          "note",
          "bloodGroup");
  private static final List<String> PLAIN =
      List.of(
          "department",
          "address",
          "bankName",
          "accountName",
          "accountNumber",
          "upi",
          "emergencyName",
          "note");

  private static final Pattern PHONE = Pattern.compile("^[6-9][0-9]{9}$");
  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern PAN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
  private static final Pattern AADHAAR = Pattern.compile("^[2-9][0-9]{11}$");
  private static final Pattern IFSC = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");

  EmployeeRules() {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Patch(Map<String, Object> values) {
    public Patch {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public boolean has(String key) {
      return values.containsKey(key);
    }

    public boolean isEmpty() {
      return values.isEmpty();
    }

    public String text(String key) {
      return (String) values.get(key);
    }

    public int salary() {
      return (Integer) values.get("salary");
    }

    public LocalDate date(String key) {
      return (LocalDate) values.get(key);
    }
  }

  public record Intent(boolean fields, boolean inactive, boolean files) {}

  public record Upload(String fileName, byte[] body) {}

  public record PreparedFile(String fileName, String contentType, byte[] body) {}

  public record PreparedDocument(String label, PreparedFile file) {}

  public record Checked(PreparedFile photo, List<PreparedDocument> documents) {}

  private static final class Draft {
    private final Map<String, Object> values = new LinkedHashMap<>();

    void set(String key, Object value) {
      values.put(key, value);
    }

    Patch build() {
      return new Patch(values);
    }
  }

  @FunctionalInterface
  private interface Normalizer {
    String apply(String trimmed);
  }

  public static String nextCode(List<String> codes) {
    int max = 0;
    if (codes != null) {
      for (String code : codes) {
        int value = sequence(code);
        if (value != Integer.MAX_VALUE && value > max) {
          max = value;
        }
      }
    }
    int next = max + 1;
    if (next < 1000) {
      return "EMP-%03d".formatted(next);
    }
    return "EMP-" + next;
  }

  public static int sequence(String code) {
    if (code != null && code.startsWith("EMP-")) {
      try {
        return Integer.parseInt(code.substring(4));
      } catch (NumberFormatException exception) {
        return Integer.MAX_VALUE;
      }
    }
    return Integer.MAX_VALUE;
  }

  public static Intent intent(
      Map<String, Object> body, boolean photo, boolean documents, boolean removePhoto) {
    boolean fields = false;
    boolean inactive = false;
    if (body != null) {
      for (Map.Entry<String, Object> entry : body.entrySet()) {
        if (!FIELDS.contains(entry.getKey()) || entry.getValue() == null) {
          continue;
        }
        if ("status".equals(entry.getKey()) && inactive(entry.getValue())) {
          inactive = true;
        } else {
          fields = true;
        }
      }
    }
    return new Intent(fields, inactive, photo || documents || removePhoto);
  }

  public static Patch create(Map<String, Object> body) {
    Draft draft = new Draft();
    name(draft, body, true);
    phone(draft, body, true);
    position(draft, body, true);
    catalog(draft, body, "employment", EMPLOYMENTS, "Full-time", EMPLOYMENT);
    catalog(draft, body, "status", STATUSES, "active", STATUS);
    salary(draft, body, true);
    plain(draft, body);
    shaped(draft, body);
    dates(draft, body);
    return draft.build();
  }

  public static Patch update(Map<String, Object> body) {
    Draft draft = new Draft();
    name(draft, body, false);
    phone(draft, body, false);
    position(draft, body, false);
    catalog(draft, body, "employment", EMPLOYMENTS, null, EMPLOYMENT);
    catalog(draft, body, "status", STATUSES, null, STATUS);
    salary(draft, body, false);
    plain(draft, body);
    shaped(draft, body);
    dates(draft, body);
    return draft.build();
  }

  public static Checked files(Upload photo, List<Upload> documents, List<String> labels) {
    List<Upload> files = documents == null ? List.of() : documents;
    List<String> types = labels == null ? List.of() : labels;
    if (files.size() != types.size()) {
      throw new Invalid(EACH_TYPE);
    }
    PreparedFile preparedPhoto = photo == null ? null : prepare(photo, true);
    List<PreparedDocument> prepared = new ArrayList<>();
    for (int index = 0; index < files.size(); index++) {
      prepared.add(new PreparedDocument(label(types.get(index)), prepare(files.get(index), false)));
    }
    return new Checked(preparedPhoto, List.copyOf(prepared));
  }

  private static boolean inactive(Object value) {
    return value instanceof String raw && "inactive".equals(raw.trim());
  }

  private static boolean contains(Map<String, Object> body, String key) {
    return body != null && body.containsKey(key) && body.get(key) != null;
  }

  private static void name(Draft draft, Map<String, Object> body, boolean creating) {
    if (!contains(body, "name")) {
      if (creating) {
        throw new Invalid(NAME_REQUIRED);
      }
      return;
    }
    if (!(body.get("name") instanceof String raw) || raw.trim().isEmpty()) {
      throw new Invalid(NAME_REQUIRED);
    }
    draft.set("name", raw.trim());
  }

  private static void phone(Draft draft, Map<String, Object> body, boolean creating) {
    if (!contains(body, "phone")) {
      if (creating) {
        throw new Invalid(PHONE_REQUIRED);
      }
      return;
    }
    if (!(body.get("phone") instanceof String raw)) {
      throw new Invalid(PHONE_INVALID);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(PHONE_REQUIRED);
    }
    if (!PHONE.matcher(trimmed).matches()) {
      throw new Invalid(PHONE_INVALID);
    }
    draft.set("phone", trimmed);
  }

  private static void position(Draft draft, Map<String, Object> body, boolean creating) {
    if (!contains(body, "position")) {
      if (creating) {
        throw new Invalid(POSITION);
      }
      return;
    }
    if (!(body.get("position") instanceof String raw) || !POSITIONS.contains(raw.trim())) {
      throw new Invalid(POSITION);
    }
    draft.set("position", raw.trim());
  }

  private static void catalog(
      Draft draft,
      Map<String, Object> body,
      String key,
      Set<String> allowed,
      String fallback,
      String error) {
    if (!contains(body, key)) {
      if (fallback != null) {
        draft.set(key, fallback);
      }
      return;
    }
    if (!(body.get(key) instanceof String raw) || !allowed.contains(raw.trim())) {
      throw new Invalid(error);
    }
    draft.set(key, raw.trim());
  }

  private static void salary(Draft draft, Map<String, Object> body, boolean creating) {
    if (!contains(body, "salary")) {
      if (creating) {
        draft.set("salary", 0);
      }
      return;
    }
    draft.set("salary", number(body.get("salary")));
  }

  private static int number(Object value) {
    long wide;
    if (value instanceof Integer integer) {
      wide = integer;
    } else if (value instanceof Long integer) {
      wide = integer;
    } else {
      throw new Invalid(SALARY);
    }
    if (wide < 0 || wide > Integer.MAX_VALUE) {
      throw new Invalid(SALARY);
    }
    return (int) wide;
  }

  private static void plain(Draft draft, Map<String, Object> body) {
    for (String key : PLAIN) {
      if (!contains(body, key)) {
        continue;
      }
      draft.set(key, plainValue(body.get(key)));
    }
  }

  private static String plainValue(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(VALUE_INVALID);
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static void shaped(Draft draft, Map<String, Object> body) {
    optional(draft, body, "email", EMAIL_INVALID, EmployeeRules::email);
    optional(draft, body, "pan", PAN_INVALID, EmployeeRules::pan);
    optional(draft, body, "aadhaar", AADHAAR_INVALID, EmployeeRules::aadhaar);
    optional(draft, body, "ifsc", IFSC_INVALID, EmployeeRules::ifsc);
    optional(draft, body, "bloodGroup", BLOOD, EmployeeRules::blood);
    optional(draft, body, "emergencyPhone", EMERGENCY_PHONE_INVALID, EmployeeRules::emergencyPhone);
  }

  private static void optional(
      Draft draft, Map<String, Object> body, String key, String invalid, Normalizer normalizer) {
    if (!contains(body, key)) {
      return;
    }
    if (!(body.get(key) instanceof String raw)) {
      throw new Invalid(invalid);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      draft.set(key, null);
      return;
    }
    draft.set(key, normalizer.apply(trimmed));
  }

  private static String email(String trimmed) {
    if (trimmed.length() > EMAIL_MAX || !EMAIL.matcher(trimmed).matches()) {
      throw new Invalid(EMAIL_INVALID);
    }
    return trimmed;
  }

  private static String pan(String trimmed) {
    String upper = trimmed.toUpperCase(Locale.ROOT);
    if (!PAN.matcher(upper).matches()) {
      throw new Invalid(PAN_INVALID);
    }
    return upper;
  }

  private static String aadhaar(String trimmed) {
    if (!AADHAAR.matcher(trimmed).matches()) {
      throw new Invalid(AADHAAR_INVALID);
    }
    return trimmed;
  }

  private static String ifsc(String trimmed) {
    String upper = trimmed.toUpperCase(Locale.ROOT);
    if (!IFSC.matcher(upper).matches()) {
      throw new Invalid(IFSC_INVALID);
    }
    return upper;
  }

  private static String blood(String trimmed) {
    if (!BLOOD_GROUPS.contains(trimmed)) {
      throw new Invalid(BLOOD);
    }
    return trimmed;
  }

  private static String emergencyPhone(String trimmed) {
    if (!PHONE.matcher(trimmed).matches()) {
      throw new Invalid(EMERGENCY_PHONE_INVALID);
    }
    return trimmed;
  }

  private static void dates(Draft draft, Map<String, Object> body) {
    date(draft, body, "dob");
    date(draft, body, "joinedOn");
  }

  private static void date(Draft draft, Map<String, Object> body, String key) {
    if (!contains(body, key)) {
      return;
    }
    if (!(body.get(key) instanceof String raw)) {
      throw new Invalid(DATE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      draft.set(key, null);
      return;
    }
    try {
      draft.set(key, LocalDate.parse(trimmed));
    } catch (DateTimeParseException exception) {
      throw new Invalid(DATE);
    }
  }

  private static PreparedFile prepare(Upload upload, boolean imageOnly) {
    String type = sniffed(upload.body(), !imageOnly);
    return new PreparedFile(
        fileName(upload.fileName(), imageOnly ? "photo" : "document"), type, upload.body());
  }

  private static String sniffed(byte[] body, boolean allowPdf) {
    if (body == null || body.length == 0) {
      throw new Invalid(FILE_TYPE);
    }
    if (body.length > MAX_BYTES) {
      throw new Invalid(FILE_LARGE);
    }
    if (jpeg(body)) {
      return "image/jpeg";
    }
    if (png(body)) {
      return "image/png";
    }
    if (webp(body)) {
      return "image/webp";
    }
    if (allowPdf && pdf(body)) {
      return "application/pdf";
    }
    throw new Invalid(FILE_TYPE);
  }

  private static String label(String raw) {
    if (raw == null || !LABELS.contains(raw.trim())) {
      throw new Invalid(DOCUMENT_TYPE);
    }
    return raw.trim();
  }

  private static String fileName(String raw, String fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    return raw.trim();
  }

  private static boolean jpeg(byte[] body) {
    return body.length >= 3
        && (body[0] & 0xff) == 0xff
        && (body[1] & 0xff) == 0xd8
        && (body[2] & 0xff) == 0xff;
  }

  private static boolean png(byte[] body) {
    return body.length >= 8
        && (body[0] & 0xff) == 0x89
        && body[1] == 0x50
        && body[2] == 0x4e
        && body[3] == 0x47
        && body[4] == 0x0d
        && body[5] == 0x0a
        && body[6] == 0x1a
        && body[7] == 0x0a;
  }

  private static boolean webp(byte[] body) {
    return body.length >= 12
        && body[0] == 'R'
        && body[1] == 'I'
        && body[2] == 'F'
        && body[3] == 'F'
        && body[8] == 'W'
        && body[9] == 'E'
        && body[10] == 'B'
        && body[11] == 'P';
  }

  private static boolean pdf(byte[] body) {
    return body.length >= 4 && body[0] == '%' && body[1] == 'P' && body[2] == 'D' && body[3] == 'F';
  }

  public record EmployeeCsvRow(
      String code,
      String name,
      String position,
      String department,
      String employment,
      String status,
      String phone,
      String email,
      String dob,
      String joinedOn,
      int salary,
      String pan,
      String aadhaar,
      String bankName,
      String accountName,
      String accountNumber,
      String ifsc,
      String upi,
      String emergency,
      String address) {}

  public static String csv(List<EmployeeCsvRow> rows) {
    StringBuilder out =
        new StringBuilder(
            "Code,Name,Position,Department,Employment,Status,Phone,Email,DOB,Joined,Monthly salary,PAN,Aadhaar,Bank,Account name,Account no,IFSC,UPI,Emergency contact,Address\n");
    for (EmployeeCsvRow row : rows) {
      out.append(cell(row.code()))
          .append(',')
          .append(cell(row.name()))
          .append(',')
          .append(cell(row.position()))
          .append(',')
          .append(cell(row.department()))
          .append(',')
          .append(cell(row.employment()))
          .append(',')
          .append(cell(row.status()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.email()))
          .append(',')
          .append(cell(row.dob()))
          .append(',')
          .append(cell(row.joinedOn()))
          .append(',')
          .append(row.salary())
          .append(',')
          .append(cell(row.pan()))
          .append(',')
          .append(cell(row.aadhaar()))
          .append(',')
          .append(cell(row.bankName()))
          .append(',')
          .append(cell(row.accountName()))
          .append(',')
          .append(cell(row.accountNumber()))
          .append(',')
          .append(cell(row.ifsc()))
          .append(',')
          .append(cell(row.upi()))
          .append(',')
          .append(cell(row.emergency()))
          .append(',')
          .append(cell(row.address()))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
