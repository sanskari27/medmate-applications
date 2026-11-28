package in.medmate.pharmacy_server.prescriptions;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class PrescriptionRules {

    public static final int MAX_BYTES = 6 * 1024 * 1024;
    public static final int MAX_QTY = 99;
    public static final int MAX_LINES = 50;

    private PrescriptionRules() {}

    public record Line(String productId, int qty) {}

    public record Decision(String kind, String reason, List<Line> lines, String problem) {

        public static Decision problem(String problem) {
            return new Decision(null, null, List.of(), problem);
        }

        public static Decision reject(String reason) {
            return new Decision("reject", reason, List.of(), null);
        }

        public static Decision approve(List<Line> lines) {
            return new Decision("approve", null, lines, null);
        }
    }

    public static String contentType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String type = raw.toLowerCase(Locale.ROOT);
        int separator = type.indexOf(';');
        if (separator >= 0) {
            type = type.substring(0, separator);
        }
        type = type.trim();
        return switch (type) {
            case "application/pdf", "image/jpeg", "image/png", "image/webp" -> type;
            default -> null;
        };
    }

    public static String fileName(String raw) {
        String name = raw == null ? "" : raw.trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1).trim();
        }
        StringBuilder cleaned = new StringBuilder();
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (!Character.isISOControl(character)) {
                cleaned.append(character);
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

    public static String statusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim()) {
            case "pending", "approved", "rejected" -> raw.trim();
            default -> "";
        };
    }

    public static String reviewProblem(String status) {
        if ("pending".equals(status)) {
            return null;
        }
        return "This prescription is already reviewed";
    }

    public static List<String> unstocked(List<String> productIds, Set<String> available) {
        List<String> missing = new ArrayList<>();
        for (String productId : productIds) {
            if (available == null || !available.contains(productId)) {
                missing.add(productId);
            }
        }
        return missing;
    }

    public static int mergedQty(int current, int add) {
        long sum = (long) current + add;
        if (sum > MAX_QTY) {
            return MAX_QTY;
        }
        return (int) sum;
    }

    public static Decision decision(JsonNode body) {
        if (body == null || !body.isObject() || !body.path("decision").isTextual()) {
            return Decision.problem("Decision is required");
        }
        String kind = body.get("decision").asText().trim();
        if ("reject".equals(kind)) {
            JsonNode reason = body.get("reason");
            String text =
                    reason == null || reason.isNull() ? "" : reason.asText().trim();
            if (text.isEmpty() || text.length() > 240) {
                return Decision.problem("A rejection reason is required");
            }
            return Decision.reject(text);
        }
        if (!"approve".equals(kind)) {
            return Decision.problem("Decision is not recognised");
        }
        JsonNode lines = body.get("lines");
        if (lines == null || !lines.isArray() || lines.isEmpty()) {
            return Decision.problem("Choose at least one medicine");
        }
        if (lines.size() > MAX_LINES) {
            return Decision.problem("A prescription can include at most 50 medicines");
        }
        List<Line> parsed = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode line : lines) {
            if (line == null || !line.isObject()) {
                return Decision.problem("Medicine is required");
            }
            JsonNode product = line.get("productId");
            String productId =
                    product == null || product.isNull() ? "" : product.asText().trim();
            if (productId.isEmpty() || productId.length() > 80) {
                return Decision.problem("Medicine is required");
            }
            if (!seen.add(productId)) {
                return Decision.problem("Each medicine is listed once");
            }
            JsonNode qty = line.get("qty");
            if (qty == null || !qty.isIntegralNumber()) {
                return Decision.problem("Quantity must be a whole number");
            }
            int value = qty.intValue();
            if (value < 1 || value > MAX_QTY) {
                return Decision.problem("Quantity must be from 1 to 99");
            }
            parsed.add(new Line(productId, value));
        }
        return Decision.approve(parsed);
    }
}
