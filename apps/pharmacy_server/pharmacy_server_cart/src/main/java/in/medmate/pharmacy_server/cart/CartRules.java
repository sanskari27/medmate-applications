package in.medmate.pharmacy_server.cart;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CartRules {

    public static final int MAX_QTY = 99;
    public static final int MAX_LINES = 50;
    public static final String RECOMMENDED = "recommended";
    public static final String CHOSEN = "chosen";
    public static final String COD = "COD";
    public static final String CARD = "CARD";
    public static final String UPI = "UPI";
    public static final Set<String> PAYMENT_TYPES = Set.of(COD, CARD, UPI);
    public static final String INSTANT = "INSTANT";
    public static final String STANDARD = "STANDARD";
    public static final Set<String> DELIVERY_TYPES = Set.of(INSTANT, STANDARD);

    private CartRules() {}

    public record Line(String productId, int qty) {}

    public record Offer(
            UUID pharmacyId,
            String pharmacyName,
            double distanceKm,
            String productId,
            BigDecimal onlineMrp,
            BigDecimal onlinePrice,
            int availableQty) {}

    public record LineChange(String productId, int qty, String problem) {}

    public record PharmacyChoice(List<UUID> pharmacyIds, String problem) {}

    public record PaymentChoice(String type, String problem) {}

    public record DeliveryChoice(String type, String problem) {}

    public static LineChange line(JsonNode body) {
        if (body == null || !body.isObject()) {
            return new LineChange(null, 0, "Product is required");
        }
        JsonNode product = body.get("productId");
        String productId =
                product == null || product.isNull() ? "" : product.asText().trim();
        if (productId.isEmpty() || productId.length() > 80) {
            return new LineChange(null, 0, "Product is required");
        }
        JsonNode qty = body.get("qty");
        if (qty == null || !qty.isIntegralNumber()) {
            return new LineChange(null, 0, "Quantity must be a whole number");
        }
        int value = qty.intValue();
        if (value < 1 || value > MAX_QTY) {
            return new LineChange(null, 0, "Quantity must be from 1 to 99");
        }
        return new LineChange(productId, value, null);
    }

    public static PharmacyChoice pharmacies(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("pharmacyIds") == null
                || !body.get("pharmacyIds").isArray()) {
            return new PharmacyChoice(List.of(), "Choose pharmacies");
        }
        List<UUID> ids = new ArrayList<>();
        for (JsonNode node : body.get("pharmacyIds")) {
            if (node == null || !node.isTextual()) {
                return new PharmacyChoice(List.of(), "Pharmacy is not valid");
            }
            try {
                UUID id = UUID.fromString(node.asText().trim());
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            } catch (IllegalArgumentException exception) {
                return new PharmacyChoice(List.of(), "Pharmacy is not valid");
            }
        }
        if (ids.size() > 20) {
            return new PharmacyChoice(List.of(), "Choose fewer pharmacies");
        }
        return new PharmacyChoice(ids, null);
    }

    public static PaymentChoice paymentMethod(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("type") == null
                || !body.get("type").isTextual()) {
            return new PaymentChoice(null, "Payment method is required");
        }
        String type = body.get("type").asText().trim().toUpperCase();
        if (!PAYMENT_TYPES.contains(type)) {
            return new PaymentChoice(null, "Payment method is not recognised");
        }
        return new PaymentChoice(type, null);
    }

    public static DeliveryChoice deliveryType(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("type") == null
                || !body.get("type").isTextual()) {
            return new DeliveryChoice(null, "Delivery type is required");
        }
        String type = body.get("type").asText().trim().toUpperCase();
        if (!DELIVERY_TYPES.contains(type)) {
            return new DeliveryChoice(null, "Delivery type is not recognised");
        }
        return new DeliveryChoice(type, null);
    }

    public static UUID prescriptionUploadId(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("prescriptionUploadId") == null
                || !body.get("prescriptionUploadId").isTextual()) {
            return null;
        }
        try {
            return UUID.fromString(body.get("prescriptionUploadId").asText().trim());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public static BigDecimal payable(BigDecimal merchandise, BigDecimal discount, BigDecimal delivery) {
        return merchandise.subtract(discount).add(delivery).setScale(2, RoundingMode.HALF_UP);
    }
}
