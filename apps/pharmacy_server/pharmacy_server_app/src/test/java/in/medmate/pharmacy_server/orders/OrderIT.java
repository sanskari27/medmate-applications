package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.catalog.CatalogDatabase;
import java.math.BigDecimal;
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
    void rxOrderMovesThroughAdminPharmacyAndRider() throws Exception {
        JsonNode nearSession = verify("9822001921", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001922", "customer", "login");
        JsonNode adminSession = verify("9822001925", "admin", "login", true);
        JsonNode riderSession = verify("9822001926", "rider", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "ORD1", "ORD2");
        address(customerId);
        pendingUpload(customerId);
        String customer = token(customerSession);
        String pharmacy = token(nearSession);
        String admin = token(adminSession);
        String rider = token(riderSession);

        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD1", "qty", 2));
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD2", "qty", 1));
        put(customer, "/api/v1/customer/cart/prescription", Map.of("prescriptionUploadId", RX_UPLOAD));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "STANDARD"));

        JsonNode order = post(customer, "/api/v1/customer/cart/checkout");
        assertThat(order.get("status").asText()).isEqualTo("PRESCRIPTION_PENDING");
        assertThat(order.get("deliveryOtp").asText()).matches("\\d{4}");
        assertThat(order.get("customer").get("phone").asText()).endsWith("9822001922");
        String orderId = order.get("id").asText();
        String deliveryOtp = order.get("deliveryOtp").asText();

        ResponseEntity<JsonNode> customerAdvance = rest.exchange(
                "/api/v1/customer/orders/" + orderId + "/status",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("action", "confirm"), bearer(customer)),
                JsonNode.class);
        assertThat(customerAdvance.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        JsonNode adminQueue = get(admin, "/api/v1/admin/order-prescriptions?status=pending");
        assertThat(adminQueue.get("orders")).hasSize(1);
        JsonNode adminApproved = post(
                admin, "/api/v1/admin/order-prescriptions/" + orderId + "/decision", Map.of("decision", "approve"));
        assertThat(adminApproved.get("status").asText()).isEqualTo("CONFIRMATION_PENDING");

        JsonNode online = get(pharmacy, "/api/v1/pharmacy/online-orders");
        assertThat(online.get("orders")).hasSize(1);
        JsonNode accepted =
                post(pharmacy, "/api/v1/pharmacy/online-orders/" + orderId + "/decision", Map.of("decision", "accept"));
        assertThat(accepted.get("status").asText()).isEqualTo("ASSIGNING_RIDER");
        assertThat(accepted.hasNonNull("deliveryOtp")).isFalse();

        JsonNode sales = get(pharmacy, "/pharmacy/sales");
        assertThat(sales.get("sales")).isNotEmpty();
        JsonNode onlineSale = null;
        for (JsonNode row : sales.get("sales")) {
            if ("online".equals(row.path("channel").asText())) {
                onlineSale = row;
                break;
            }
        }
        assertThat(onlineSale).isNotNull();
        assertThat(onlineSale.get("type").asText()).isEqualTo("sale");
        assertThat(onlineSale.get("channel").asText()).isEqualTo("online");
        assertThat(onlineSale.get("patientPhone").asText()).isEqualTo("9822001922");
        assertThat(onlineSale.get("amount").asText())
                .isEqualTo(order.get("payable").asText());
        assertThat(onHand(near, "ORD1")).isEqualTo(8);
        assertThat(onHand(near, "ORD2")).isEqualTo(9);

        JsonNode claimed = post(rider, "/api/v1/rider/orders/" + orderId + "/claim");
        assertThat(claimed.get("status").asText()).isEqualTo("RIDER_ASSIGNED");
        assertThat(claimed.hasNonNull("deliveryOtp")).isFalse();
        assertThat(claimed.get("riderAccountId").asText())
                .isEqualTo(riderSession.get("account").get("id").asText());
        String riderId = riderSession.get("account").get("id").asText();
        get(rider, "/api/v1/rider/profile");
        approveRider(riderId);
        post(rider, "/api/v1/rider/presence", Map.of("online", true));
        post(rider, "/api/v1/rider/location", Map.of("latitude", 12.9900, "longitude", 77.6000));
        ResponseEntity<String> tooFar = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/arrived",
                HttpMethod.POST,
                new HttpEntity<>(bearer(rider)),
                String.class);
        assertThat(tooFar.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(tooFar.getBody()).contains("100 metres");
        assertThat(get(rider, "/api/v1/rider/orders/" + orderId).get("status").asText())
                .isEqualTo("RIDER_ASSIGNED");
        Thread.sleep(2100);
        post(rider, "/api/v1/rider/location", Map.of("latitude", 12.9800, "longitude", 77.6000));
        JsonNode arrived = post(rider, "/api/v1/rider/orders/" + orderId + "/arrived");
        assertThat(arrived.get("status").asText()).isEqualTo("RIDER_ARRIVED_PHARMACY");
        JsonNode onTheWay = post(rider, "/api/v1/rider/orders/" + orderId + "/on-the-way");
        assertThat(onTheWay.get("status").asText()).isEqualTo("RIDER_ON_THE_WAY");
        ResponseEntity<String> awayFromCustomer = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/arrived-customer",
                HttpMethod.POST,
                new HttpEntity<>(bearer(rider)),
                String.class);
        assertThat(awayFromCustomer.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(awayFromCustomer.getBody()).contains("100 metres of the customer");
        assertThat(get(rider, "/api/v1/rider/orders/" + orderId).get("status").asText())
                .isEqualTo("RIDER_ON_THE_WAY");
        Thread.sleep(2100);
        post(rider, "/api/v1/rider/location", Map.of("latitude", 12.9716, "longitude", 77.5946));
        JsonNode atCustomer = post(rider, "/api/v1/rider/orders/" + orderId + "/arrived-customer");
        assertThat(atCustomer.get("status").asText()).isEqualTo("RIDER_ARRIVED_CUSTOMER");
        String wrongCode = "0000".equals(deliveryOtp) ? "0001" : "0000";
        ResponseEntity<String> wrongCheck = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/delivery-otp",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("otp", wrongCode), bearer(rider)),
                String.class);
        assertThat(wrongCheck.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(wrongCheck.getBody()).contains("Delivery OTP is incorrect");
        assertThat(get(rider, "/api/v1/rider/orders/" + orderId).get("status").asText())
                .isEqualTo("RIDER_ARRIVED_CUSTOMER");
        JsonNode checked = post(rider, "/api/v1/rider/orders/" + orderId + "/delivery-otp", Map.of("otp", deliveryOtp));
        assertThat(checked.get("status").asText()).isEqualTo("RIDER_ARRIVED_CUSTOMER");
        ResponseEntity<String> wrongOtp = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/deliver",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("otp", wrongCode), bearer(rider)),
                String.class);
        assertThat(wrongOtp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(wrongOtp.getBody()).contains("Delivery OTP is incorrect");
        ResponseEntity<String> noReceiver = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/deliver",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("otp", deliveryOtp), bearer(rider)),
                String.class);
        assertThat(noReceiver.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(noReceiver.getBody()).contains("Say who received the parcel");
        ResponseEntity<String> namelessFamily = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/deliver",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("otp", deliveryOtp, "receiver", "family", "receiverName", "  "), bearer(rider)),
                String.class);
        assertThat(namelessFamily.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(namelessFamily.getBody()).contains("Name is required");
        ResponseEntity<String> unpaid = rest.exchange(
                "/api/v1/rider/orders/" + orderId + "/deliver",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("otp", deliveryOtp, "receiver", "family", "receiverName", "Ravi Kumar"), bearer(rider)),
                String.class);
        assertThat(unpaid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unpaid.getBody()).contains("Collect the payment before completing the order");
        assertThat(get(rider, "/api/v1/rider/orders/" + orderId).get("status").asText())
                .isEqualTo("RIDER_ARRIVED_CUSTOMER");
        markPaid(orderId);
        JsonNode delivered = post(
                rider,
                "/api/v1/rider/orders/" + orderId + "/deliver",
                Map.of("otp", deliveryOtp, "receiver", "family", "receiverName", "  Ravi  Kumar "));
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");
        assertThat(delivered.get("handedTo").asText()).isEqualTo("family");
        assertThat(delivered.get("handedToName").asText()).isEqualTo("Ravi Kumar");
        assertThat(statuses(delivered))
                .containsExactly(
                        "DELIVERED",
                        "RIDER_ARRIVED_CUSTOMER",
                        "RIDER_ON_THE_WAY",
                        "RIDER_ARRIVED_PHARMACY",
                        "RIDER_ASSIGNED",
                        "ASSIGNING_RIDER",
                        "CONFIRMATION_PENDING",
                        "PRESCRIPTION_PENDING");
    }

    @Test
    void nonRxOrderStartsAtConfirmationAndCanBeCancelled() throws Exception {
        JsonNode nearSession = verify("9822001923", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001924", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "ORD2");
        address(customerId);
        String customer = token(customerSession);
        String pharmacy = token(nearSession);

        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD2", "qty", 1));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "INSTANT"));
        JsonNode order = post(customer, "/api/v1/customer/cart/checkout");
        assertThat(order.get("status").asText()).isEqualTo("CONFIRMATION_PENDING");
        assertThat(order.get("instantFee").asText()).isEqualTo("25.00");

        String orderId = order.get("id").asText();
        JsonNode rejected = post(
                pharmacy,
                "/api/v1/pharmacy/online-orders/" + orderId + "/decision",
                Map.of("decision", "reject", "reason", "Out of stock"));
        assertThat(rejected.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(rejected.get("statusNote").asText()).isEqualTo("Out of stock");
    }

    @Test
    void aMultiPharmacyCheckoutBecomesOneOrderPerPharmacy() throws Exception {
        JsonNode nearSession = verify("9822001931", "pharmacy", "signup");
        JsonNode farSession = verify("9822001932", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001933", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String far = farSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        place(far, 13.0200, 77.6200);
        stock(near, "ORD2");
        stock(far, "ORD1");
        address(customerId);
        pendingUpload(customerId);
        String customer = token(customerSession);
        String nearPharmacy = token(nearSession);

        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD2", "qty", 1));
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "ORD1", "qty", 1));
        put(customer, "/api/v1/customer/cart/prescription", Map.of("prescriptionUploadId", RX_UPLOAD));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        JsonNode cart = put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "STANDARD"));

        post(customer, "/api/v1/customer/cart/checkout");
        JsonNode listed = get(customer, "/api/v1/customer/orders");
        assertThat(listed.get("orders")).hasSize(2);
        assertThat(listed.get("stats").get("orders").asInt()).isEqualTo(2);
        assertThat(listed.get("stats").get("active").asInt()).isEqualTo(2);

        BigDecimal payable = BigDecimal.ZERO;
        String confirmationId = null;
        String prescriptionId = null;
        for (JsonNode order : listed.get("orders")) {
            assertThat(order.get("pharmacies")).hasSize(1);
            assertThat(order.get("lines")).hasSize(1);
            assertThat(order.get("checkoutOrderIds")).hasSize(2);
            payable = payable.add(new BigDecimal(order.get("payable").asText()));
            if ("CONFIRMATION_PENDING".equals(order.get("status").asText())) {
                confirmationId = order.get("id").asText();
                assertThat(order.get("pharmacies").get(0).get("pharmacyId").asText())
                        .isEqualTo(near);
            }
            if ("PRESCRIPTION_PENDING".equals(order.get("status").asText())) {
                prescriptionId = order.get("id").asText();
                assertThat(order.get("pharmacies").get(0).get("pharmacyId").asText())
                        .isEqualTo(far);
            }
        }
        assertThat(payable)
                .isEqualByComparingTo(cart.get("totals").get("payable").asText());
        assertThat(confirmationId).isNotBlank();
        assertThat(prescriptionId).isNotBlank();

        JsonNode rejected = post(
                nearPharmacy,
                "/api/v1/pharmacy/online-orders/" + confirmationId + "/decision",
                Map.of("decision", "reject", "reason", "Out of stock"));
        assertThat(rejected.get("status").asText()).isEqualTo("CANCELLED");

        JsonNode remaining = get(customer, "/api/v1/customer/orders/" + prescriptionId);
        assertThat(remaining.get("status").asText()).isEqualTo("PRESCRIPTION_PENDING");
        JsonNode after = get(customer, "/api/v1/customer/orders");
        assertThat(after.get("stats").get("active").asInt()).isEqualTo(1);
    }

    @Test
    void aPendingOrderCanBeCancelledByCustomer() throws Exception {
        JsonNode nearSession = verify("9822001927", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001928", "customer", "login");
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
        String orderId = order.get("id").asText();
        JsonNode activeList = get(customer, "/api/v1/customer/orders");
        assertThat(activeList.get("stats").get("orders").asInt()).isEqualTo(1);
        assertThat(activeList.get("stats").get("active").asInt()).isEqualTo(1);
        assertThat(activeList.get("stats").get("spentOnDelivered").asText()).isEqualTo("0.00");

        JsonNode cancelled = post(customer, "/api/v1/customer/orders/" + orderId + "/cancel");
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(statuses(cancelled)).containsExactly("CANCELLED", "CONFIRMATION_PENDING");

        JsonNode cancelledList = get(customer, "/api/v1/customer/orders");
        assertThat(cancelledList.get("stats").get("orders").asInt()).isEqualTo(1);
        assertThat(cancelledList.get("stats").get("active").asInt()).isEqualTo(0);
        assertThat(cancelledList.get("stats").get("spentOnDelivered").asText()).isEqualTo("0.00");
    }

    private void markPaid(String orderId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE customer_order SET payment_status = 'PAID' WHERE id = '" + orderId + "'");
        }
    }

    private void approveRider(String accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    "UPDATE rider_profile SET verification_status = 'approved' WHERE account_id = '" + accountId + "'");
        }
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
                        "INSERT INTO inventory_batch (pharmacy_id, product_id, batch_no, expiry, qty, rate, mrp, gst) VALUES ('"
                                + pharmacyId + "', '" + productId + "', 'B1', '2099-01', 10, 10.00, 30.00, 12)");
            }
        }
    }

    private int onHand(String pharmacyId, String productId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                var result = statement.executeQuery("SELECT qty FROM inventory_batch WHERE pharmacy_id = '" + pharmacyId
                        + "' AND product_id = '" + productId + "' AND batch_no = 'B1'")) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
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

    private static List<String> statuses(JsonNode order) {
        List<String> values = new ArrayList<>();
        order.get("events").forEach(event -> values.add(event.get("status").asText()));
        return values;
    }

    private JsonNode verify(String phone, String type, String purpose) {
        return verify(phone, type, purpose, false);
    }

    private JsonNode verify(String phone, String type, String purpose, boolean bootstrap) {
        if (bootstrap) {
            HttpHeaders headers = json();
            headers.setBearerAuth("test-bootstrap");
            ResponseEntity<JsonNode> created = rest.exchange(
                    "/auth/admin-bootstrap",
                    HttpMethod.POST,
                    new HttpEntity<>(Map.of("phone", phone), headers),
                    JsonNode.class);
            assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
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
