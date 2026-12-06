package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.catalog.CatalogDatabase;
import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import java.net.URI;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("identity-it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OfferTrackingIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        CatalogDatabase.register(registry);
        registry.add("medmate.tracking.heartbeat-seconds", () -> "1");
        registry.add("medmate.cart.fees.tax-total", () -> "0.00");
        registry.add("medmate.cart.fees.platform-fee", () -> "0.00");
        registry.add("medmate.cart.fees.handling-fee", () -> "0.00");
        registry.add("medmate.cart.fees.cod-fee", () -> "0.00");
        registry.add("medmate.cart.fees.instant-fee", () -> "0.00");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private in.medmate.pharmacy_server.identity.sms.RecordingSmsSender sms;

    @Autowired
    private javax.sql.DataSource dataSource;

    @Autowired
    @Qualifier("catalogDataSource")
    private javax.sql.DataSource catalogDataSource;

    @Autowired
    private RiderLive live;

    @MockitoBean
    private RoadMatrix roads;

    private final CountDownLatch mapsEntered = new CountDownLatch(1);
    private CountDownLatch mapsRelease = new CountDownLatch(0);

    @BeforeEach
    void reset() throws Exception {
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
                    VALUES ('ORD2', 'Vitamin Bottle', 'Vitamin', 40.00, false)
                    """);
        }
        sms.clear();
        when(roads.driving(any(), any())).thenAnswer(invocation -> {
            mapsEntered.countDown();
            mapsRelease.await(8, TimeUnit.SECONDS);
            return Optional.empty();
        });
    }

    @Test
    void onlyTheNearRiderIsOfferedAndAcceptReturnsBeforeMaps() throws Exception {
        mapsRelease = new CountDownLatch(1);
        Ready ready = readyOrder();
        long started = System.nanoTime();
        JsonNode accepted = post(
                ready.pharmacy(),
                "/api/v1/pharmacy/online-orders/" + ready.orderId() + "/decision",
                java.util.Map.of("decision", "accept"));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(2));
        assertThat(accepted.get("status").asText()).isEqualTo("ASSIGNING_RIDER");
        assertThat(offerExists(ready.orderId())).isTrue();
        assertThat(mapsEntered.await(5, TimeUnit.SECONDS)).isTrue();
        mapsRelease.countDown();
        String offered = awaitOffered(ready.orderId());
        assertThat(offered).contains(ready.nearRider());
        assertThat(offered).doesNotContain(ready.farRider());
    }

    @Test
    void aSecondActiveOrderIsTheSameConflict() throws Exception {
        Ready ready = readyOrder();
        String first = accept(ready);
        put(ready.customer(), "/api/v1/customer/cart/lines", java.util.Map.of("productId", "ORD2", "qty", 1));
        put(ready.customer(), "/api/v1/customer/cart/payment-method", java.util.Map.of("type", "COD"));
        put(ready.customer(), "/api/v1/customer/cart/delivery-type", java.util.Map.of("type", "STANDARD"));
        JsonNode second = post(ready.customer(), "/api/v1/customer/cart/checkout");
        post(
                ready.pharmacy(),
                "/api/v1/pharmacy/online-orders/" + second.get("id").asText() + "/decision",
                java.util.Map.of("decision", "accept"));
        post(ready.nearToken(), "/api/v1/rider/orders/" + first + "/claim");
        ResponseEntity<String> conflict = rest.exchange(
                "/api/v1/rider/orders/" + second.get("id").asText() + "/claim",
                HttpMethod.POST,
                new HttpEntity<>(bearer(ready.nearToken())),
                String.class);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).contains("already claimed");
    }

    @Test
    void aBusyRiderCannotGoOffline() throws Exception {
        Ready ready = readyOrder();
        String accepted = accept(ready);
        post(ready.nearToken(), "/api/v1/rider/orders/" + accepted + "/claim");
        awaitActive(ready.nearRider(), accepted);
        ResponseEntity<String> blocked = rest.exchange(
                "/api/v1/rider/presence",
                HttpMethod.POST,
                new HttpEntity<>(java.util.Map.of("online", false), bearer(ready.nearToken())),
                String.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(blocked.getBody()).contains("Your ride is in progress");
        assertThat(get(ready.nearToken(), "/api/v1/rider/profile").get("online").asBoolean())
                .isTrue();

        post(ready.nearToken(), "/api/v1/rider/orders/" + accepted + "/arrived");
        post(ready.nearToken(), "/api/v1/rider/orders/" + accepted + "/on-the-way");
        deliver(ready.nearToken(), accepted);
        awaitIdle(ready.nearRider());
        JsonNode offline = post(ready.nearToken(), "/api/v1/rider/presence", java.util.Map.of("online", false));
        assertThat(offline.get("online").asBoolean()).isFalse();
    }

    @Test
    void theCustomerTracksTheRiderUntilDelivery() throws Exception {
        Ready ready = readyOrder();
        String accepted = accept(ready);
        JsonNode claimed = post(ready.nearToken(), "/api/v1/rider/orders/" + accepted + "/claim");
        assertThat(claimed.get("status").asText()).isEqualTo("RIDER_ASSIGNED");
        awaitActive(ready.nearRider(), ready.orderId());

        Socket socket = open();
        socket.session.sendMessage(new TextMessage("{\"type\":\"auth\",\"accessToken\":\"" + ready.customer() + "\"}"));
        assertThat(socket.messages.poll(3, TimeUnit.SECONDS)).contains("ready");
        socket.session.sendMessage(new TextMessage("{\"type\":\"subscribe\",\"orderId\":\"" + ready.orderId() + "\"}"));
        assertThat(socket.messages.poll(3, TimeUnit.SECONDS)).contains("subscribed");
        Thread.sleep(2100);
        post(
                ready.nearToken(),
                "/api/v1/rider/location",
                java.util.Map.of("latitude", 12.9802, "longitude", 77.6002, "heading", 90));
        assertThat(await(socket, "fix", 5)).contains("\"latitude\":12.9802");
        assertThat(await(socket, "heartbeat", 5)).contains("heartbeat");
        JsonNode tracking = get(ready.customer(), "/api/v1/orders/" + ready.orderId() + "/tracking");
        assertThat(tracking.get("status").asText()).isEqualTo("RIDER_ASSIGNED");
        assertThat(tracking.get("latitude").asDouble()).isEqualTo(12.9802);
        post(ready.nearToken(), "/api/v1/rider/orders/" + ready.orderId() + "/arrived");
        post(ready.nearToken(), "/api/v1/rider/orders/" + ready.orderId() + "/on-the-way");
        deliver(ready.nearToken(), ready.orderId());
        assertThat(await(socket, "delivered", 5)).contains("delivered");
        socket.session.close();
    }

    private JsonNode deliver(String token, String orderId) throws Exception {
        Thread.sleep(2100);
        post(token, "/api/v1/rider/location", java.util.Map.of("latitude", 12.9716, "longitude", 77.5946));
        post(token, "/api/v1/rider/orders/" + orderId + "/arrived-customer");
        markPaid(orderId);
        return post(
                token,
                "/api/v1/rider/orders/" + orderId + "/deliver",
                java.util.Map.of("otp", deliveryOtp(orderId), "receiver", "customer"));
    }

    private void markPaid(String orderId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE customer_order SET payment_status = 'PAID' WHERE id = '" + orderId + "'");
        }
    }

    private String deliveryOtp(String orderId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(
                        "SELECT delivery_otp FROM customer_order WHERE id = '" + orderId + "'")) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

    private String accept(Ready ready) {
        JsonNode accepted = post(
                ready.pharmacy(),
                "/api/v1/pharmacy/online-orders/" + ready.orderId() + "/decision",
                java.util.Map.of("decision", "accept"));
        assertThat(accepted.get("status").asText()).isEqualTo("ASSIGNING_RIDER");
        return ready.orderId();
    }

    private Ready readyOrder() throws Exception {
        JsonNode pharmacySession = verify("9822001941", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001942", "customer", "login");
        JsonNode nearSession = verify("9822001943", "rider", "login");
        JsonNode farSession = verify("9822001944", "rider", "login");
        String pharmacyId = pharmacySession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        String nearId = nearSession.get("account").get("id").asText();
        String farId = farSession.get("account").get("id").asText();
        place(pharmacyId, 12.9800, 77.6000);
        stock(pharmacyId);
        address(customerId);
        String pharmacy = token(pharmacySession);
        String customer = token(customerSession);
        String near = token(nearSession);
        String far = token(farSession);
        approve(near, nearId);
        approve(far, farId);
        post(near, "/api/v1/rider/location", java.util.Map.of("latitude", 12.9801, "longitude", 77.6001));
        post(far, "/api/v1/rider/location", java.util.Map.of("latitude", 19.0760, "longitude", 72.8777));
        put(customer, "/api/v1/customer/cart/lines", java.util.Map.of("productId", "ORD2", "qty", 1));
        put(customer, "/api/v1/customer/cart/payment-method", java.util.Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", java.util.Map.of("type", "STANDARD"));
        JsonNode order = post(customer, "/api/v1/customer/cart/checkout");
        return new Ready(
                pharmacy, customer, near, nearId, farId, order.get("id").asText());
    }

    private void approve(String token, String accountId) throws SQLException {
        get(token, "/api/v1/rider/profile");
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    "UPDATE rider_profile SET verification_status = 'approved' WHERE account_id = '" + accountId + "'");
        }
        post(token, "/api/v1/rider/presence", java.util.Map.of("online", true));
    }

    private void awaitActive(String riderId, String orderId) throws InterruptedException {
        UUID rider = UUID.fromString(riderId);
        UUID order = UUID.fromString(orderId);
        for (int i = 0; i < 40 && !order.equals(live.activeOrder(rider)); i++) {
            Thread.sleep(50);
        }
        assertThat(live.activeOrder(rider)).isEqualTo(order);
    }

    private void awaitIdle(String riderId) throws InterruptedException {
        UUID rider = UUID.fromString(riderId);
        for (int i = 0; i < 40 && live.activeOrder(rider) != null; i++) {
            Thread.sleep(50);
        }
        assertThat(live.activeOrder(rider)).isNull();
    }

    private boolean offerExists(String orderId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery("SELECT 1 FROM order_offers WHERE order_id = '" + orderId + "'")) {
            return rows.next();
        }
    }

    private String awaitOffered(String orderId) throws Exception {
        for (int i = 0; i < 40; i++) {
            try (Connection connection = dataSource.getConnection();
                    Statement statement = connection.createStatement();
                    ResultSet rows = statement.executeQuery(
                            "SELECT array_to_string(offered_rider_ids, ',') FROM order_offers WHERE order_id = '"
                                    + orderId + "'")) {
                if (rows.next()) {
                    String offered = rows.getString(1);
                    if (offered != null && !offered.isBlank()) {
                        return offered;
                    }
                }
            }
            Thread.sleep(100);
        }
        return "";
    }

    private static String await(Socket socket, String type, int seconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < deadline) {
            String message = socket.messages.poll(200, TimeUnit.MILLISECONDS);
            if (message != null && message.contains(type)) {
                return message;
            }
        }
        throw new AssertionError("missing " + type);
    }

    private void place(String pharmacyId, double latitude, double longitude) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE pharmacy SET verification_status = 'approved', accept_online_orders = TRUE, "
                    + "latitude = " + latitude + ", longitude = " + longitude + " WHERE id = '" + pharmacyId + "'");
        }
    }

    private void stock(String pharmacyId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    "INSERT INTO inventory_product (pharmacy_id, product_id, name, reorder_level, online_mrp, online_price) VALUES ('"
                            + pharmacyId + "', 'ORD2', 'ORD2', 1, 100.00, 90.00)");
            statement.execute(
                    "INSERT INTO inventory_batch (pharmacy_id, product_id, batch_no, expiry, qty, rate, mrp, gst) VALUES ('"
                            + pharmacyId + "', 'ORD2', 'B1', '2099-01', 10, 10.00, 30.00, 12)");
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

    private Socket open() throws Exception {
        Socket socket = new Socket();
        socket.session = new StandardWebSocketClient()
                .execute(socket, null, new URI("ws://127.0.0.1:" + port + "/orders/track"))
                .get(3, TimeUnit.SECONDS);
        return socket;
    }

    private JsonNode put(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private JsonNode post(String token, String path) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.POST, new HttpEntity<>(bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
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

    private JsonNode verify(String phone, String type, String purpose) {
        String code = send(phone, type, purpose);
        ResponseEntity<JsonNode> response = rest.exchange(
                "/auth/otp/verify",
                HttpMethod.POST,
                new HttpEntity<>(
                        java.util.Map.of("phone", phone, "accountType", type, "purpose", purpose, "code", code),
                        json()),
                JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private String send(String phone, String type, String purpose) {
        ResponseEntity<JsonNode> response = rest.exchange(
                "/auth/otp/send",
                HttpMethod.POST,
                new HttpEntity<>(java.util.Map.of("phone", phone, "accountType", type, "purpose", purpose), json()),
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

    private record Ready(
            String pharmacy, String customer, String nearToken, String nearRider, String farRider, String orderId) {}

    private static final class Socket extends TextWebSocketHandler {
        private WebSocketSession session;
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            messages.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {}
    }
}
