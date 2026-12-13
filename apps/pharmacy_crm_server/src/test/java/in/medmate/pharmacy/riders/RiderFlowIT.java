package in.medmate.pharmacy.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class RiderFlowIT {

  private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00};
  private static final byte[] PDF = {'%', 'P', 'D', 'F'};

  @DynamicPropertySource
  static void register(DynamicPropertyRegistry registry) {
    registry.add("app.security.bootstrap-token", () -> "it-bootstrap-token");
    registry.add("app.riders.slice", () -> "22");
    if (System.getenv("SPRING_DATASOURCE_URL") != null) {
      return;
    }
    if ("testcontainers".equals(System.getenv("PHARMACY_CRM_IT_DATABASE"))) {
      PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
      postgres.start();
      registry.add("spring.datasource.url", postgres::getJdbcUrl);
      registry.add("spring.datasource.username", postgres::getUsername);
      registry.add("spring.datasource.password", postgres::getPassword);
      return;
    }
    registry.add(
        "spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_server");
    registry.add("spring.datasource.username", () -> "postgres");
    registry.add("spring.datasource.password", () -> "postgres");
  }

  @Autowired private MockMvc mvc;
  @Autowired private RecordingSmsSender sms;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void submitApproveGoOnlineAndRejectOffline() throws Exception {
    String national = phone();
    String rider = session(national, "rider");
    UUID accountId = accountId(national);
    mvc.perform(get("/api/v1/rider/profile").header(HttpHeaders.AUTHORIZATION, bearer(rider)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("incomplete"))
        .andExpect(jsonPath("$.data.online").value(false));
    mvc.perform(profile(rider).param("name", "Asha Rao"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("incomplete"));
    mvc.perform(complete(rider))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("pending"))
        .andExpect(jsonPath("$.data.aadhaarNumber").value("123412341234"));
    String admin = admin();
    mvc.perform(
            get("/api/v1/admin/riders")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .param("status", "pending"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.riders[0].aadhaarNumber").doesNotExist())
        .andExpect(jsonPath("$.data.riders[0].accountNumber").doesNotExist());
    mvc.perform(
            get("/api/v1/admin/riders/" + accountId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("pending"))
        .andExpect(jsonPath("$.data.aadhaarNumber").doesNotExist())
        .andExpect(jsonPath("$.data.panNumber").doesNotExist())
        .andExpect(jsonPath("$.data.accountNumber").doesNotExist())
        .andExpect(jsonPath("$.data.upiId").doesNotExist())
        .andExpect(jsonPath("$.data.documents.pan").exists());
    mvc.perform(
            get("/api/v1/admin/riders/" + accountId + "/documents/pan")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/v1/admin/riders/" + accountId + "/review")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"approve\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("approved"));
    mvc.perform(
            post("/api/v1/rider/presence")
                .header(HttpHeaders.AUTHORIZATION, bearer(rider))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"online\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.online").value(true));
    mvc.perform(
            post("/api/v1/rider/location")
                .header(HttpHeaders.AUTHORIZATION, bearer(rider))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\":12.97,\"longitude\":77.59}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.nextPingSeconds").value(10));
    assertThat(count(accountId)).isEqualTo(1L);
    mvc.perform(
            post("/api/v1/admin/riders/" + accountId + "/review")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"reject\",\"comment\":\"Upload a clearer licence\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.verificationStatus").value("rejected"))
        .andExpect(jsonPath("$.data.online").value(false));
    assertThat(count(accountId)).isZero();
    assertThat(online(accountId)).isFalse();
  }

  private long count(UUID accountId) {
    return jdbc.queryForObject(
        "select count(*) from rider_location where account_id = ?", Long.class, accountId);
  }

  private boolean online(UUID accountId) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select online from rider_profile where account_id = ?", Boolean.class, accountId));
  }

  private MockMultipartHttpServletRequestBuilder complete(String token) {
    MockMultipartHttpServletRequestBuilder request = profile(token);
    request.param("name", "Asha Rao");
    request.param("email", "asha@example.com");
    request.param("dateOfBirth", "1990-01-01");
    request.param("emergencyPhone", "9876543210");
    request.param("aadhaarNumber", "123412341234");
    request.param("panNumber", "ABCDE1234F");
    request.param("policeConsent", "true");
    request.param("payoutAccepted", "true");
    request.param("payoutKind", "upi");
    request.param("upiId", "asha@okaxis");
    request.file(file("aadhaarDocument", "a.pdf", "application/pdf", PDF));
    request.file(file("panDocument", "p.jpg", "image/jpeg", JPEG));
    request.file(file("drivingLicenceDocument", "d.jpg", "image/jpeg", JPEG));
    request.file(file("registrationCertificateDocument", "r.jpg", "image/jpeg", JPEG));
    request.file(file("insuranceDocument", "i.jpg", "image/jpeg", JPEG));
    request.file(file("photos", "live.jpg", "image/jpeg", JPEG));
    request.param("photoLatitudes", "12.97");
    request.param("photoLongitudes", "77.59");
    return request;
  }

  private MockMultipartHttpServletRequestBuilder profile(String token) {
    MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/rider/profile");
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    request.with(
        builder -> {
          builder.setMethod("PUT");
          return builder;
        });
    return request;
  }

  private static MockMultipartFile file(String name, String filename, String type, byte[] body) {
    return new MockMultipartFile(name, filename, type, body);
  }

  private UUID accountId(String national) {
    return jdbc.queryForObject(
        "select id from account where phone = ? and account_type = 'rider'",
        UUID.class,
        "+91" + national);
  }

  private String admin() throws Exception {
    String national = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header(HttpHeaders.AUTHORIZATION, "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + national + "\"}"))
        .andExpect(status().isOk());
    return session(national, "admin");
  }

  private String session(String national, String type) throws Exception {
    mvc.perform(
            post("/auth/otp/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content(otp(national, type)))
        .andExpect(status().isOk());
    String code = sms.lastCode("+91" + national, "login");
    return body(mvc.perform(
                post("/auth/otp/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(verifyBody(national, type, code)))
            .andExpect(status().isOk())
            .andReturn())
        .path("accessToken")
        .asText();
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static String bearer(String token) {
    return "Bearer " + token;
  }

  private static String otp(String phone, String type) {
    return "{\"phone\":\"" + phone + "\",\"accountType\":\"" + type + "\",\"purpose\":\"login\"}";
  }

  private static String verifyBody(String phone, String type, String code) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\""
        + type
        + "\",\"purpose\":\"login\",\"code\":\""
        + code
        + "\"}";
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
