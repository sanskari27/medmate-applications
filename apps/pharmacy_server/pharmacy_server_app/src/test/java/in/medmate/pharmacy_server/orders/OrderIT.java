package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.catalog.CatalogDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("identity-it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderIT {

    private static final String RX_UPLOAD = "00000000-0000-4000-8000-0000000000a3";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        CatalogDatabase.register(registry);
        // Pin fees so payable assertions stay independent of production defaults.
        registry.add("medmate.cart.fees.tax-total", () -> "0.00");
        registry.add("medmate.cart.fees.platform-fee", () -> "0.00");
        registry.add("medmate.cart.fees.handling-fee", () -> "0.00");
        registry.add("medmate.cart.fees.cod-fee", () -> "20.00");
        registry.add("medmate.cart.fees.instant-fee", () -> "25.00");
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private in.medmate.pharmacy_server.identity.sms.RecordingSmsSender sms;

    @Autowired
    private javax.sql.DataSource dataSource;

    @Autowired
    @Qualifier("catalogDataSource")
    private javax.sql.DataSource catalogDataSource;

    @BeforeEach
    void reset() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE account, otp_challenge, coupon CASCADE");
        }
        try (Connection connection = catalogDataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE drugs, otc_fmcg CASCADE");
            statement.execute(
                    """
                    INSERT INTO drugs (product_id, product_name, display_name, mrp, prescription_required)
                    VALUES ('ORD1', 'Crocin Advance', 'Crocin', 25.50, true),
                           ('ORD2', 'Vitamin Bottle', 'Vitamin', 40.00, false)
                    """);
        }
        sms.clear();
    }

    @Test
    void checkoutPlacesAnOrderAndAdvancesThroughEveryStatus() throws Exception {
        JsonNode nearSession = verify("9822001921", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001922", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "ORD1", "ORD2");
        address(customerId);
        pendingUpload(customerId);
        String customer = token(customerSession);

        // Blockers: no payment/delivery yet, Rx not attached yet.
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD1", "qty", 2));
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD2", "qty", 1));
        ResponseEntity<JsonNode> blocked = rest.exchange(
                "/api/v1/customer/cart/checkout", HttpMethod.POST, new HttpEntity<>(bearer(customer)), JsonNode.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(blocked.getBody().get("detail").asText())
                .isEqualTo("SELECT_PAYMENT_METHOD, SELECT_DELIVERY_TYPE, PRESCRIPTION_REQUIRED");

        // Fulfil the blockers.
        put(customer, "/api/v1/customer/cart/prescription", Map.of("prescriptionUploadId", RX_UPLOAD));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "STANDARD"));

        JsonNode order = post(customer, "/api/v1/customer/cart/checkout");
        assertThat(order.get("status").asText()).isEqualTo("CONFIRMATION_PENDING");
        assertThat(order.get("paymentMethod").asText()).isEqualTo("COD");
        assertThat(order.get("deliveryType").asText()).isEqualTo("STANDARD");
        assertThat(order.get("lines")).hasSize(2);
        assertThat(orderLine(order, "ORD1").get("pharmacyId").asText()).isEqualTo(near);
        assertThat(orderLine(order, "ORD1").get("requiresPrescription").asBoolean())
                .isTrue();
        assertThat(orderLine(order, "ORD2").get("requiresPrescription").asBoolean())
                .isFalse();
        assertThat(order.get("pharmacies").get(0).get("pharmacyId").asText()).isEqualTo(near);
        assertThat(order.get("pharmacies").get(0).get("distanceKm").asDouble()).isPositive();
        assertThat(order.get("eta").get("distanceKm").asDouble()).isPositive();
        assertThat(order.get("eta").get("minutesLow").asInt()).isPositive();
        assertThat(order.get("eta").get("minutesHigh").asInt())
                .isEqualTo(order.get("eta").get("minutesLow").asInt() + 15);
        assertThat(order.get("address").get("line1").asText()).isEqualTo("12 Residency Road");
        assertThat(order.get("address").get("city").asText()).isEqualTo("Bengaluru");
        assertThat(order.get("reward").get("earned").asInt()).isEqualTo(15);
        assertThat(order.get("reward").get("walletBalance").asInt()).isGreaterThanOrEqualTo(15);
        assertThat(order.get("currency").asText()).isEqualTo("INR");
        assertThat(order.get("merchandise").asText()).isEqualTo("270.00");
        assertThat(order.get("codFee").asText()).isEqualTo("20.00");
        assertThat(order.get("instantFee").asText()).isEqualTo("0.00");
        assertThat(order.get("payable").asText()).isEqualTo("290.00");
        assertThat(order.get("events").get(0).get("status").asText()).isEqualTo("CONFIRMATION_PENDING");
        String orderId = order.get("id").asText();

        JsonNode fetched = get(customer, "/api/v1/customer/orders/" + orderId);
        assertThat(fetched.get("id").asText()).isEqualTo(orderId);
        assertThat(fetched.get("eta").get("minutesLow").asInt())
                .isEqualTo(order.get("eta").get("minutesLow").asInt());
        assertThat(fetched.get("reward").get("earned").asInt()).isEqualTo(15);

        // The cart is cleared after the order is placed.
        JsonNode cart = get(customer, "/api/v1/customer/cart");
        assertThat(cart.get("lines")).isEmpty();
        assertThat(cart.get("checkoutAllowed").asBoolean()).isFalse();

        // Advance one step at a time to DELIVERED.
        JsonNode confirmed =
                post(customer, "/api/v1/customer/orders/" + orderId + "/status", Map.of("action", "confirm"));
        assertThat(confirmed.get("status").asText()).isEqualTo("ORDER_CONFIRMED");
        JsonNode assigned =
                post(customer, "/api/v1/customer/orders/" + orderId + "/status", Map.of("action", "assign-rider"));
        assertThat(assigned.get("status").asText()).isEqualTo("RIDER_ASSIGNED");
        JsonNode onTheWay =
                post(customer, "/api/v1/customer/orders/" + orderId + "/status", Map.of("action", "rider-on-the-way"));
        assertThat(onTheWay.get("status").asText()).isEqualTo("RIDER_ON_THE_WAY");
        JsonNode delivered =
                post(customer, "/api/v1/customer/orders/" + orderId + "/status", Map.of("action", "deliver"));
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");
        List<String> history = statuses(delivered);
        assertThat(history)
                .containsExactly(
                        "DELIVERED", "RIDER_ON_THE_WAY", "RIDER_ASSIGNED", "ORDER_CONFIRMED", "CONFIRMATION_PENDING");

        // A delivered order cannot move or be cancelled.
        ResponseEntity<JsonNode> replayed = rest.exchange(
                "/api/v1/customer/orders/" + orderId + "/status",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("action", "deliver"), bearer(customer)),
                JsonNode.class);
        assertThat(replayed.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        ResponseEntity<JsonNode> cancelled = rest.exchange(
                "/api/v1/customer/orders/" + orderId + "/cancel",
                HttpMethod.POST,
                new HttpEntity<>(bearer(customer)),
                JsonNode.class);
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // The order appears in my orders.
        JsonNode mine = get(customer, "/api/v1/customer/orders");
        assertThat(mine.get("orders")).hasSize(1);
        assertThat(mine.get("orders").get(0).get("id").asText()).isEqualTo(orderId);
    }

    @Test
    void aPendingOrderCanBeCancelled() throws Exception {
        JsonNode nearSession = verify("9822001923", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001924", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "ORD2");
        address(customerId);
        String customer = token(customerSession);

        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD2", "qty", 1));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "INSTANT"));
        JsonNode order = post(customer, "/api/v1/customer/cart/checkout");
        assertThat(order.get("deliveryType").asText()).isEqualTo("INSTANT");
        assertThat(order.get("instantFee").asText()).isEqualTo("25.00");
        assertThat(order.get("payable").asText()).isEqualTo("135.00");

        String orderId = order.get("id").asText();
        JsonNode cancelled = post(customer, "/api/v1/customer/orders/" + orderId + "/cancel");
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        List<String> history = statuses(cancelled);
        assertThat(history).containsExactly("CANCELLED", "CONFIRMATION_PENDING");
    }

    private void place(String pharmacyId, double latitude, double longitude) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE pharmacy SET verification_status = 'approved', accept_online_orders = TRUE, "
                    + "latitude = " + latitude + ", longitude = " + longitude + " WHERE id = '" + pharmacyId + "'");
        }
    }

    private void stock(String pharmacyId, String... productIds) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (String productId : productIds) {
                statement.execute(
                        "INSERT INTO inventory_product (pharmacy_id, product_id, name, reorder_level, online_mrp, online_price) VALUES ('"
                                + pharmacyId + "', '" + productId + "', '" + productId + "', 1, 100.00, 90.00)");
                statement.execute(
                        "INSERT INTO inventory_batch (pharmacy_id, product_id, batch_no, expiry, qty, rate, mrp) VALUES ('"
                                + pharmacyId + "', '" + productId + "', 'B1', '2099-01', 10, 10.00, 30.00)");
            }
        }
    }

    private void address(String accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    """
                    INSERT INTO customer_delivery_address (
                      id, account_id, label, line1, line2, city, pincode, latitude, longitude,
                      receiver_name, receiver_phone, selected, created_at, updated_at)
                    VALUES (
                      '00000000-0000-4000-8000-0000000000a1', '%s', 'home', '12 Residency Road', '',
                      'Bengaluru', '560001', 12.9716, 77.5946, 'Priya', '9845012345', TRUE, NOW(), NOW())
                    """
                            .formatted(accountId));
        }
    }

    private void pendingUpload(String accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    """
                    INSERT INTO prescription_upload (
                      id, account_id, object_key, content_type, file_name, status, created_at)
                    VALUES (
                      '%s', '%s', 'prescriptions/%s', 'application/pdf', 'rx.pdf', 'pending', NOW())
                    """
                            .formatted(RX_UPLOAD, accountId, RX_UPLOAD));
        }
    }

    private JsonNode put(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private JsonNode post(String token, String path) {
        return post(token, path, Map.of());
    }

    private JsonNode post(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private JsonNode get(String token, String path) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.GET, new HttpEntity<>(bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private static JsonNode orderLine(JsonNode order, String productId) {
        for (JsonNode line : order.get("lines")) {
            if (productId.equals(line.get("productId").asText())) {
                return line;
            }
        }
        throw new AssertionError(productId);
    }

    private static List<String> statuses(JsonNode order) {
        List<String> values = new ArrayList<>();
        order.get("events").forEach(event -> values.add(event.get("status").asText()));
        return values;
    }

    private JsonNode verify(String phone, String type, String purpose) {
        String code = send(phone, type, purpose);
        ResponseEntity<JsonNode> response = rest.exchange(
                "/auth/otp/verify",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("phone", phone, "accountType", type, "purpose", purpose, "code", code), json()),
                JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private String send(String phone, String type, String purpose) {
        ResponseEntity<JsonNode> response = rest.exchange(
                "/auth/otp/send",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("phone", phone, "accountType", type, "purpose", purpose), json()),
                JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String code = sms.latestCode("+91" + phone);
        assertThat(code).isNotBlank();
        return code;
    }

    private static String token(JsonNode session) {
        return session.get("accessToken").asText();
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = json();
        headers.setBearerAuth(token);
        return headers;
    }

    private static HttpHeaders json() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
