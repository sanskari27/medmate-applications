package in.medmate.pharmacy_server.riders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("identity-it")
class RiderIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        RiderDatabase.register(registry);
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private in.medmate.pharmacy_server.identity.sms.RecordingSmsSender sms;

    @Autowired
    private javax.sql.DataSource dataSource;

    @BeforeEach
    void reset() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE account, otp_challenge CASCADE");
        }
        sms.clear();
    }

    @Test
    void adminSetsRiderWorkRatesAndTheRiderReadsThem() {
        String rider = token(verify("9822003011", "rider", "login"));
        String admin = token(verify("9822003012", "admin", "login", true));

        JsonNode empty = get(rider, "/api/v1/rider/work-rates");
        assertThat(empty.get("perOrderRupees").isNull()).isTrue();
        assertThat(empty.get("perKmRupees").isNull()).isTrue();
        assertThat(empty.get("dailyBonuses")).isEmpty();

        Map<String, Object> rates = new HashMap<>();
        rates.put("perOrderRupees", 25);
        rates.put("perKmRupees", 6);
        rates.put(
                "dailyBonuses",
                List.of(Map.of("orderCount", 10, "bonusRupees", 150), Map.of("orderCount", 5, "bonusRupees", 50)));
        JsonNode saved = put(admin, "/api/v1/admin/rider-work-rates", rates);
        assertThat(saved.get("perOrderRupees").asInt()).isEqualTo(25);
        JsonNode stages = get(admin, "/api/v1/admin/rider-work-rates").get("dailyBonuses");
        assertThat(stages).hasSize(2);
        assertThat(stages.get(0).get("orderCount").asInt()).isEqualTo(5);
        assertThat(stages.get(0).get("bonusRupees").asInt()).isEqualTo(50);
        assertThat(stages.get(1).get("orderCount").asInt()).isEqualTo(10);
        assertThat(stages.get(1).get("bonusRupees").asInt()).isEqualTo(150);
        assertThat(get(rider, "/api/v1/rider/work-rates").get("perKmRupees").asInt())
                .isEqualTo(6);

        Map<String, Object> cleared = new HashMap<>();
        cleared.put("perOrderRupees", null);
        cleared.put("perKmRupees", null);
        cleared.put("dailyBonuses", List.of());
        JsonNode blank = put(admin, "/api/v1/admin/rider-work-rates", cleared);
        assertThat(blank.get("perOrderRupees").isNull()).isTrue();
        assertThat(blank.get("dailyBonuses")).isEmpty();

        ResponseEntity<JsonNode> duplicate = rest.exchange(
                "/api/v1/admin/rider-work-rates",
                HttpMethod.PUT,
                new HttpEntity<>(
                        Map.of(
                                "dailyBonuses",
                                List.of(
                                        Map.of("orderCount", 5, "bonusRupees", 40),
                                        Map.of("orderCount", 5, "bonusRupees", 80))),
                        bearer(admin)),
                JsonNode.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<JsonNode> refused = rest.exchange(
                "/api/v1/admin/rider-work-rates",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("perOrderRupees", -1), bearer(admin)),
                JsonNode.class);
        assertThat(refused.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<JsonNode> riderWrite = rest.exchange(
                "/api/v1/admin/rider-work-rates",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("perOrderRupees", 10), bearer(rider)),
                JsonNode.class);
        assertThat(riderWrite.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void riderOnboardsThenGoesOnlineAfterApproval() {
        JsonNode riderSession = verify("9822003001", "rider", "login");
        String rider = token(riderSession);
        String accountId = riderSession.get("account").get("id").asText();

        JsonNode adminSession = verify("9822003002", "admin", "login", true);
        String admin = token(adminSession);
        JsonNode signedIn = get(admin, "/api/v1/admin/riders");
        assertThat(signedIn.get("total").asLong()).isEqualTo(1);
        assertThat(signedIn.get("riders")).hasSize(1);
        assertThat(signedIn.get("riders").get(0).get("accountId").asText()).isEqualTo(accountId);
        assertThat(signedIn.get("riders").get(0).get("completedOrders").asLong())
                .isZero();
        assertThat(signedIn.get("riders").get(0).get("verificationStatus").asText())
                .isEqualTo("incomplete");
        JsonNode waiting = get(admin, "/api/v1/admin/riders?status=pending");
        assertThat(waiting.get("riders")).isEmpty();
        JsonNode unsigned = get(admin, "/api/v1/admin/riders/" + accountId);
        assertThat(unsigned.get("verificationStatus").asText()).isEqualTo("incomplete");
        assertThat(unsigned.get("phone").asText()).isNotBlank();

        JsonNode empty = get(rider, "/api/v1/rider/profile");
        assertThat(empty.get("verificationStatus").asText()).isEqualTo("incomplete");
        assertThat(empty.get("online").asBoolean()).isFalse();

        MultiValueMap<String, Object> partial = new LinkedMultiValueMap<>();
        partial.add("partnerType", "DELIVERY_PARTNER");
        partial.add("name", "Ravi Kumar");
        partial.add("whatsappNumber", "9845012345");
        partial.add("email", "ravi@example.com");
        JsonNode saved = putMultipart(rider, "/api/v1/rider/profile", partial);
        assertThat(saved.get("name").asText()).isEqualTo("Ravi Kumar");
        assertThat(saved.get("verificationStatus").asText()).isEqualTo("incomplete");

        MultiValueMap<String, Object> complete = new LinkedMultiValueMap<>();
        complete.add("dateOfBirth", "1990-01-15");
        complete.add("emergencyPhone", "9845098765");
        complete.add("referralCode", "MMIP421");
        complete.add("policeConsent", "true");
        complete.add("payoutKind", "bank");
        complete.add("accountHolder", "Ravi Kumar");
        complete.add("accountNumber", "123456789012");
        complete.add("ifsc", "HDFC0001234");
        complete.add("payoutAccepted", "true");
        complete.add("aadhaarNumber", "123456789012");
        complete.add("panNumber", "ABCDE1234F");
        complete.add("drivingLicenceNumber", "KA01-2020-1234567");
        complete.add("registrationCertificateNumber", "KA01AB1234");
        complete.add("aadhaarDocument", file("aadhaar.pdf", MediaType.APPLICATION_PDF));
        complete.add("panDocument", file("pan.pdf", MediaType.APPLICATION_PDF));
        complete.add("drivingLicenceDocument", file("dl.pdf", MediaType.APPLICATION_PDF));
        complete.add("registrationCertificateDocument", file("rc.pdf", MediaType.APPLICATION_PDF));
        complete.add("insuranceDocument", file("insurance.pdf", MediaType.APPLICATION_PDF));
        complete.add("photos", file("one.jpg", MediaType.IMAGE_JPEG));
        complete.add("photos", file("two.jpg", MediaType.IMAGE_JPEG));
        complete.add("photoLatitudes", "12.9716");
        complete.add("photoLatitudes", "12.9720");
        complete.add("photoLongitudes", "77.5946");
        complete.add("photoLongitudes", "77.5950");
        JsonNode pending = putMultipart(rider, "/api/v1/rider/profile", complete);
        assertThat(pending.get("verificationStatus").asText()).isEqualTo("pending");
        assertThat(pending.get("dateOfBirth").asText()).isEqualTo("1990-01-15");
        assertThat(pending.get("payoutKind").asText()).isEqualTo("bank");
        assertThat(pending.get("policeConsent").asBoolean()).isTrue();
        assertThat(pending.get("documents").get("aadhaar").asBoolean()).isTrue();
        assertThat(pending.get("documents").get("insurance").asBoolean()).isTrue();
        assertThat(pending.get("email").asText()).isEqualTo("ravi@example.com");
        assertThat(pending.get("photos")).hasSize(2);

        MultiValueMap<String, Object> locked = new LinkedMultiValueMap<>();
        locked.add("aadhaarNumber", "999999999999");
        ResponseEntity<JsonNode> conflict = putMultipartRaw(rider, "/api/v1/rider/profile", locked);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<JsonNode> blocked = rest.exchange(
                "/api/v1/rider/presence",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("online", true), bearer(rider)),
                JsonNode.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        JsonNode queue = get(admin, "/api/v1/admin/riders?status=pending");
        assertThat(queue.get("riders")).hasSize(1);
        assertThat(queue.get("riders").get(0).get("accountId").asText()).isEqualTo(accountId);
        JsonNode everyone = get(admin, "/api/v1/admin/riders");
        assertThat(everyone.get("riders")).hasSize(1);

        JsonNode approved = post(admin, "/api/v1/admin/riders/" + accountId + "/review", Map.of("decision", "approve"));
        assertThat(approved.get("verificationStatus").asText()).isEqualTo("approved");
        JsonNode afterApproval = get(admin, "/api/v1/admin/riders");
        assertThat(afterApproval.get("riders")).hasSize(1);
        assertThat(afterApproval.get("riders").get(0).get("verificationStatus").asText())
                .isEqualTo("approved");

        JsonNode online = post(rider, "/api/v1/rider/presence", Map.of("online", true));
        assertThat(online.get("online").asBoolean()).isTrue();
        JsonNode offline = post(rider, "/api/v1/rider/presence", Map.of("online", false));
        assertThat(offline.get("online").asBoolean()).isFalse();
    }

    @Test
    void adminListsRidersByCompletedOrdersDescending() throws SQLException {
        JsonNode fewer = verify("9822003021", "rider", "login");
        JsonNode more = verify("9822003022", "rider", "login");
        String admin = token(verify("9822003023", "admin", "login", true));
        String fewerId = fewer.get("account").get("id").asText();
        String moreId = more.get("account").get("id").asText();
        deliver(moreId, 2);
        deliver(fewerId, 1);
        deliverCancelled(moreId);

        JsonNode listed = get(admin, "/api/v1/admin/riders");
        assertThat(listed.get("riders")).hasSize(2);
        assertThat(listed.get("riders").get(0).get("accountId").asText()).isEqualTo(moreId);
        assertThat(listed.get("riders").get(0).get("completedOrders").asLong()).isEqualTo(2);
        assertThat(listed.get("riders").get(1).get("accountId").asText()).isEqualTo(fewerId);
        assertThat(listed.get("riders").get(1).get("completedOrders").asLong()).isEqualTo(1);
    }

    private void deliver(String riderId, int count) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (int i = 0; i < count; i++) {
                statement.execute(
                        """
                        INSERT INTO customer_order (
                          id, account_id, payment_method, status, currency,
                          merchandise, delivery, discount, tax_total, platform_fee, handling_fee, cod_fee, payable,
                          created_at, updated_at, delivery_type, instant_fee, payment_status, delivery_otp,
                          rider_account_id)
                        VALUES (
                          gen_random_uuid(), '%s', 'COD', 'DELIVERED', 'INR',
                          0, 0, 0, 0, 0, 0, 0, 0,
                          now(), now(), 'STANDARD', 0, 'NOT_REQUIRED', '1234',
                          '%s')
                        """
                                .formatted(riderId, riderId));
            }
        }
    }

    private void deliverCancelled(String riderId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    """
                    INSERT INTO customer_order (
                      id, account_id, payment_method, status, currency,
                      merchandise, delivery, discount, tax_total, platform_fee, handling_fee, cod_fee, payable,
                      created_at, updated_at, delivery_type, instant_fee, payment_status, delivery_otp,
                      rider_account_id)
                    VALUES (
                      gen_random_uuid(), '%s', 'COD', 'CANCELLED', 'INR',
                      0, 0, 0, 0, 0, 0, 0, 0,
                      now(), now(), 'STANDARD', 0, 'NOT_REQUIRED', '1234',
                      '%s')
                    """
                            .formatted(riderId, riderId));
        }
    }

    private JsonNode putMultipart(String token, String path, MultiValueMap<String, Object> body) {
        ResponseEntity<JsonNode> response = putMultipartRaw(token, path, body);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private ResponseEntity<JsonNode> putMultipartRaw(String token, String path, MultiValueMap<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private JsonNode post(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private JsonNode put(String token, String path, Object body) {
        ResponseEntity<JsonNode> response =
                rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, bearer(token)), JsonNode.class);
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

    private static HttpEntity<ByteArrayResource> file(String name, MediaType type) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(type);
        ByteArrayResource resource = new ByteArrayResource(new byte[] {1, 2, 3, 4}) {
            @Override
            public String getFilename() {
                return name;
            }
        };
        return new HttpEntity<>(resource, headers);
    }
}
