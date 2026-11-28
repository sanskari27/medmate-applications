package in.medmate.pharmacy_server.requests;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.phone.PhoneNumbers;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

public final class MedicineRequestRules {

    public static final int MAX_QTY = 99;

    private MedicineRequestRules() {}

    public record Draft(
            String name,
            String details,
            int qty,
            String prescription,
            UUID prescriptionUploadId,
            String timing,
            Instant neededAt,
            UUID addressId,
            String phone,
            String note,
            String problem) {

        public static Draft problem(String problem) {
            return new Draft(null, null, 0, null, null, null, null, null, null, null, problem);
        }
    }

    public record Decision(String kind, String reason, String productId, String problem) {

        public static Decision problem(String problem) {
            return new Decision(null, null, null, problem);
        }

        public static Decision complete(String productId) {
            return new Decision("complete", null, productId, null);
        }

        public static Decision reject(String reason) {
            return new Decision("reject", reason, null, null);
        }
    }

    public static String statusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim()) {
            case "pending", "completed", "rejected", "cancelled" -> raw.trim();
            default -> "";
        };
    }

    public static Draft draft(JsonNode body, Instant now) {
        if (body == null || !body.isObject()) {
            return Draft.problem("Request is required");
        }
        String name = text(body, "name");
        if (name.isEmpty()) {
            return Draft.problem("Enter the medicine name");
        }
        if (name.length() > 120) {
            return Draft.problem("Medicine name is too long");
        }
        String details = blankToNull(text(body, "details"));
        if (details != null && details.length() > 240) {
            return Draft.problem("Strength or pack details are too long");
        }
        if (!body.path("qty").isIntegralNumber()) {
            return Draft.problem("Quantity must be a whole number");
        }
        int qty = body.get("qty").intValue();
        if (qty < 1 || qty > MAX_QTY) {
            return Draft.problem("Quantity must be from 1 to 99");
        }
        String prescription = choice(body, "prescription", "required", "not_required", "unsure");
        if (prescription == null) {
            return Draft.problem("Say whether this needs a prescription");
        }
        UUID uploadId = null;
        if (present(body, "prescriptionUploadId")) {
            uploadId = uuid(body.get("prescriptionUploadId"));
            if (uploadId == null) {
                return Draft.problem("Prescription is not recognised");
            }
        }
        String timing = choice(body, "timing", "asap", "scheduled");
        if (timing == null) {
            return Draft.problem("Choose when you need it");
        }
        Instant neededAt = instant(body, "neededAt");
        if (present(body, "neededAt") && neededAt == null) {
            return Draft.problem("Choose a delivery time");
        }
        if ("asap".equals(timing) && neededAt != null) {
            return Draft.problem("A delivery time is only for a scheduled request");
        }
        if ("scheduled".equals(timing) && (neededAt == null || !neededAt.isAfter(now))) {
            return Draft.problem("Choose a later delivery time");
        }
        UUID addressId = uuid(body.get("addressId"));
        if (addressId == null) {
            return Draft.problem("Choose a delivery address");
        }
        String phone = PhoneNumbers.normalize(text(body, "phone"));
        if (phone == null) {
            return Draft.problem("Enter an Indian mobile number");
        }
        String note = blankToNull(text(body, "note"));
        if (note != null && note.length() > 500) {
            return Draft.problem("Note is too long");
        }
        return new Draft(name, details, qty, prescription, uploadId, timing, neededAt, addressId, phone, note, null);
    }

    public static Decision decision(JsonNode body) {
        if (body == null || !body.isObject() || !body.path("decision").isTextual()) {
            return Decision.problem("Decision is required");
        }
        String kind = body.get("decision").asText().trim();
        if ("complete".equals(kind)) {
            String productId = text(body, "productId");
            if (productId.isEmpty() || productId.length() > 80) {
                return Decision.problem("Choose a medicine");
            }
            return Decision.complete(productId);
        }
        if (!"reject".equals(kind)) {
            return Decision.problem("Decision is not recognised");
        }
        String reason = text(body, "reason");
        if (reason.isEmpty() || reason.length() > 240) {
            return Decision.problem("A rejection reason is required");
        }
        return Decision.reject(reason);
    }

    public static int mergedQty(int current, int add) {
        long sum = (long) current + add;
        if (sum > MAX_QTY) {
            return MAX_QTY;
        }
        return (int) sum;
    }

    private static String choice(JsonNode body, String field, String... allowed) {
        if (!body.path(field).isTextual()) {
            return null;
        }
        String value = body.get(field).asText().trim();
        for (String option : allowed) {
            if (option.equals(value)) {
                return option;
            }
        }
        return null;
    }

    private static Instant instant(JsonNode body, String field) {
        if (!present(body, field) || !body.get(field).isTextual()) {
            return null;
        }
        try {
            return Instant.parse(body.get(field).asText().trim());
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static UUID uuid(JsonNode node) {
        if (node == null || node.isNull() || !node.isTextual()) {
            return null;
        }
        try {
            return UUID.fromString(node.asText().trim());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static boolean present(JsonNode body, String field) {
        return body.has(field) && !body.get(field).isNull();
    }

    private static String text(JsonNode body, String field) {
        if (!present(body, field) || !body.get(field).isTextual()) {
            return "";
        }
        return body.get(field).asText().trim();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        return value;
    }
}
