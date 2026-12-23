package in.medmate.pharmacy.domain.identity;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class PharmacyChecks {

  public static final int DOCUMENT_MAX = 5 * 1024 * 1024;
  public static final int IMAGE_MAX = 2 * 1024 * 1024;

  public static final Set<String> BUSINESS_TYPES =
      Set.of(
          "Retail Pharmacy",
          "Wholesale / Distribution",
          "Hospital Pharmacy",
          "Online Pharmacy",
          "Ayurvedic / Generic",
          "Surgicals & Equipment");

  public static final Set<String> REGISTRATION_TYPES =
      Set.of(
          "Proprietorship",
          "Partnership",
          "Private Limited Company",
          "LLP",
          "HUF",
          "Public Limited Company",
          "Not Registered");

  public static final Set<String> INDUSTRIES =
      Set.of("Pharmacy & Healthcare", "Retail", "Wholesale", "Hospital / Clinic", "Diagnostics");

  public static final Set<String> PHARMACY_TYPES = Set.of("pharmacy", "hospital");

  public static final Set<String> REGIONS =
      Set.of(
          "Andhra Pradesh",
          "Arunachal Pradesh",
          "Assam",
          "Bihar",
          "Chhattisgarh",
          "Goa",
          "Gujarat",
          "Haryana",
          "Himachal Pradesh",
          "Jharkhand",
          "Karnataka",
          "Kerala",
          "Madhya Pradesh",
          "Maharashtra",
          "Manipur",
          "Meghalaya",
          "Mizoram",
          "Nagaland",
          "Odisha",
          "Punjab",
          "Rajasthan",
          "Sikkim",
          "Tamil Nadu",
          "Telangana",
          "Tripura",
          "Uttar Pradesh",
          "Uttarakhand",
          "West Bengal",
          "Andaman and Nicobar Islands",
          "Chandigarh",
          "Dadra and Nagar Haveli and Daman and Diu",
          "Delhi",
          "Jammu and Kashmir",
          "Ladakh",
          "Lakshadweep",
          "Puducherry");

  public static final Set<String> INVOICE_TEMPLATES =
      Set.of("classic", "modern", "minimal", "thermal");

  public static final List<String> DAYS =
      List.of("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday");

  public static final Set<String> SLOTS =
      Set.of(
          "logo",
          "banner",
          "gst",
          "pan",
          "drug-licence",
          "fssai",
          "trade-licence",
          "pharmacist-certificate",
          "signature");

  private static final Set<String> DOCUMENTS =
      Set.of("image/jpeg", "image/png", "image/webp", "application/pdf");
  private static final Set<String> IMAGES = Set.of("image/jpeg", "image/png", "image/webp");
  private static final Pattern CLOCK = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");
  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern GSTIN =
      Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
  private static final Pattern PAN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");

  /** An invoice number has at most 16 characters by law. This leaves six digits for the count. */
  private static final Pattern PREFIX = Pattern.compile("^[A-Za-z0-9-]{1,10}$");

  private static final Pattern PINCODE = Pattern.compile("^[1-9][0-9]{5}$");
  private static final Pattern ACCENT = Pattern.compile("^#[0-9A-Fa-f]{6}$");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final int EXTRA_LIMIT = 20;

  PharmacyChecks() {}

  public record Bytes(String contentType, byte[] body) {}

  public record DayHours(String day, boolean closed, String opensAt, String closesAt) {}

  public record Extra(String label, String value) {}

  public record Parsed<T>(T value, String error) {}

  public record ApplicationInput(
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String pharmacyType,
      String gstin,
      Bytes gst,
      String pan,
      Bytes panCard,
      String drugLicenceNo,
      Bytes drugLicence,
      String fssaiNo,
      Bytes fssai,
      String tradeLicenceNo,
      Bytes tradeLicence,
      Boolean enableTds,
      Boolean enableTcs,
      String pharmacistName,
      Bytes pharmacistCertificate,
      String invoicePrefix,
      Bytes signature,
      String terms,
      Boolean acceptOnlineOrders,
      Boolean selfOrderKiosk,
      Boolean eInvoicing,
      Boolean looseSelling,
      Boolean lowStockAlerts,
      Bytes logo,
      String submittedPhone,
      List<DayHours> openingHours) {}

  public record ProfileInput(
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String gstin,
      Bytes gst,
      String pan,
      Bytes panCard,
      String drugLicenceNo,
      Bytes drugLicence,
      String fssaiNo,
      Bytes fssai,
      String tradeLicenceNo,
      Bytes tradeLicence,
      Boolean enableTds,
      Boolean enableTcs,
      Boolean eInvoicing,
      String pharmacistName,
      Bytes pharmacistCertificate,
      Bytes logo,
      Bytes banner,
      String submittedPhone,
      List<Extra> extraDetails,
      List<DayHours> openingHours) {}

  public record Preserved(
      String pharmacyType,
      String invoicePrefix,
      boolean acceptOnlineOrders,
      boolean selfOrderKiosk,
      boolean looseSelling) {}

  public record InvoiceInput(
      String template,
      String accent,
      String title,
      String prefix,
      String signatory,
      String bankLine,
      Boolean showBank,
      String terms,
      Boolean showLogo,
      Boolean showStamp,
      Bytes logo,
      Bytes signature) {}

  public record Licences(
      String gstin,
      String pan,
      String drugLicenceNo,
      String fssaiNo,
      String tradeLicenceNo,
      String pharmacistName) {}

  public static Parsed<List<DayHours>> readHours(String raw) {
    if (raw == null || raw.isBlank()) {
      return new Parsed<>(null, null);
    }
    final List<DayHours> parsed;
    try {
      parsed = JSON.readValue(raw, new TypeReference<List<DayHours>>() {});
    } catch (JsonProcessingException exception) {
      return new Parsed<>(List.of(), "Opening hours are not valid.");
    }
    if (parsed == null || parsed.stream().anyMatch(item -> item == null)) {
      return new Parsed<>(List.of(), "Opening hours are not valid.");
    }
    String problem = hoursProblem(parsed);
    if (problem != null) {
      return new Parsed<>(List.of(), problem);
    }
    return new Parsed<>(orderHours(parsed), null);
  }

  public static Parsed<List<Extra>> readExtras(String raw) {
    if (raw == null || raw.isBlank()) {
      return new Parsed<>(List.of(), null);
    }
    final List<Extra> parsed;
    try {
      parsed = JSON.readValue(raw, new TypeReference<List<Extra>>() {});
    } catch (JsonProcessingException exception) {
      return new Parsed<>(List.of(), "Extra details are not valid.");
    }
    if (parsed == null || parsed.stream().anyMatch(item -> item == null)) {
      return new Parsed<>(List.of(), "Extra details are not valid.");
    }
    String problem = extraProblem(parsed);
    if (problem != null) {
      return new Parsed<>(List.of(), problem);
    }
    return new Parsed<>(parsed, null);
  }

  public static String hoursProblem(List<DayHours> hours) {
    if (hours == null) {
      return null;
    }
    if (hours.size() != DAYS.size()) {
      return "Opening hours must cover each day once";
    }
    Set<String> seen = new LinkedHashSet<>();
    for (DayHours hour : hours) {
      if (hour.day() == null || !DAYS.contains(hour.day()) || !seen.add(hour.day())) {
        return "Opening hours must cover each day once";
      }
      String open = clock(hour.opensAt());
      String close = clock(hour.closesAt());
      if (hour.closed()) {
        if (open != null || close != null) {
          return "A closed day has no opening times";
        }
        continue;
      }
      if (open == null || close == null) {
        return "Open and close times are required";
      }
      if (!CLOCK.matcher(open).matches() || !CLOCK.matcher(close).matches()) {
        return "Opening time is not valid";
      }
      if (open.compareTo(close) >= 0) {
        return "Open time must be before close time";
      }
    }
    return null;
  }

  public static String applicationProblem(
      ApplicationInput input, String accountPhone, Set<String> storedSlots) {
    Set<String> stored = storedSlots == null ? Set.of() : storedSlots;
    if (input.submittedPhone() != null && !input.submittedPhone().isBlank()) {
      String normalized = PhoneNumbers.normalize(input.submittedPhone());
      if (normalized == null || !normalized.equals(accountPhone)) {
        return "Phone number cannot be changed";
      }
    }
    if (blank(input.name()) || input.name().trim().length() > 160) {
      return "Pharmacy name is required";
    }
    if (input.tagline() != null && input.tagline().trim().length() > 160) {
      return "Tagline is too long";
    }
    if (input.registrationType() == null
        || !REGISTRATION_TYPES.contains(input.registrationType())) {
      return "Registration type is required";
    }
    if (input.pharmacyType() == null || !PHARMACY_TYPES.contains(input.pharmacyType())) {
      return "Pharmacy type is required";
    }
    if (input.industry() == null || !INDUSTRIES.contains(input.industry())) {
      return "Industry is required";
    }
    if (blank(input.email())
        || input.email().trim().length() > 160
        || !EMAIL.matcher(input.email().trim()).matches()) {
      return "Email is required";
    }
    if (blank(input.address()) || input.address().trim().length() > 300) {
      return "Billing address is required";
    }
    if (blank(input.city()) || input.city().trim().length() > 80) {
      return "City is required";
    }
    if (input.state() == null || !REGIONS.contains(input.state())) {
      return "State is required";
    }
    if (input.pincode() == null || !PINCODE.matcher(input.pincode().trim()).matches()) {
      return "Pincode is required";
    }
    String pin = pinProblem(input.latitude(), input.longitude());
    if (pin != null) {
      return pin;
    }
    if (input.businessTypes() != null) {
      for (String type : input.businessTypes()) {
        if (!BUSINESS_TYPES.contains(type)) {
          return "Business type is not recognised";
        }
      }
    }
    if (input.gstin() == null
        || !GSTIN.matcher(input.gstin().trim().toUpperCase(Locale.ROOT)).matches()) {
      return "Enter a valid GSTIN";
    }
    String gstFile = file(input.gst(), "GST certificate", true, false, stored.contains("gst"));
    if (gstFile != null) {
      return gstFile;
    }
    if (input.pan() == null
        || !PAN.matcher(input.pan().trim().toUpperCase(Locale.ROOT)).matches()) {
      return "PAN number is required";
    }
    String panFile = file(input.panCard(), "PAN card", true, false, stored.contains("pan"));
    if (panFile != null) {
      return panFile;
    }
    String drug =
        licence(
            input.drugLicenceNo(),
            input.drugLicence(),
            "Drug licence",
            stored.contains("drug-licence"));
    if (drug != null) {
      return drug;
    }
    String fssai =
        licence(input.fssaiNo(), input.fssai(), "FSSAI licence", stored.contains("fssai"));
    if (fssai != null) {
      return fssai;
    }
    String trade =
        licence(
            input.tradeLicenceNo(),
            input.tradeLicence(),
            "Trade licence",
            stored.contains("trade-licence"));
    if (trade != null) {
      return trade;
    }
    if (blank(input.pharmacistName()) || input.pharmacistName().trim().length() > 160) {
      return "Registered pharmacist name is required";
    }
    String certificate =
        file(
            input.pharmacistCertificate(),
            "Pharmacist certificate",
            true,
            false,
            stored.contains("pharmacist-certificate"));
    if (certificate != null) {
      return certificate;
    }
    if (input.invoicePrefix() == null || !PREFIX.matcher(input.invoicePrefix().trim()).matches()) {
      return "Invoice prefix is required";
    }
    String signature =
        file(input.signature(), "Signature", true, true, stored.contains("signature"));
    if (signature != null) {
      return signature;
    }
    if (input.terms() != null && input.terms().trim().length() > 4000) {
      return "Terms are too long";
    }
    if (Boolean.FALSE.equals(input.lowStockAlerts())) {
      return "Low-stock alerts stay on";
    }
    String hours = hoursProblem(input.openingHours());
    if (hours != null) {
      return hours;
    }
    return file(input.logo(), "Logo", false, true, stored.contains("logo"));
  }

  public static String profileProblem(
      ProfileInput input, String accountPhone, Set<String> storedSlots, Preserved preserved) {
    String extra = extraProblem(input.extraDetails());
    if (extra != null) {
      return extra;
    }
    String problem = applicationProblem(asApplication(input, preserved), accountPhone, storedSlots);
    if (problem != null) {
      return problem;
    }
    return file(input.banner(), "Banner", false, true, storedSlots.contains("banner"));
  }

  public static boolean needsReview(Licences stored, ProfileInput input) {
    if (!code(stored.gstin()).equals(code(input.gstin()))
        || !code(stored.pan()).equals(code(input.pan()))) {
      return true;
    }
    if (!text(stored.drugLicenceNo()).equals(text(input.drugLicenceNo()))
        || !text(stored.fssaiNo()).equals(text(input.fssaiNo()))
        || !text(stored.tradeLicenceNo()).equals(text(input.tradeLicenceNo()))
        || !text(stored.pharmacistName()).equals(text(input.pharmacistName()))) {
      return true;
    }
    return present(input.gst())
        || present(input.panCard())
        || present(input.drugLicence())
        || present(input.fssai())
        || present(input.tradeLicence())
        || present(input.pharmacistCertificate());
  }

  public static boolean signatureReplaced(InvoiceInput input) {
    return present(input.signature());
  }

  public static String invoiceProblem(InvoiceInput input, boolean signatureStored) {
    if (input.template() == null || !INVOICE_TEMPLATES.contains(input.template())) {
      return "Invoice template is not recognised";
    }
    if (input.accent() == null || !ACCENT.matcher(input.accent().trim()).matches()) {
      return "Accent colour is not valid";
    }
    if (blank(input.title())) {
      return "Document title is required";
    }
    if (input.title().trim().length() > 80) {
      return "Document title is too long";
    }
    if (input.prefix() == null || !PREFIX.matcher(input.prefix().trim()).matches()) {
      return "Invoice prefix is required";
    }
    if (blank(input.signatory())) {
      return "Signatory label is required";
    }
    if (input.signatory().trim().length() > 80) {
      return "Signatory label is too long";
    }
    if (input.bankLine() != null && input.bankLine().trim().length() > 160) {
      return "Bank details are too long";
    }
    if (input.showLogo() == null) {
      return "Show logo is required";
    }
    if (input.showStamp() == null) {
      return "Show stamp is required";
    }
    if (input.showBank() == null) {
      return "Print bank details is required";
    }
    if (input.terms() != null && input.terms().trim().length() > 4000) {
      return "Terms are too long";
    }
    String logo = file(input.logo(), "Logo", false, true, false);
    if (logo != null) {
      return logo;
    }
    return file(input.signature(), "Signature", true, true, signatureStored);
  }

  public static String media(String contentType) {
    if (contentType == null) {
      return "";
    }
    String base = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
    if ("image/jpg".equals(base)) {
      return "image/jpeg";
    }
    return base;
  }

  public static String businessTypesJson(List<String> types) {
    if (types == null || types.isEmpty()) {
      return "[]";
    }
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < types.size(); i++) {
      if (i > 0) {
        builder.append(',');
      }
      builder.append('"').append(escape(types.get(i))).append('"');
    }
    return builder.append(']').toString();
  }

  public static String extrasJson(List<Extra> extras) {
    if (extras == null || extras.isEmpty()) {
      return "[]";
    }
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < extras.size(); i++) {
      if (i > 0) {
        builder.append(',');
      }
      Extra extra = extras.get(i);
      builder
          .append("{\"label\":\"")
          .append(escape(extra.label()))
          .append("\",\"value\":\"")
          .append(escape(extra.value()))
          .append("\"}");
    }
    return builder.append(']').toString();
  }

  private static String escape(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  public static boolean flag(Boolean value) {
    return Boolean.TRUE.equals(value);
  }

  public static String upper(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  public static String lowerEmail(String value) {
    return value.trim().toLowerCase(Locale.ROOT);
  }

  public static String trimToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private static ApplicationInput asApplication(ProfileInput input, Preserved preserved) {
    String type = preserved.pharmacyType();
    if (type == null || !PHARMACY_TYPES.contains(type)) {
      type = "pharmacy";
    }
    return new ApplicationInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        type,
        input.gstin(),
        input.gst(),
        input.pan(),
        input.panCard(),
        input.drugLicenceNo(),
        input.drugLicence(),
        input.fssaiNo(),
        input.fssai(),
        input.tradeLicenceNo(),
        input.tradeLicence(),
        input.enableTds(),
        input.enableTcs(),
        input.pharmacistName(),
        input.pharmacistCertificate(),
        preserved.invoicePrefix(),
        null,
        null,
        preserved.acceptOnlineOrders(),
        preserved.selfOrderKiosk(),
        input.eInvoicing(),
        preserved.looseSelling(),
        null,
        input.logo(),
        input.submittedPhone(),
        input.openingHours());
  }

  private static List<DayHours> orderHours(List<DayHours> hours) {
    List<DayHours> ordered = new ArrayList<>();
    for (String day : DAYS) {
      for (DayHours hour : hours) {
        if (day.equals(hour.day())) {
          String open = hour.closed() ? null : clock(hour.opensAt());
          String close = hour.closed() ? null : clock(hour.closesAt());
          ordered.add(new DayHours(day, hour.closed(), open, close));
        }
      }
    }
    return List.copyOf(ordered);
  }

  private static String extraProblem(List<Extra> details) {
    if (details == null) {
      return null;
    }
    if (details.size() > EXTRA_LIMIT) {
      return "Too many extra details";
    }
    for (Extra detail : details) {
      if (detail == null || blank(detail.label())) {
        return "Extra detail label is required";
      }
      if (blank(detail.value())) {
        return "Extra detail value is required";
      }
      if (detail.label().trim().length() > 80) {
        return "Extra detail label is too long";
      }
      if (detail.value().trim().length() > 200) {
        return "Extra detail value is too long";
      }
    }
    return null;
  }

  private static String licence(String number, Bytes upload, String label, boolean stored) {
    if (blank(number) || number.trim().length() > 40) {
      return label + " number is required";
    }
    return file(upload, label, true, false, stored);
  }

  private static String file(
      Bytes upload, String label, boolean required, boolean imageOnly, boolean stored) {
    if (!present(upload)) {
      return required && !stored ? label + " is required" : null;
    }
    if (!(imageOnly ? IMAGES : DOCUMENTS).contains(media(upload.contentType()))) {
      return imageOnly ? label + " must be an image" : label + " must be an image or PDF";
    }
    int max = imageOnly ? IMAGE_MAX : DOCUMENT_MAX;
    if (upload.body().length > max) {
      return label + " is too large";
    }
    return null;
  }

  private static boolean present(Bytes upload) {
    return upload != null && upload.body() != null && upload.body().length > 0;
  }

  private static String pinProblem(Double latitude, Double longitude) {
    if (latitude == null || longitude == null) {
      return "Pin your pharmacy on the map";
    }
    if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
      return "Latitude is out of range";
    }
    if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
      return "Longitude is out of range";
    }
    return null;
  }

  private static String clock(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private static String code(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  private static String text(String value) {
    return value == null ? "" : value.trim();
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
