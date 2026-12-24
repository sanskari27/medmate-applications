package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class RiderOnboarding {

  public static final String PARTNER = "Partner type is required";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String NAME_LONG = "Name is too long";
  public static final String WHATSAPP_REQUIRED = "WhatsApp number is required";
  public static final String WHATSAPP_INVALID = "WhatsApp number is not valid";
  public static final String EMAIL_REQUIRED = "Email is required";
  public static final String EMAIL_INVALID = "Email is not valid";
  public static final String AADHAAR_REQUIRED = "Aadhaar number is required";
  public static final String AADHAAR_INVALID = "Aadhaar number is not valid";
  public static final String PAN_REQUIRED = "PAN number is required";
  public static final String PAN_INVALID = "PAN number is not valid";
  public static final String DOB_REQUIRED = "Date of birth is required";
  public static final String DOB_INVALID = "Date of birth is not valid";
  public static final String DOB_AGE = "You must be 18 or older";
  public static final String EMERGENCY_REQUIRED = "Emergency contact is required";
  public static final String EMERGENCY_INVALID = "Emergency contact is not valid";
  public static final String REFERRAL = "Referral code is not valid";
  public static final String POLICE = "Police consent is not valid";
  public static final String PAYOUT_CONFIRM = "Payout confirmation is not valid";
  public static final String PAYOUT_KIND = "Payout method is not valid";
  public static final String HOLDER_REQUIRED = "Account holder is required";
  public static final String HOLDER_INVALID = "Account holder is not valid";
  public static final String ACCOUNT_INVALID = "Account number is not valid";
  public static final String IFSC_INVALID = "IFSC is not valid";
  public static final String UPI_INVALID = "UPI ID is not valid";
  public static final String FILE_TYPE = "File type is not allowed";
  public static final String FILE_LARGE = "File is too large";
  public static final String PHOTOS_COUNT = "Photos must be between 1 and 5";
  public static final String PHOTO_LOCATION = "Photo location is not valid";
  public static final String PHOTO_MATCH = "Photos must include matching latitudes and longitudes";
  public static final String AADHAAR_LOCK = "Aadhaar number cannot be changed";
  public static final String PAN_LOCK = "PAN number cannot be changed";
  public static final String LICENCE_LOCK = "Driving licence number cannot be changed";
  public static final String REGISTRATION_LOCK =
      "Registration certificate number cannot be changed";
  public static final String DOCUMENT_LOCK = "Document cannot be changed";
  public static final String PHOTO_LOCK = "Photos cannot be changed";

  private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("dd/MM/uuuu");

  RiderOnboarding() {}

  public record Named(String fileName, byte[] body) {}

  public record Input(
      Map<String, String> text,
      Map<String, Named> documents,
      List<Named> photos,
      List<String> latitudes,
      List<String> longitudes) {}

  public record State(
      String status,
      String partnerType,
      String name,
      String whatsapp,
      String email,
      String aadhaar,
      String pan,
      String licence,
      String registration,
      LocalDate dateOfBirth,
      String emergency,
      String referral,
      boolean policeConsent,
      String payoutKind,
      String holder,
      String accountNumber,
      String ifsc,
      String upi,
      boolean payoutAccepted,
      boolean aadhaarDocument,
      boolean panDocument,
      boolean licenceDocument,
      boolean registrationDocument,
      boolean insuranceDocument,
      int photos) {}

  public record Paper(String slot, String fileName, String contentType, byte[] body) {}

  public record Shot(
      String fileName, String contentType, byte[] body, double latitude, double longitude) {}

  public record Draft(
      String partnerType,
      String name,
      String whatsapp,
      String email,
      String aadhaar,
      String pan,
      String licence,
      String registration,
      LocalDate dateOfBirth,
      String emergency,
      String referral,
      boolean policeConsent,
      String payoutKind,
      String holder,
      String accountNumber,
      String ifsc,
      String upi,
      boolean payoutAccepted,
      String status,
      boolean submitted,
      List<Paper> documents,
      List<Shot> photos) {}

  public static Draft prepare(State state, Input input, LocalDate today) {
    Map<String, String> text = input.text() == null ? Map.of() : input.text();
    Map<String, Named> documents = input.documents() == null ? Map.of() : input.documents();
    String status = state.status() == null ? "incomplete" : state.status();
    lock(state, status, text, documents, input);
    String partner =
        sent(text, "partnerType") == null
            ? state.partnerType()
            : partner(sent(text, "partnerType"));
    String name = sent(text, "name") == null ? state.name() : personName(sent(text, "name"));
    String whatsapp =
        sent(text, "whatsappNumber") == null
            ? state.whatsapp()
            : phone(sent(text, "whatsappNumber"), WHATSAPP_REQUIRED, WHATSAPP_INVALID);
    String email = sent(text, "email") == null ? state.email() : email(sent(text, "email"));
    String aadhaar =
        sent(text, "aadhaarNumber") == null
            ? state.aadhaar()
            : aadhaar(sent(text, "aadhaarNumber"));
    String pan = sent(text, "panNumber") == null ? state.pan() : pan(sent(text, "panNumber"));
    String licence =
        sent(text, "drivingLicenceNumber") == null
            ? state.licence()
            : code(sent(text, "drivingLicenceNumber"), "Driving licence");
    String registration =
        sent(text, "registrationCertificateNumber") == null
            ? state.registration()
            : code(sent(text, "registrationCertificateNumber"), "Registration certificate");
    LocalDate dob =
        sent(text, "dateOfBirth") == null
            ? state.dateOfBirth()
            : birth(sent(text, "dateOfBirth"), today);
    String emergency =
        sent(text, "emergencyPhone") == null
            ? state.emergency()
            : phone(sent(text, "emergencyPhone"), EMERGENCY_REQUIRED, EMERGENCY_INVALID);
    String referral =
        sent(text, "referralCode") == null
            ? state.referral()
            : referral(sent(text, "referralCode"));
    boolean police =
        sent(text, "policeConsent") == null
            ? state.policeConsent()
            : flag(sent(text, "policeConsent"), POLICE);
    Payout payout = payout(state, text);
    boolean accepted =
        sent(text, "payoutAccepted") == null
            ? state.payoutAccepted()
            : flag(sent(text, "payoutAccepted"), PAYOUT_CONFIRM);
    List<Paper> papers = papers(documents);
    List<Shot> shots = photos(input);
    int photoCount = shots == null ? state.photos() : shots.size();
    boolean complete =
        filled(name)
            && filled(email)
            && dob != null
            && filled(emergency)
            && filled(aadhaar)
            && filled(pan)
            && police
            && accepted
            && payout.ready()
            && document(state.aadhaarDocument(), papers, "aadhaar")
            && document(state.panDocument(), papers, "pan")
            && document(state.licenceDocument(), papers, "driving_licence")
            && document(state.registrationDocument(), papers, "registration_certificate")
            && document(state.insuranceDocument(), papers, "insurance")
            && photoCount >= 1
            && photoCount <= 5;
    boolean submitted = false;
    if ("incomplete".equals(status) && complete) {
      status = "pending";
      submitted = true;
    } else if ("rejected".equals(status) && complete && sent(text, "payoutAccepted") != null) {
      status = "pending";
      submitted = true;
    }
    return new Draft(
        partner,
        name,
        whatsapp,
        email,
        aadhaar,
        pan,
        licence,
        registration,
        dob,
        emergency,
        referral,
        police,
        payout.kind(),
        payout.holder(),
        payout.accountNumber(),
        payout.ifsc(),
        payout.upi(),
        accepted,
        status,
        submitted,
        papers,
        shots == null ? List.of() : shots);
  }

  public static String sniff(byte[] body, boolean photo) {
    if (body == null || body.length == 0) {
      throw new Invalid(FILE_TYPE);
    }
    if (body.length > RiderRules.MAX_BYTES) {
      throw new Invalid(FILE_LARGE);
    }
    if (jpeg(body)) {
      return "image/jpeg";
    }
    if (png(body)) {
      return "image/png";
    }
    if (!photo && pdf(body)) {
      return "application/pdf";
    }
    throw new Invalid(FILE_TYPE);
  }

  public static String fileName(String raw, String fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    String name = raw.trim().replace('\\', '/');
    int slash = name.lastIndexOf('/');
    if (slash >= 0) {
      name = name.substring(slash + 1).trim();
    }
    if (name.isEmpty()) {
      return fallback;
    }
    if (name.length() > 120) {
      return name.substring(name.length() - 120);
    }
    return name;
  }

  private static void lock(
      State state,
      String status,
      Map<String, String> text,
      Map<String, Named> documents,
      Input input) {
    // A rejected rider must be able to replace what was rejected.
    if ("incomplete".equals(status) || "rejected".equals(status)) {
      return;
    }
    if (sent(text, "aadhaarNumber") != null && filled(state.aadhaar())) {
      throw new Conflict(AADHAAR_LOCK);
    }
    if (sent(text, "panNumber") != null && filled(state.pan())) {
      throw new Conflict(PAN_LOCK);
    }
    if (sent(text, "drivingLicenceNumber") != null && filled(state.licence())) {
      throw new Conflict(LICENCE_LOCK);
    }
    if (sent(text, "registrationCertificateNumber") != null && filled(state.registration())) {
      throw new Conflict(REGISTRATION_LOCK);
    }
    for (String slot : RiderRules.SLOTS) {
      if (present(documents.get(slot)) && stored(state, slot)) {
        throw new Conflict(DOCUMENT_LOCK);
      }
    }
    if (photoRequest(input) && state.photos() > 0) {
      throw new Conflict(PHOTO_LOCK);
    }
  }

  private static boolean stored(State state, String slot) {
    if ("aadhaar".equals(slot)) {
      return state.aadhaarDocument();
    }
    if ("pan".equals(slot)) {
      return state.panDocument();
    }
    if ("driving_licence".equals(slot)) {
      return state.licenceDocument();
    }
    if ("registration_certificate".equals(slot)) {
      return state.registrationDocument();
    }
    return state.insuranceDocument();
  }

  private static List<Paper> papers(Map<String, Named> documents) {
    List<Paper> papers = new ArrayList<>();
    for (String slot : RiderRules.SLOTS) {
      Named file = documents.get(slot);
      if (!present(file)) {
        continue;
      }
      papers.add(
          new Paper(slot, fileName(file.fileName(), slot), sniff(file.body(), false), file.body()));
    }
    return papers;
  }

  private static List<Shot> photos(Input input) {
    List<Named> files = input.photos() == null ? List.of() : input.photos();
    List<String> latitudes = input.latitudes() == null ? List.of() : input.latitudes();
    List<String> longitudes = input.longitudes() == null ? List.of() : input.longitudes();
    if (files.isEmpty()) {
      if (latitudes.isEmpty() && longitudes.isEmpty()) {
        return null;
      }
    }
    if (files.size() != latitudes.size() || files.size() != longitudes.size()) {
      throw new Invalid(PHOTO_MATCH);
    }
    List<Shot> shots = new ArrayList<>();
    for (int i = 0; i < files.size(); i++) {
      Named file = files.get(i);
      if (!present(file)) {
        continue;
      }
      double latitude = coordinate(latitudes.get(i));
      double longitude = coordinate(longitudes.get(i));
      if (!Double.isFinite(latitude)
          || !Double.isFinite(longitude)
          || latitude < -90
          || latitude > 90
          || longitude < -180
          || longitude > 180) {
        throw new Invalid(PHOTO_LOCATION);
      }
      shots.add(
          new Shot(
              fileName(file.fileName(), "photo"),
              sniff(file.body(), true),
              file.body(),
              latitude,
              longitude));
    }
    if (shots.isEmpty()) {
      return null;
    }
    if (shots.size() > 5) {
      throw new Invalid(PHOTOS_COUNT);
    }
    return shots;
  }

  private static boolean photoRequest(Input input) {
    List<Named> files = input.photos() == null ? List.of() : input.photos();
    List<String> latitudes = input.latitudes() == null ? List.of() : input.latitudes();
    List<String> longitudes = input.longitudes() == null ? List.of() : input.longitudes();
    return !files.isEmpty() || !latitudes.isEmpty() || !longitudes.isEmpty();
  }

  private static Payout payout(State state, Map<String, String> text) {
    String kind = state.payoutKind();
    String sentKind = sent(text, "payoutKind");
    if (sentKind != null) {
      kind = kind(sentKind);
    }
    if (sentKind != null) {
      if ("bank".equals(kind)) {
        return new Payout(
            kind,
            holder(sent(text, "accountHolder")),
            account(sent(text, "accountNumber")),
            ifsc(sent(text, "ifsc")),
            null);
      }
      return new Payout(kind, null, null, null, upi(sent(text, "upiId")));
    }
    String holder =
        sent(text, "accountHolder") == null ? state.holder() : holder(sent(text, "accountHolder"));
    String number =
        sent(text, "accountNumber") == null
            ? state.accountNumber()
            : account(sent(text, "accountNumber"));
    String ifsc = sent(text, "ifsc") == null ? state.ifsc() : ifsc(sent(text, "ifsc"));
    String upi = sent(text, "upiId") == null ? state.upi() : upi(sent(text, "upiId"));
    return new Payout(kind, holder, number, ifsc, upi);
  }

  private record Payout(String kind, String holder, String accountNumber, String ifsc, String upi) {
    boolean ready() {
      if ("bank".equals(kind)) {
        return filled(holder) && filled(accountNumber) && filled(ifsc);
      }
      return "upi".equals(kind) && filled(upi);
    }
  }

  private static String sent(Map<String, String> text, String key) {
    if (!text.containsKey(key)) {
      return null;
    }
    return text.get(key);
  }

  private static String partner(String raw) {
    if (raw.isBlank()) {
      throw new Invalid(PARTNER);
    }
    String value = raw.trim().toUpperCase(Locale.ROOT);
    if (!"DELIVERY_PARTNER".equals(value) && !"MEDMATE_EMPLOYEE".equals(value)) {
      throw new Invalid(PARTNER);
    }
    return value;
  }

  private static String personName(String raw) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(NAME_REQUIRED);
    }
    String value = raw.trim();
    if (value.length() > 120) {
      throw new Invalid(NAME_LONG);
    }
    return value;
  }

  private static String phone(String raw, String required, String invalid) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(required);
    }
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw new Invalid(invalid);
    }
    return normalized;
  }

  private static String email(String raw) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(EMAIL_REQUIRED);
    }
    String value = raw.trim();
    if (value.length() > 254 || !value.matches("^[^\\s@]+@[^\\s@.]+\\.[^\\s@]+$")) {
      throw new Invalid(EMAIL_INVALID);
    }
    return value;
  }

  private static String aadhaar(String raw) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(AADHAAR_REQUIRED);
    }
    String digits = raw.replace(" ", "");
    if (!digits.matches("^[0-9]{12}$")) {
      throw new Invalid(AADHAAR_INVALID);
    }
    return digits;
  }

  private static String pan(String raw) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(PAN_REQUIRED);
    }
    String value = raw.trim().toUpperCase(Locale.ROOT);
    if (!value.matches("^[A-Z]{5}[0-9]{4}[A-Z]$")) {
      throw new Invalid(PAN_INVALID);
    }
    return value;
  }

  private static String code(String raw, String label) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(label + " number is required");
    }
    String value = raw.trim();
    if (!value.matches("^[A-Za-z0-9/-]{5,30}$")) {
      throw new Invalid(label + " number is not valid");
    }
    return value;
  }

  private static LocalDate birth(String raw, LocalDate today) {
    if (raw.trim().isEmpty()) {
      throw new Invalid(DOB_REQUIRED);
    }
    LocalDate date = parse(raw.trim());
    if (date == null || date.isAfter(today)) {
      throw new Invalid(DOB_INVALID);
    }
    if (date.isAfter(today.minusYears(18))) {
      throw new Invalid(DOB_AGE);
    }
    return date;
  }

  private static LocalDate parse(String text) {
    try {
      return LocalDate.parse(text);
    } catch (DateTimeParseException ex) {
      try {
        return LocalDate.parse(text, LOCAL);
      } catch (DateTimeParseException again) {
        return null;
      }
    }
  }

  private static String referral(String raw) {
    if (raw.trim().isEmpty()) {
      return null;
    }
    String value = raw.trim();
    if (!value.matches("^[A-Za-z0-9]{4,16}$")) {
      throw new Invalid(REFERRAL);
    }
    return value.toUpperCase(Locale.ROOT);
  }

  private static boolean flag(String raw, String invalid) {
    if ("true".equalsIgnoreCase(raw.trim())) {
      return true;
    }
    if ("false".equalsIgnoreCase(raw.trim())) {
      return false;
    }
    throw new Invalid(invalid);
  }

  /**
   * Bank details that a person of MedMate types for somebody else, with the same rules.
   *
   * @param number an account number, or a UPI id
   */
  public static RiderBank bank(String kindRaw, String holder, String number, String ifsc) {
    return "bank".equals(kind(kindRaw == null ? "" : kindRaw))
        ? RiderBank.of(RiderBank.BANK, holder(holder), account(number), ifsc(ifsc), null)
        : RiderBank.of(RiderBank.UPI, null, null, null, upi(number));
  }

  private static String kind(String raw) {
    if (raw.isBlank()) {
      throw new Invalid(PAYOUT_KIND);
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if (!"bank".equals(value) && !"upi".equals(value)) {
      throw new Invalid(PAYOUT_KIND);
    }
    return value;
  }

  private static String holder(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      throw new Invalid(HOLDER_REQUIRED);
    }
    String value = raw.trim();
    if (!value.matches("^[A-Za-z][A-Za-z .']{1,79}$")) {
      throw new Invalid(HOLDER_INVALID);
    }
    return value;
  }

  private static String account(String raw) {
    if (raw == null || !raw.trim().matches("^[0-9]{9,18}$")) {
      throw new Invalid(ACCOUNT_INVALID);
    }
    return raw.trim();
  }

  private static String ifsc(String raw) {
    if (raw == null) {
      throw new Invalid(IFSC_INVALID);
    }
    String value = raw.trim().toUpperCase(Locale.ROOT);
    if (!value.matches("^[A-Z]{4}0[A-Z0-9]{6}$")) {
      throw new Invalid(IFSC_INVALID);
    }
    return value;
  }

  private static String upi(String raw) {
    if (raw == null || !raw.trim().matches("^[^\\s@]{2,64}@[A-Za-z]{2,32}$")) {
      throw new Invalid(UPI_INVALID);
    }
    return raw.trim();
  }

  private static boolean document(boolean stored, List<Paper> papers, String slot) {
    if (stored) {
      return true;
    }
    for (Paper paper : papers) {
      if (slot.equals(paper.slot())) {
        return true;
      }
    }
    return false;
  }

  private static boolean present(Named file) {
    return file != null && file.body() != null && file.body().length > 0;
  }

  private static boolean filled(String value) {
    return value != null && !value.isBlank();
  }

  private static double coordinate(String raw) {
    if (raw == null || raw.isBlank()) {
      return Double.NaN;
    }
    try {
      return Double.parseDouble(raw.trim());
    } catch (NumberFormatException ex) {
      return Double.NaN;
    }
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
        && body[1] == 'P'
        && body[2] == 'N'
        && body[3] == 'G'
        && body[4] == 0x0d
        && body[5] == 0x0a
        && body[6] == 0x1a
        && body[7] == 0x0a;
  }

  private static boolean pdf(byte[] body) {
    return body.length >= 4 && body[0] == '%' && body[1] == 'P' && body[2] == 'D' && body[3] == 'F';
  }
}
