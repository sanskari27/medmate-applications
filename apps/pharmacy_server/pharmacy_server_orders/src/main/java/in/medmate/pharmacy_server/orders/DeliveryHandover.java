package in.medmate.pharmacy_server.orders;

import com.fasterxml.jackson.databind.JsonNode;

/** Who took the parcel at the door. A family member's name is required. */
public final class DeliveryHandover {

    public static final int NAME_MAX = 80;
    public static final String REQUIRED = "Say who received the parcel";
    public static final String NAME_REQUIRED = "Name is required";
    public static final String NAME_LONG = "Name is too long";
    public static final String NAME_ONLY_FOR_FAMILY = "Name is only for a family member";

    private DeliveryHandover() {}

    public record Receipt(String receiver, String name) {}

    public static Receipt read(JsonNode body) {
        if (body == null || !body.isObject()) {
            return new Receipt("", null);
        }
        String receiver = body.path("receiver").isTextual()
                ? body.get("receiver").asText().trim()
                : "";
        return new Receipt(receiver, name(body));
    }

    /** Null when the receipt can be stored. */
    public static String problem(Receipt receipt) {
        if (receipt == null) {
            return REQUIRED;
        }
        if ("customer".equals(receipt.receiver())) {
            return receipt.name() == null ? null : NAME_ONLY_FOR_FAMILY;
        }
        if (!"family".equals(receipt.receiver())) {
            return REQUIRED;
        }
        if (receipt.name() == null) {
            return NAME_REQUIRED;
        }
        if (receipt.name().length() > NAME_MAX) {
            return NAME_LONG;
        }
        return null;
    }

    private static String name(JsonNode body) {
        if (!body.path("receiverName").isTextual()) {
            return null;
        }
        String value = body.get("receiverName").asText().trim().replaceAll("\\s+", " ");
        return value.isEmpty() ? null : value;
    }
}
