package in.medmate.pharmacy.domain.prescriptions;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

public final class MedicineRequestRules {

  public static final String REQUIRED = "Request is required";
  public static final String NAME = "Enter the medicine name";
  public static final String NAME_LONG = "Medicine name is too long";
  public static final String DETAILS_LONG = "Strength or pack details are too long";
  public static final String FLAG = "Say whether this needs a prescription";
  public static final String UPLOAD = "Prescription is not recognised";
  public static final String TIMING = "Choose when you need it";
  public static final String TIME = "Choose a delivery time";
  public static final String ASAP_ONLY = "A delivery time is only for a scheduled request";
  public static final String LATER = "Choose a later delivery time";
  public static final String ADDRESS = "Choose a delivery address";
  public static final String PHONE = "Enter an Indian mobile number";
  public static final String NOTE_LONG = "Note is too long";
  public static final String NOT_FOUND = "Request was not found";
  public static final String CLOSED = "This request is already closed";
  public static final String ALREADY = "This request is already reviewed";
  public static final String NOT_COMPLETED = "This request is not completed";
  public static final String CHOOSE = "Choose a medicine";
  public static final String DECISION_REQUIRED = "Decision is required";
  public static final String DECISION_UNKNOWN = "Decision is not recognised";

  MedicineRequestRules() {}

  public record Draft(
      String name,
      String details,
      int qty,
      String prescription,
      UUID uploadId,
      String timing,
      Instant neededAt,
      UUID addressId,
      String phone,
      String note) {}

  public record RequestDecision(
      boolean complete, String productId, String reason, LocalDate expiresOn) {}

  public static Draft draft(JsonNode body, Instant now) {
    Map<String, Object> fields = PrescriptionRules.object(body, REQUIRED);
    String timing = token(fields.get("timing"));
    if (!"asap".equals(timing) && !"scheduled".equals(timing)) {
      throw new Invalid(TIMING);
    }
    String flag = token(fields.get("prescription"));
    if (!"required".equals(flag) && !"not_required".equals(flag) && !"unsure".equals(flag)) {
      throw new Invalid(FLAG);
    }
    String phone = PhoneNumbers.normalize(token(fields.get("phone")));
    if (phone == null) {
      throw new Invalid(PHONE);
    }
    return new Draft(
        PrescriptionRules.bounded(fields.get("name"), 120, NAME, NAME_LONG),
        PrescriptionRules.optional(fields.get("details"), 240, DETAILS_LONG),
        PrescriptionRules.qty(fields.get("qty")),
        flag,
        PrescriptionRules.optionalId(fields.get("prescriptionUploadId"), UPLOAD),
        timing,
        needed(fields.get("neededAt"), timing, now),
        PrescriptionRules.id(fields.get("addressId"), ADDRESS),
        phone,
        PrescriptionRules.optional(fields.get("note"), 500, NOTE_LONG));
  }

  public static RequestDecision decision(JsonNode body, LocalDate today) {
    Map<String, Object> fields = PrescriptionRules.object(body, DECISION_REQUIRED);
    String decision = token(fields.get("decision"));
    if (decision == null) {
      throw new Invalid(DECISION_REQUIRED);
    }
    if ("reject".equals(decision)) {
      return new RequestDecision(false, null, PrescriptionRules.reason(fields.get("reason")), null);
    }
    if (!"complete".equals(decision)) {
      throw new Invalid(DECISION_UNKNOWN);
    }
    return new RequestDecision(
        true,
        PrescriptionRules.product(fields.get("productId"), CHOOSE),
        null,
        PrescriptionRules.expiry(fields.get("expiresOn"), today));
  }

  public static String status(String raw) {
    return PrescriptionRules.status(raw, "pending", "completed", "rejected", "cancelled");
  }

  public static String addressLine(String label, String line1, String line2, String city) {
    StringBuilder text = new StringBuilder();
    text.append(label).append(" · ").append(line1);
    if (line2 != null && !line2.isBlank()) {
      text.append(", ").append(line2.trim());
    }
    text.append(", ").append(city);
    if (text.length() > 240) {
      return text.substring(0, 240);
    }
    return text.toString();
  }

  private static Instant needed(Object value, String timing, Instant now) {
    if (value == null) {
      if ("scheduled".equals(timing)) {
        throw new Invalid(LATER);
      }
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(TIME);
    }
    Instant parsed;
    try {
      parsed = Instant.parse(raw.trim());
    } catch (DateTimeParseException ex) {
      throw new Invalid(TIME);
    }
    if ("asap".equals(timing)) {
      throw new Invalid(ASAP_ONLY);
    }
    if (!parsed.isAfter(now)) {
      throw new Invalid(LATER);
    }
    return parsed;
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
}
