package in.medmate.pharmacy_server.requests;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.catalog.CatalogDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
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
class MedicineRequestIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        CatalogDatabase.register(registry);
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private in.medmate.pharmacy_server.identity.sms.RecordingSmsSender sms;

    @Autowired
    private DataSource dataSource;

    @Autowired
    @Qualifier("catalogDataSource")
    private DataSource catalogDataSource;

    @BeforeEach
    void reset() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE account, otp_challenge CASCADE");
        }
        try (Connection connection = catalogDataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE drugs, otc_fmcg CASCADE");
            statement.execute(
                    """
                    INSERT INTO drugs (product_id, product_name, display_name, mrp, prescription_required)
                    VALUES ('IN1', 'Crocin Advance', 'Crocin', 25.50, true)
                    """);
            statement.execute(
                    """
                    INSERT INTO drugs (product_id, product_name, display_name, mrp, prescription_required)
                    VALUES ('OUT1', 'Missing Stock', 'Missing', 10.00, false)
                    """);
        }
        sms.clear();
    }

    @Test
    void aPharmacistCompletesOrRejectsACustomerRequest() throws Exception {
        JsonNode pharmacy = verify("9822001910", "pharmacy", "signup", false);
        stock(pharmacy.get("account").get("pharmacyId").asText());
        JsonNode customerSession = verify("9822001911", "customer", "login", false);
        String customer = token(customerSession);
        String customerId = customerSession.get("account").get("id").asText();
        String addressId = address(customerId);
        String admin = token(verify("9822001912", "admin", "login", true));
        String pharmacist = tokenForStaff(admin, "9822001913", List.of("pharmacist"));
        String sales = tokenForStaff(admin, "9822001914", List.of("sales"));

        ResponseEntity<JsonNode> blocked = rest.exchange(
                "/api/v1/medicine-requests", HttpMethod.GET, new HttpEntity<>(bearer(sales)), JsonNode.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        Map<String, Object> body = Map.of(
                "name",
                "Thyronorm 50",
                "qty",
                1,
                "prescription",
                "unsure",
                "timing",
                "scheduled",
                "neededAt",
                Instant.now().plus(2, ChronoUnit.DAYS).toString(),
                "addressId",
                addressId,
                "phone",
                "9845012345",
                "note",
                "Travelling");
        JsonNode created =
                exchange(customer, HttpMethod.POST, "/api/v1/customer/medicine-requests", body, HttpStatus.CREATED);
        assertThat(created.get("status").asText()).isEqualTo("pending");
        assertThat(created.get("phone").asText()).isEqualTo("+919845012345");
        assertThat(created.get("addressLine").asText()).contains("Home");
        String id = created.get("id").asText();

        JsonNode rejected = exchange(
                pharmacist,
                HttpMethod.POST,
                "/api/v1/medicine-requests/" + id + "/decision",
                Map.of("decision", "reject", "reason", "Not available"),
                HttpStatus.OK);
        assertThat(rejected.get("status").asText()).isEqualTo("rejected");

        ResponseEntity<JsonNode> closed = rest.exchange(
                "/api/v1/customer/medicine-requests/" + id + "/cancel",
                HttpMethod.POST,
                new HttpEntity<>(bearer(customer)),
                JsonNode.class);
        assertThat(closed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        JsonNode again = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/medicine-requests",
                Map.of(
                        "name",
                        "Crocin",
                        "qty",
                        2,
                        "prescription",
                        "not_required",
                        "timing",
                        "asap",
                        "addressId",
                        addressId,
                        "phone",
                        "+919845012345"),
                HttpStatus.CREATED);
        String openId = again.get("id").asText();
        ResponseEntity<JsonNode> missingMedicine = rest.exchange(
                "/api/v1/medicine-requests/" + openId + "/decision",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("decision", "complete"), bearer(pharmacist)),
                JsonNode.class);
        assertThat(missingMedicine.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missingMedicine.getBody().get("detail").asText()).isEqualTo("Choose a medicine");

        JsonNode medicines = exchange(
                pharmacist, HttpMethod.GET, "/api/v1/medicine-requests/medicines?q=crocin", null, HttpStatus.OK);
        assertThat(medicines.get("medicines")).hasSize(1);
        assertThat(medicines.get("medicines").get(0).get("productId").asText()).isEqualTo("IN1");

        ResponseEntity<JsonNode> unstocked = rest.exchange(
                "/api/v1/medicine-requests/" + openId + "/decision",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("decision", "complete", "productId", "OUT1"), bearer(pharmacist)),
                JsonNode.class);
        assertThat(unstocked.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unstocked.getBody().get("detail").asText()).isEqualTo("Medicine is not stocked at a pharmacy");

        JsonNode completed = exchange(
                pharmacist,
                HttpMethod.POST,
                "/api/v1/medicine-requests/" + openId + "/decision",
                Map.of("decision", "complete", "productId", "IN1"),
                HttpStatus.OK);
        assertThat(completed.get("status").asText()).isEqualTo("completed");
        assertThat(completed.get("productId").asText()).isEqualTo("IN1");
        assertThat(completed.get("productName").asText()).isEqualTo("Crocin");

        JsonNode cart = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/medicine-requests/" + openId + "/cart",
                null,
                HttpStatus.OK);
        assertThat(cart.get("lines").get(0).get("productId").asText()).isEqualTo("IN1");
        assertThat(cart.get("lines").get(0).get("qty").asInt()).isEqualTo(2);

        JsonNode addedAgain = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/medicine-requests/" + openId + "/cart",
                null,
                HttpStatus.OK);
        assertThat(addedAgain.get("lines").get(0).get("qty").asInt()).isEqualTo(4);

        JsonNode mine = exchange(customer, HttpMethod.GET, "/api/v1/customer/medicine-requests", null, HttpStatus.OK);
        assertThat(mine.get("requests")).hasSize(2);

        JsonNode third = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/medicine-requests",
                Map.of(
                        "name",
                        "Dolo",
                        "qty",
                        1,
                        "prescription",
                        "required",
                        "timing",
                        "asap",
                        "addressId",
                        addressId,
                        "phone",
                        "9845012345"),
                HttpStatus.CREATED);
        JsonNode cancelled = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/medicine-requests/" + third.get("id").asText() + "/cancel",
                null,
                HttpStatus.OK);
        assertThat(cancelled.get("status").asText()).isEqualTo("cancelled");

        ResponseEntity<JsonNode> notReady = rest.exchange(
                "/api/v1/customer/medicine-requests/" + third.get("id").asText() + "/cart",
                HttpMethod.POST,
                new HttpEntity<>(bearer(customer)),
                JsonNode.class);
        assertThat(notReady.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(notReady.getBody().get("detail").asText()).isEqualTo("This request is not completed");
    }

    private void stock(String pharmacyId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO inventory_product (pharmacy_id, product_id, name, reorder_level) VALUES ('"
                    + pharmacyId + "', 'IN1', 'Crocin Advance', 1)");
            statement.execute(
                    "INSERT INTO inventory_batch (pharmacy_id, product_id, batch_no, expiry, qty, rate, mrp) VALUES ('"
                            + pharmacyId + "', 'IN1', 'B1', '2099-01', 4, 10.00, 30.00)");
        }
    }

    private String address(String accountId) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    """
                    INSERT INTO customer_delivery_address (
                      id, account_id, label, line1, line2, city, pincode, latitude, longitude,
                      receiver_name, receiver_phone, selected, created_at, updated_at)
                    VALUES (
                      '%s', '%s', 'home', 'Flat 302, Sri Sai Residency', '', 'Bengaluru', '560001',
                      12.9716, 77.5946, 'Asha', '+919845012345', true, now(), now())
                    """
                            .formatted(id, accountId));
        }
        return id;
    }

    private String tokenForStaff(String adminToken, String phone, List<String> subtypes) {
        ResponseEntity<JsonNode> created = rest.exchange(
                "/staff",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("phone", phone, "displayName", "Platform", "subtypes", subtypes), bearer(adminToken)),
                JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return token(verify(phone, "staff", "login", false));
    }

    private JsonNode exchange(String token, HttpMethod method, String path, Object body, HttpStatus status) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, method, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(status);
        return response.getBody();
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
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return headers;
    }
}
