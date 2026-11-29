package in.medmate.pharmacy_server.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.catalog.CatalogDatabase;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("identity-it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PrescriptionUploadIT {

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
    void aPharmacistApprovesStockedMedicinesAndTheCustomerAddsThemToTheCart() throws Exception {
        JsonNode pharmacy = verify("9822001901", "pharmacy", "signup", false);
        String pharmacyId = pharmacy.get("account").get("pharmacyId").asText();
        stock(pharmacyId);
        String customer = token(verify("9822001902", "customer", "login", false));
        String admin = token(verify("9822001903", "admin", "login", true));
        String pharmacist = tokenForStaff(admin, "9822001904", List.of("pharmacist"));
        String sales = tokenForStaff(admin, "9822001905", List.of("sales"));

        ResponseEntity<JsonNode> forbidden =
                postFile(customer, "note.txt", MediaType.TEXT_PLAIN, "nope".getBytes(StandardCharsets.UTF_8));
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(forbidden.getBody().get("detail").asText()).isEqualTo("Prescription must be a PDF or image");

        ResponseEntity<JsonNode> blocked = rest.exchange(
                "/api/v1/prescription-uploads", HttpMethod.GET, new HttpEntity<>(bearer(sales)), JsonNode.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        byte[] pdf = "%PDF-1.4 prescription".getBytes(StandardCharsets.UTF_8);
        JsonNode rejectedUpload = upload(customer, "blurry.pdf", MediaType.APPLICATION_PDF, pdf);
        assertThat(rejectedUpload.get("status").asText()).isEqualTo("pending");
        String rejectedId = rejectedUpload.get("id").asText();

        JsonNode rejected = exchange(
                pharmacist,
                HttpMethod.POST,
                "/api/v1/prescription-uploads/" + rejectedId + "/decision",
                Map.of("decision", "reject", "reason", "The scan is unreadable"),
                HttpStatus.OK);
        assertThat(rejected.get("status").asText()).isEqualTo("rejected");
        assertThat(rejected.get("rejectionReason").asText()).isEqualTo("The scan is unreadable");

        JsonNode mine =
                exchange(customer, HttpMethod.GET, "/api/v1/customer/prescription-uploads", null, HttpStatus.OK);
        assertThat(mine.get("uploads").get(0).get("status").asText()).isEqualTo("rejected");

        JsonNode pending = upload(customer, "rx.pdf", MediaType.APPLICATION_PDF, pdf);
        String id = pending.get("id").asText();
        ResponseEntity<byte[]> file = rest.exchange(
                "/api/v1/prescription-uploads/" + id + "/file",
                HttpMethod.GET,
                new HttpEntity<>(bearer(pharmacist)),
                byte[].class);
        assertThat(file.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(file.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(file.getBody()).isEqualTo(pdf);

        JsonNode medicines = exchange(
                pharmacist, HttpMethod.GET, "/api/v1/prescription-uploads/medicines?q=crocin", null, HttpStatus.OK);
        assertThat(medicines.get("medicines")).hasSize(1);
        assertThat(medicines.get("medicines").get(0).get("productId").asText()).isEqualTo("IN1");

        ResponseEntity<JsonNode> unstocked = rest.exchange(
                "/api/v1/prescription-uploads/" + id + "/decision",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("decision", "approve", "lines", List.of(Map.of("productId", "OUT1", "qty", 1))),
                        bearer(pharmacist)),
                JsonNode.class);
        assertThat(unstocked.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unstocked.getBody().get("detail").asText()).isEqualTo("Medicine is not stocked at a pharmacy");

        JsonNode approved = exchange(
                pharmacist,
                HttpMethod.POST,
                "/api/v1/prescription-uploads/" + id + "/decision",
                Map.of("decision", "approve", "lines", List.of(Map.of("productId", "IN1", "qty", 2))),
                HttpStatus.OK);
        assertThat(approved.get("status").asText()).isEqualTo("approved");
        assertThat(approved.get("lines").get(0).get("name").asText()).isEqualTo("Crocin");
        assertThat(approved.get("lines").get(0).get("qty").asInt()).isEqualTo(2);

        JsonNode cart = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/prescription-uploads/" + id + "/cart",
                null,
                HttpStatus.OK);
        assertThat(cart.get("prescriptionUploadId").asText()).isEqualTo(id);
        assertThat(cart.get("lines").get(0).get("productId").asText()).isEqualTo("IN1");
        assertThat(cart.get("lines").get(0).get("qty").asInt()).isEqualTo(2);

        JsonNode again = exchange(
                customer,
                HttpMethod.POST,
                "/api/v1/customer/prescription-uploads/" + id + "/cart",
                null,
                HttpStatus.OK);
        assertThat(again.get("lines").get(0).get("qty").asInt()).isEqualTo(4);
        assertThat(again.get("prescriptionUploadId").asText()).isEqualTo(id);

        ResponseEntity<JsonNode> closed = rest.exchange(
                "/api/v1/customer/prescription-uploads/" + rejectedId + "/cart",
                HttpMethod.POST,
                new HttpEntity<>(bearer(customer)),
                JsonNode.class);
        assertThat(closed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(closed.getBody().get("detail").asText()).isEqualTo("This prescription is not approved");
    }

    @Test
    void anApprovedPharmacyUserCanReviewAPendingPrescription() throws Exception {
        JsonNode pharmacySession = verify("9822001906", "pharmacy", "signup", false);
        String pharmacyId = pharmacySession.get("account").get("pharmacyId").asText();
        approvePharmacy(pharmacyId);
        stock(pharmacyId);
        String pharmacy = token(pharmacySession);
        String customer = token(verify("9822001907", "customer", "login", false));

        byte[] pdf = "%PDF-1.4 pharmacy-review".getBytes(StandardCharsets.UTF_8);
        JsonNode pending = upload(customer, "rx.pdf", MediaType.APPLICATION_PDF, pdf);
        String id = pending.get("id").asText();

        JsonNode listed =
                exchange(pharmacy, HttpMethod.GET, "/api/v1/prescription-uploads?status=pending", null, HttpStatus.OK);
        assertThat(listed.get("uploads").findValuesAsText("id")).contains(id);

        JsonNode approved = exchange(
                pharmacy,
                HttpMethod.POST,
                "/api/v1/prescription-uploads/" + id + "/decision",
                Map.of("decision", "approve", "lines", List.of(Map.of("productId", "IN1", "qty", 1))),
                HttpStatus.OK);
        assertThat(approved.get("status").asText()).isEqualTo("approved");
        assertThat(approved.get("lines").get(0).get("productId").asText()).isEqualTo("IN1");
    }

    private void approvePharmacy(String pharmacyId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE pharmacy SET verification_status = 'approved' WHERE id = '" + pharmacyId + "'");
        }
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

    private JsonNode upload(String token, String name, MediaType type, byte[] body) {
        ResponseEntity<JsonNode> response = postFile(token, name, type, body);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private ResponseEntity<JsonNode> postFile(String token, String name, MediaType type, byte[] body) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", file(name, type, body));
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return rest.exchange(
                "/api/v1/customer/prescription-uploads",
                HttpMethod.POST,
                new HttpEntity<>(parts, headers),
                JsonNode.class);
    }

    private static HttpEntity<ByteArrayResource> file(String name, MediaType type, byte[] bytes) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(type);
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return name;
            }
        };
        return new HttpEntity<>(resource, headers);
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
