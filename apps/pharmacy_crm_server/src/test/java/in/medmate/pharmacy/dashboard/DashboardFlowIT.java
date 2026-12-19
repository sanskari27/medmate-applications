package in.medmate.pharmacy.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DashboardFlowIT {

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
  void approvedOwnerReadsTheDashboard() throws Exception {
    SignedIn owner = owner();
    String bearer = "Bearer " + owner.token();
    MvcResult denied =
        mvc.perform(
                get("/pharmacy/dashboard")
                    .param("range", "7d")
                    .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isForbidden())
            .andReturn();
    assertThat(denied.getResponse().getContentAsString()).contains("Pharmacy is not approved");

    jdbc.update(
        "update pharmacy set verification_status = 'approved', pharmacy_type = 'hospital' where id = ?",
        owner.pharmacyId());

    JsonNode body =
        json.readTree(
                mvc.perform(
                        get("/pharmacy/dashboard")
                            .param("range", "7d")
                            .header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .path("data");
    assertThat(body.path("worksheet").asBoolean()).isTrue();
    assertThat(body.path("disclaimer").asText())
        .isEqualTo("These figures are a management worksheet, not a filed return.");
    assertThat(body.path("range").asText()).isEqualTo("7d");
    assertThat(body.path("dues").path("patients").asText()).isEqualTo("0.00");
    assertThat(body.path("dues").path("hospitals").asText()).isEqualTo("0.00");
    assertThat(body.path("dues").path("distributors").asLong()).isZero();
    assertThat(body.path("stock").path("expiring").asInt()).isZero();
    assertThat(body.path("stock").path("expired").asInt()).isZero();
  }

  private SignedIn owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    String code = sms.lastCode("+91" + national, "signup");
    JsonNode signedUp =
        json.readTree(
                mvc.perform(
                        json(
                            post("/auth/otp/verify"),
                            verifyBody(national, "pharmacy", "signup", code)))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .path("data");
    return new SignedIn(
        signedUp.path("accessToken").asText(),
        UUID.fromString(signedUp.path("account").path("pharmacyId").asText()));
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
  }

  private static String otp(String phone, String type, String purpose) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\""
        + type
        + "\",\"purpose\":\""
        + purpose
        + "\"}";
  }

  private static String verifyBody(String phone, String type, String purpose, String code) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\""
        + type
        + "\",\"purpose\":\""
        + purpose
        + "\",\"code\":\""
        + code
        + "\"}";
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }

  private record SignedIn(String token, UUID pharmacyId) {}
}
