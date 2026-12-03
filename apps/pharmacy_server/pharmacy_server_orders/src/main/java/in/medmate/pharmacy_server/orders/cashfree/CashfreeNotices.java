package in.medmate.pharmacy_server.orders.cashfree;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy_server.cart.cashfree.CashfreeSignature;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;

/** Turns a Cashfree webhook body into a paid or failed settlement. */
public final class CashfreeNotices {

    private static final ObjectMapper JSON = new ObjectMapper();

    private CashfreeNotices() {}

    public interface Settlement {
        void paid(String cashfreeOrderId, BigDecimal amount);

        void failed(String cashfreeOrderId);
    }

    public static void accept(String timestamp, String signature, byte[] body, String secret, Settlement settlement) {
        byte[] payload = body == null ? new byte[0] : body;
        if (!CashfreeSignature.matches(secret, timestamp, payload, signature)) {
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Webhook signature is not valid");
        }
        JsonNode root;
        try {
            root = JSON.readTree(payload);
        } catch (Exception exception) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", "Webhook body is not valid");
        }
        JsonNode data = root.path("data");
        String orderId = data.path("order").path("order_id").asText("");
        if (orderId.isBlank()) {
            return;
        }
        String type = root.path("type").asText("");
        String status = data.path("payment").path("payment_status").asText("");
        if (success(type, status)) {
            JsonNode amountNode = data.path("payment").hasNonNull("payment_amount")
                    ? data.path("payment").get("payment_amount")
                    : data.path("order").get("order_amount");
            if (amountNode == null || amountNode.isNull() || (!amountNode.isNumber() && !amountNode.isTextual())) {
                throw new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", "Payment amount is missing");
            }
            settlement.paid(orderId, amountNode.decimalValue());
            return;
        }
        if (failure(type, status)) {
            settlement.failed(orderId);
        }
    }

    private static boolean success(String type, String status) {
        return type.contains("SUCCESS") || "SUCCESS".equalsIgnoreCase(status);
    }

    private static boolean failure(String type, String status) {
        return type.contains("FAILED")
                || type.contains("USER_DROPPED")
                || "FAILED".equalsIgnoreCase(status)
                || "USER_DROPPED".equalsIgnoreCase(status)
                || "CANCELLED".equalsIgnoreCase(status);
    }
}
