package in.medmate.pharmacy_server.cart;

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
class CartIT {

    private static final String RX_UPLOAD = "00000000-0000-4000-8000-000000000093";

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
                    VALUES ('CART1', 'Crocin Advance', 'Crocin', 25.50, true),
                           ('CART2', 'Vitamin Bottle', 'Vitamin', 40.00, false),
                           ('CART3', 'Empty Shelf', 'Empty', 15.00, false)
                    """);
        }
        sms.clear();
    }

    @Test
    void aCartRecommendsAStackQuotesTheCouponAndBlocksCheckoutUntilRxIsVerified() throws Exception {
        JsonNode nearSession = verify("9822001901", "pharmacy", "signup");
        JsonNode partialSession = verify("9822001902", "pharmacy", "signup");
        JsonNode farSession = verify("9822001903", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001904", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String partial = partialSession.get("account").get("pharmacyId").asText();
        String far = farSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        place(partial, 13.0200, 77.6200);
        place(far, 13.5000, 77.5946);
        stock(near, "CART1", "CART2");
        stock(partial, "CART1");
        stock(far, "CART1", "CART2");
        address(customerId);

        String pharmacyToken = token(nearSession);
        ResponseEntity<JsonNode> forbidden = rest.exchange(
                "/api/v1/customer/cart", HttpMethod.GET, new HttpEntity<>(bearer(pharmacyToken)), JsonNode.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        String customer = token(customerSession);
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART1", "qty", 2));
        JsonNode cart = put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART2", "qty", 1));
        assertThat(cart.get("notice").isNull()).isTrue();
        assertThat(cart.get("selectionSource").asText()).isEqualTo("recommended");
        assertThat(assigned(cart, "CART1")).isEqualTo(near);
        assertThat(assigned(cart, "CART2")).isEqualTo(near);
        assertThat(line(cart, "CART1").get("requiresPrescription").asBoolean()).isTrue();
        assertThat(line(cart, "CART2").get("requiresPrescription").asBoolean()).isFalse();
        assertThat(alternativeIds(cart, "CART1")).contains(near, partial).doesNotContain(far);
        assertThat(alternativeIds(cart, "CART2")).containsExactly(near);

        assertThat(cart.get("stacks")).hasSize(1);
        JsonNode stack = cart.get("stacks").get(0);
        assertThat(stack.get("rank").asInt()).isEqualTo(1);
        assertThat(stack.get("pharmacyCount").asInt()).isEqualTo(1);
        assertThat(stack.get("selected").asBoolean()).isTrue();
        assertThat(stack.get("estimatedTotal").asText()).isEqualTo("270.00");
        JsonNode nearInStack = pharmacyIn(stack, near);
        assertThat(nearInStack.get("assignedProductIds"))
                .extracting(JsonNode::asText)
                .containsExactly("CART1", "CART2");
        assertThat(nearInStack.get("deliveryCharge").get("amount").asText()).isEqualTo("0.00");

        assertThat(cart.get("prescription").get("required").asBoolean()).isTrue();
        assertThat(cart.get("prescription").get("items").get(0).get("status").asText())
                .isEqualTo("NOT_UPLOADED");
        assertThat(cart.get("checkoutAllowed").asBoolean()).isFalse();
        assertThat(blockers(cart)).contains("PRESCRIPTION_REQUIRED");
        assertThat(cart.get("paymentMethods").get(0).get("type").asText()).isEqualTo("COD");
        assertThat(cart.get("paymentMethods").get(0).get("enabled").asBoolean()).isTrue();
        assertThat(cart.get("paymentMethods").get(1).get("enabled").asBoolean()).isFalse();
        assertThat(cart.get("paymentMethods").get(1).get("reason").asText()).isEqualTo("COMING_SOON");
        assertThat(cart.get("deliveryTypes").get(0).get("type").asText()).isEqualTo("STANDARD");
        assertThat(cart.get("deliveryTypes").get(0).get("fee").asText()).isEqualTo("0.00");
        assertThat(cart.get("deliveryTypes").get(1).get("type").asText()).isEqualTo("INSTANT");
        assertThat(cart.get("deliveryTypes").get(1).get("fee").asText()).isEqualTo("25.00");
        assertThat(cart.get("totals").get("currency").asText()).isEqualTo("INR");
        assertThat(cart.get("totals").get("codFee").asText()).isEqualTo("0.00");
        assertThat(cart.get("totals").get("instantFee").asText()).isEqualTo("0.00");
        assertThat(blockers(cart)).contains("SELECT_PAYMENT_METHOD", "SELECT_DELIVERY_TYPE");

        JsonNode quoted = put(customer, "/api/v1/customer/cart/coupon", Map.of("code", "save50"));
        JsonNode nearQuoted = pharmacyIn(quoted.get("stacks").get(0), near);
        assertThat(nearQuoted.get("merchandise").asText()).isEqualTo("270.00");
        assertThat(nearQuoted.get("discount").asText()).isEqualTo("50.00");
        assertThat(nearQuoted.get("payable").asText()).isEqualTo("220.00");
        assertThat(quoted.get("totals").get("payable").asText()).isEqualTo("220.00");

        JsonNode chosen = put(customer, "/api/v1/customer/cart/pharmacies", Map.of("pharmacyIds", List.of(near)));
        assertThat(chosen.get("selectionSource").asText()).isEqualTo("chosen");
        assertThat(assigned(chosen, "CART1")).isEqualTo(near);

        JsonNode fallback = put(customer, "/api/v1/customer/cart/pharmacies", Map.of("pharmacyIds", List.of(partial)));
        assertThat(fallback.get("selectionSource").asText()).isEqualTo("recommended");
        assertThat(assigned(fallback, "CART2")).isEqualTo(near);
    }

    @Test
    void aCartSplitsTheStackWhenNoSinglePharmacyCoversEveryLine() throws Exception {
        JsonNode nearSession = verify("9822001905", "pharmacy", "signup");
        JsonNode partialSession = verify("9822001906", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001907", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String partial = partialSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        place(partial, 13.0200, 77.6200);
        stock(near, "CART1");
        stock(partial, "CART2");
        address(customerId);

        String customer = token(customerSession);
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART1", "qty", 1));
        JsonNode cart = put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART2", "qty", 1));

        assertThat(assigned(cart, "CART1")).isEqualTo(near);
        assertThat(assigned(cart, "CART2")).isEqualTo(partial);
        assertThat(cart.get("stacks")).hasSize(1);
        JsonNode stack = cart.get("stacks").get(0);
        assertThat(stack.get("pharmacyCount").asInt()).isEqualTo(2);
        assertThat(stack.get("estimatedTotal").asText()).isEqualTo("200.00");
        assertThat(pharmacyIn(stack, near).get("deliveryCharge").get("amount").asText())
                .isEqualTo("0.00");
        assertThat(pharmacyIn(stack, partial)
                        .get("deliveryCharge")
                        .get("amount")
                        .asText())
                .isEqualTo("20.00");
        assertThat(pharmacyIds(cart)).contains(near, partial);
    }

    @Test
    void aLineNoPharmacyCanCoverLeavesNoStacks() throws Exception {
        JsonNode nearSession = verify("9822001908", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001909", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "CART1");
        address(customerId);

        String customer = token(customerSession);
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART1", "qty", 1));
        JsonNode cart = put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART3", "qty", 1));

        assertThat(line(cart, "CART3").get("available").asBoolean()).isFalse();
        assertThat(cart.get("unfulfillableItems")).extracting(JsonNode::asText).containsExactly("CART3");
        assertThat(cart.get("stacks")).isEmpty();
        assertThat(blockers(cart)).contains("NO_STACK", "PRESCRIPTION_REQUIRED");
        assertThat(cart.get("checkoutAllowed").asBoolean()).isFalse();
    }

    @Test
    void anApprovedPrescriptionUnblocksCheckout() throws Exception {
        JsonNode nearSession = verify("9822001910", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001911", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String reviewerId = nearSession.get("account").get("id").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "CART1", "CART2");
        address(customerId);
        approvedUpload(customerId, reviewerId);

        String customer = token(customerSession);
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART1", "qty", 1));
        put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "STANDARD"));
        JsonNode cart = put(customer, "/api/v1/customer/cart/prescription", Map.of("prescriptionUploadId", RX_UPLOAD));

        assertThat(cart.get("prescriptionUploadId").asText()).isEqualTo(RX_UPLOAD);
        assertThat(cart.get("paymentMethod").asText()).isEqualTo("COD");
        assertThat(cart.get("deliveryType").asText()).isEqualTo("STANDARD");
        assertThat(cart.get("prescription").get("required").asBoolean()).isTrue();
        assertThat(cart.get("prescription").get("items").get(0).get("status").asText())
                .isEqualTo("VERIFIED");
        assertThat(cart.get("checkoutAllowed").asBoolean()).isTrue();
        assertThat(blockers(cart)).isEmpty();
    }

    @Test
    void onlyCodIsSelectableAndAddsItsFee() throws Exception {
        JsonNode nearSession = verify("9822001912", "pharmacy", "signup");
        JsonNode customerSession = verify("9822001913", "customer", "login");
        String near = nearSession.get("account").get("pharmacyId").asText();
        String customerId = customerSession.get("account").get("id").asText();
        place(near, 12.9800, 77.6000);
        stock(near, "CART1", "CART2");
        address(customerId);

        String customer = token(customerSession);
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART1", "qty", 2));
        put(customer, "/api/v1/customer/cart/lines", Map.of("productId", "CART2", "qty", 1));

        ResponseEntity<JsonNode> card = rest.exchange(
                "/api/v1/customer/cart/payment-method",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("type", "CARD"), bearer(customer)),
                JsonNode.class);
        assertThat(card.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(card.getBody().get("detail").asText()).isEqualTo("PAYMENT_METHOD_DISABLED");

        JsonNode cod = put(customer, "/api/v1/customer/cart/payment-method", Map.of("type", "COD"));
        assertThat(cod.get("totals").get("codFee").asText()).isEqualTo("20.00");
        assertThat(cod.get("totals").get("payable").asText()).isEqualTo("290.00");
        assertThat(cod.get("totals").get("taxTotal").asText()).isEqualTo("0.00");
        assertThat(cod.get("totals").get("platformFee").asText()).isEqualTo("0.00");

        JsonNode standard = put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "STANDARD"));
        assertThat(standard.get("deliveryType").asText()).isEqualTo("STANDARD");
        assertThat(standard.get("totals").get("instantFee").asText()).isEqualTo("0.00");
        assertThat(standard.get("totals").get("payable").asText()).isEqualTo("290.00");

        JsonNode instant = put(customer, "/api/v1/customer/cart/delivery-type", Map.of("type", "INSTANT"));
        assertThat(instant.get("deliveryType").asText()).isEqualTo("INSTANT");
        assertThat(instant.get("totals").get("instantFee").asText()).isEqualTo("25.00");
        assertThat(instant.get("totals").get("payable").asText()).isEqualTo("315.00");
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
                      '00000000-0000-4000-8000-000000000091', '%s', 'home', '12 Residency Road', '',
                      'Bengaluru', '560001', 12.9716, 77.5946, 'Priya', '9845012345', TRUE, NOW(), NOW())
                    """
                            .formatted(accountId));
            statement.execute(
                    """
                    INSERT INTO coupon (
                      id, code, title, discount_type, discount_value, pharmacy_scope, active,
                      banner_key, banner_content_type, created_at, updated_at)
                    VALUES (
                      '00000000-0000-4000-8000-000000000092', 'SAVE50', 'Save 50', 'flat', 50.00, 'all', TRUE,
                      'banner', 'image/png', NOW(), NOW())
                    """);
        }
    }

    private void approvedUpload(String accountId, String reviewerId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    """
                    INSERT INTO prescription_upload (
                      id, account_id, object_key, content_type, file_name, status,
                      reviewer_account_id, reviewed_at, created_at)
                    VALUES (
                      '%s', '%s', 'prescriptions/%s', 'application/pdf', 'rx.pdf', 'approved',
                      '%s', NOW(), NOW())
                    """
                            .formatted(RX_UPLOAD, accountId, RX_UPLOAD, reviewerId));
        }
    }

    private JsonNode put(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private static String assigned(JsonNode cart, String productId) {
        return line(cart, productId).get("assignedPharmacyId").asText();
    }

    private static JsonNode line(JsonNode cart, String productId) {
        for (JsonNode line : cart.get("lines")) {
            if (productId.equals(line.get("productId").asText())) {
                return line;
            }
        }
        throw new AssertionError(productId);
    }

    private static JsonNode pharmacyIn(JsonNode stack, String pharmacyId) {
        for (JsonNode pharmacy : stack.get("pharmacies")) {
            if (pharmacyId.equals(pharmacy.get("pharmacyId").asText())) {
                return pharmacy;
            }
        }
        throw new AssertionError(pharmacyId);
    }

    private static List<String> pharmacyIds(JsonNode cart) {
        List<String> ids = new ArrayList<>();
        cart.get("pharmacies")
                .forEach(pharmacy -> ids.add(pharmacy.get("pharmacyId").asText()));
        return ids;
    }

    private static List<String> blockers(JsonNode cart) {
        List<String> ids = new ArrayList<>();
        cart.get("checkoutBlockers").forEach(blocker -> ids.add(blocker.asText()));
        return ids;
    }

    private static List<String> alternativeIds(JsonNode cart, String productId) {
        List<String> ids = new ArrayList<>();
        line(cart, productId)
                .get("alternatives")
                .forEach(offer -> ids.add(offer.get("pharmacyId").asText()));
        return ids;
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
