package in.medmate.pharmacy_server.cart.cashfree;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;

/** Which of our checkout methods Cashfree currently has enabled for the merchant. */
public record CashfreeModes(boolean card, boolean upi) {

    private static final Set<String> CARDS = Set.of("debit_card", "credit_card", "prepaid_card");

    public static final CashfreeModes NONE = new CashfreeModes(false, false);

    public static CashfreeModes parse(JsonNode body) {
        boolean card = false;
        boolean upi = false;
        if (body != null && body.isArray()) {
            for (JsonNode item : body) {
                if (!item.path("eligibility").asBoolean(false)) {
                    continue;
                }
                String value = item.path("entity_value").asText("");
                if ("upi".equals(value)) {
                    upi = true;
                }
                if (CARDS.contains(value)) {
                    card = true;
                }
            }
        }
        return new CashfreeModes(card, upi);
    }

    public boolean enabled(String type) {
        return switch (type) {
            case "CARD" -> card;
            case "UPI" -> upi;
            default -> false;
        };
    }
}
