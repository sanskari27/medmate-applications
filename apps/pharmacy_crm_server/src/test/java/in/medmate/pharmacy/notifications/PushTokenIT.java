package in.medmate.pharmacy.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class PushTokenIT {

  private static final String FIRST = "integration-test-token-1";
  private static final String SECOND = "integration-test-token-2";

  @DynamicPropertySource
  static void register(DynamicPropertyRegistry registry) {
    registry.add("app.security.bootstrap-token", () -> "it-bootstrap-token");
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
  void customerRegistersAndDeletesAToken() throws Exception {
    String national = phone();
    String token = customer(national);
    UUID accountId = accountId(national);
    mvc.perform(
            put("/api/v1/customer/push-token")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(FIRST, "android")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true));
    assertThat(count(accountId)).isEqualTo(1L);
    assertThat(stored(accountId)).isEqualTo(FIRST);
    mvc.perform(
            put("/api/v1/customer/push-token")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(SECOND, "ANDROID")))
        .andExpect(status().isOk());
    assertThat(count(accountId)).isEqualTo(1L);
    assertThat(stored(accountId)).isEqualTo(SECOND);
    mvc.perform(
            delete("/api/v1/customer/push-token")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(SECOND, "android")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true));
    assertThat(count(accountId)).isZero();
  }

  private long count(UUID accountId) {
    return jdbc.queryForObject(
        """
        select count(*) from device_push_token
        where account_id = ? and audience = 'CUSTOMER' and platform = 'ANDROID'
        """,
        Long.class,
        accountId);
  }

  private String stored(UUID accountId) {
    return jdbc.queryForObject(
        "select token from device_push_token where account_id = ? and platform = 'ANDROID'",
        String.class,
        accountId);
  }

  private UUID accountId(String national) {
    return jdbc.queryForObject(
        "select id from account where phone = ? and account_type = 'customer'",
        UUID.class,
        "+91" + national);
  }

  private String customer(String national) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national))).andExpect(status().isOk());
    String code = sms.lastCode("+91" + national, "login");
    return body(mvc.perform(json(post("/auth/otp/verify"), verifyBody(national, code)))
            .andExpect(status().isOk())
            .andReturn())
        .path("accessToken")
        .asText();
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
  }

  private static String body(String token, String platform) {
    return "{\"token\":\"" + token + "\",\"platform\":\"" + platform + "\"}";
  }

  private static String bearer(String token) {
    return "Bearer " + token;
  }

  private static String otp(String phone) {
    return "{\"phone\":\"" + phone + "\",\"accountType\":\"customer\",\"purpose\":\"login\"}";
  }

  private static String verifyBody(String phone, String code) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\"customer\",\"purpose\":\"login\",\"code\":\""
        + code
        + "\"}";
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
