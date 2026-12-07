package in.medmate.pharmacy_server.cart.cashfree;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class CashfreePayments {

    private static final Logger log = LoggerFactory.getLogger(CashfreePayments.class);
    private static final long SUCCESS_TTL_MS = 60_000;
    private static final long FAILURE_TTL_MS = 15_000;

    private final CashfreeOptions options;
    private final RestClient client;
    private volatile CashfreeModes modes = CashfreeModes.NONE;
    private volatile boolean fetchFailed;
    private volatile long fetchedAt;

    @Autowired
    public CashfreePayments(CashfreeOptions options) {
        this(options, client(options));
    }

    CashfreePayments(CashfreeOptions options, RestClient client) {
        this.options = options == null ? new CashfreeOptions(null, null, null, null) : options;
        this.client = client;
    }

    public static CashfreePayments offline() {
        return new CashfreePayments(new CashfreeOptions(null, null, null, null), null);
    }

    public boolean configured() {
        return options.configured();
    }

    public String environment() {
        return options.environment();
    }

    public boolean enabled(String type) {
        return configured() && current().enabled(type);
    }

    /** Why a configured method is closed. Null when the method is open. */
    public String unavailableReason(String type) {
        if (!configured()) {
            return "COMING_SOON";
        }
        refresh();
        if (fetchFailed) {
            return "UNAVAILABLE";
        }
        return modes.enabled(type) ? null : "NOT_ENABLED";
    }

    public String secret() {
        return options.secret() == null ? "" : options.secret();
    }

    public Session openOrder(
            UUID orderId, BigDecimal amount, String method, UUID accountId, String phone, String name) {
        return openOrder(orderId.toString(), orderId.toString(), amount, method, accountId, phone, name);
    }

    public Session openOrder(
            String cashfreeOrderId,
            String idempotencyKey,
            BigDecimal amount,
            String method,
            UUID accountId,
            String phone,
            String name) {
        if (!configured() || client == null) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        String customerPhone = customerPhone(phone);
        if (customerPhone == null) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST, "Bad request", "A 10-digit mobile number is required for online payment");
        }
        String instruments = "UPI".equals(method) ? "upi" : "cc,dc,ccc,ppc";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order_id", cashfreeOrderId);
        body.put("order_amount", amount);
        body.put("order_currency", "INR");
        body.put(
                "customer_details",
                Map.of(
                        "customer_id",
                        accountId.toString(),
                        "customer_phone",
                        customerPhone,
                        "customer_name",
                        customerName(name)));
        body.put(
                "order_meta",
                Map.of(
                        "notify_url",
                        options.notifyUrlOrDefault(),
                        "return_url",
                        options.returnUrlOrDefault(),
                        "payment_methods",
                        instruments));
        try {
            JsonNode response = client.post()
                    .uri("/orders")
                    .header("x-idempotency-key", idempotencyKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            String session =
                    response == null ? "" : response.path("payment_session_id").asText("");
            if (session.isBlank()) {
                throw new ApiProblem(
                        HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return a payment session");
            }
            return new Session(cashfreeOrderId, session, options.environment());
        } catch (ApiProblem problem) {
            throw problem;
        } catch (RestClientResponseException exception) {
            log.warn("Cashfree rejected the order: {}", exception.getResponseBodyAsString());
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not start the payment");
        } catch (RestClientException exception) {
            log.warn("Cashfree did not accept the order", exception);
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not start the payment");
        }
    }

    /** Dynamic UPI QR for a payment session. The value is a PNG data URI. */
    public String upiQr(String paymentSessionId) {
        if (!configured() || client == null) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        if (paymentSessionId == null || paymentSessionId.isBlank()) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", "Order has no Cashfree payment");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("payment_session_id", paymentSessionId);
        body.put("payment_method", Map.of("upi", Map.of("channel", "qrcode", "upi_expiry_minutes", 10)));
        try {
            JsonNode response =
                    client.post().uri("/orders/sessions").body(body).retrieve().body(JsonNode.class);
            return qrCode(response);
        } catch (ApiProblem problem) {
            throw problem;
        } catch (RestClientResponseException exception) {
            log.warn("Cashfree rejected the UPI QR: {}", exception.getResponseBodyAsString());
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return a UPI QR");
        } catch (RestClientException exception) {
            log.warn("Cashfree did not return a UPI QR", exception);
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return a UPI QR");
        }
    }

    static String qrCode(JsonNode response) {
        String qr = response == null
                ? ""
                : response.path("data").path("payload").path("qrcode").asText("");
        if (qr.isBlank()) {
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return a UPI QR");
        }
        return qr;
    }

    /** Reads the Cashfree order used to confirm a payment from the SDK callback or return URL. */
    public GatewayOrder readOrder(String cashfreeOrderId) {
        if (!configured() || client == null) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        try {
            JsonNode response =
                    client.get().uri("/orders/{id}", cashfreeOrderId).retrieve().body(JsonNode.class);
            if (response == null) {
                throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return the order");
            }
            String status = response.path("order_status").asText("");
            JsonNode amountNode = response.get("order_amount");
            BigDecimal amount = amountNode == null || amountNode.isNull()
                    ? null
                    : amountNode.isNumber() || amountNode.isTextual() ? amountNode.decimalValue() : null;
            return new GatewayOrder(cashfreeOrderId, status, amount);
        } catch (ApiProblem problem) {
            throw problem;
        } catch (RestClientException exception) {
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Payment failed", "Cashfree did not return the order");
        }
    }

    /** Sends back part of a captured order. The same refund id is safe to repeat. */
    public void refund(String cashfreeOrderId, String refundId, BigDecimal amount) {
        if (!configured() || client == null) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("refund_amount", amount);
        body.put("refund_id", refundId);
        body.put("refund_note", "Order cancelled");
        body.put("refund_speed", "STANDARD");
        try {
            JsonNode response = client.post()
                    .uri("/orders/{id}/refunds", cashfreeOrderId)
                    .header("x-idempotency-key", refundId)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            if (!refundAccepted(response)) {
                throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Refund failed", "Cashfree did not refund the payment");
            }
        } catch (ApiProblem problem) {
            throw problem;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 409 && refundAlreadyOpen(cashfreeOrderId, refundId)) {
                return;
            }
            log.warn("Cashfree rejected the refund: {}", exception.getResponseBodyAsString());
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Refund failed", "Cashfree did not refund the payment");
        } catch (RestClientException exception) {
            log.warn("Cashfree did not refund the payment", exception);
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Refund failed", "Cashfree did not refund the payment");
        }
    }

    static boolean refundAccepted(JsonNode response) {
        String status = response == null ? "" : response.path("refund_status").asText("");
        return "SUCCESS".equalsIgnoreCase(status)
                || "PENDING".equalsIgnoreCase(status)
                || "ONHOLD".equalsIgnoreCase(status);
    }

    private boolean refundAlreadyOpen(String cashfreeOrderId, String refundId) {
        try {
            JsonNode response = client.get()
                    .uri("/orders/{id}/refunds/{refundId}", cashfreeOrderId, refundId)
                    .retrieve()
                    .body(JsonNode.class);
            return refundAccepted(response);
        } catch (RestClientException exception) {
            return false;
        }
    }

    public record Session(String orderId, String paymentSessionId, String environment) {}

    public record GatewayOrder(String orderId, String status, BigDecimal amount) {
        public boolean paid() {
            return "PAID".equalsIgnoreCase(status);
        }

        public boolean closed() {
            return "EXPIRED".equalsIgnoreCase(status)
                    || "TERMINATED".equalsIgnoreCase(status)
                    || "CANCELLED".equalsIgnoreCase(status);
        }
    }

    static String customerPhone(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        return digits.length() == 10 ? digits : null;
    }

    private CashfreeModes current() {
        refresh();
        return modes;
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        long ttl = fetchFailed ? FAILURE_TTL_MS : SUCCESS_TTL_MS;
        if (now - fetchedAt < ttl && fetchedAt != 0) {
            return;
        }
        synchronized (this) {
            now = System.currentTimeMillis();
            ttl = fetchFailed ? FAILURE_TTL_MS : SUCCESS_TTL_MS;
            if (now - fetchedAt < ttl && fetchedAt != 0) {
                return;
            }
            try {
                JsonNode body = client.post()
                        .uri("/eligibility/payment_methods")
                        .body(Map.of(
                                "queries",
                                Map.of("amount", 1),
                                "filters",
                                Map.of("payment_methods", List.of("upi", "debit_card", "credit_card", "prepaid_card"))))
                        .retrieve()
                        .body(JsonNode.class);
                modes = CashfreeModes.parse(body);
                fetchFailed = false;
            } catch (RuntimeException exception) {
                modes = CashfreeModes.NONE;
                fetchFailed = true;
            }
            fetchedAt = System.currentTimeMillis();
        }
    }

    private static String customerName(String name) {
        if (name == null || name.isBlank()) {
            return "Customer";
        }
        String trimmed = name.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static RestClient client(CashfreeOptions options) {
        if (options == null || !options.configured()) {
            return null;
        }
        return RestClient.builder()
                .baseUrl(options.baseUrl())
                .defaultHeader("x-client-id", options.appId().trim())
                .defaultHeader("x-client-secret", options.secret().trim())
                .defaultHeader("x-api-version", CashfreeOptions.API_VERSION)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}
