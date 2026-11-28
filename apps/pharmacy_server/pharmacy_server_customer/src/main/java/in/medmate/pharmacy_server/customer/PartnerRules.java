package in.medmate.pharmacy_server.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.phone.PhoneNumbers;

public final class PartnerRules {

    public static final int NAME_MAX = 120;
    public static final int AREA_MAX = 120;

    private PartnerRules() {}

    public record Values(String pharmacyName, String area, String phone) {}

    public record Prepared(Values values, String problem) {}

    public static Prepared prepare(JsonNode body) {
        if (body == null || !body.isObject()) {
            return new Prepared(null, "Pharmacy details are required");
        }
        String name = text(body.get("pharmacyName"));
        if (name == null || name.isBlank()) {
            return new Prepared(null, "Pharmacy name is required");
        }
        if (name.trim().length() > NAME_MAX) {
            return new Prepared(null, "Pharmacy name is too long");
        }
        String area = text(body.get("area"));
        if (area == null || area.isBlank()) {
            return new Prepared(null, "Area in Bengaluru is required");
        }
        if (area.trim().length() > AREA_MAX) {
            return new Prepared(null, "Area in Bengaluru is too long");
        }
        String phone = PhoneNumbers.normalize(text(body.get("phone")));
        if (phone == null) {
            return new Prepared(null, "Mobile number is not valid");
        }
        return new Prepared(new Values(name.trim(), area.trim(), phone), null);
    }

    private static String text(JsonNode node) {
        if (node == null || !node.isTextual()) {
            return null;
        }
        return node.asText();
    }
}
