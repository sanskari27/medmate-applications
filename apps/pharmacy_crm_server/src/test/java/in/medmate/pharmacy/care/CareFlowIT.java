package in.medmate.pharmacy.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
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
class CareFlowIT {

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

  @BeforeEach
  void reset() {
    jdbc.update("delete from care_reminder");
    jdbc.update("delete from customer_dose");
    jdbc.update("delete from customer_medicine_time");
    jdbc.update("delete from customer_medicine");
    jdbc.update("delete from customer_prescription_line");
    jdbc.update("delete from customer_prescription");
    jdbc.update("delete from customer_family_member");
  }

  @Test
  void concurrentBoardLoadsKeepOneDosePerTime() throws Exception {
    String national = phone();
    String token = customer(national);
    UUID accountId = accountId(national);
    String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
    String members =
        mvc.perform(get("/api/v1/customer/family").header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String self = json.readTree(members).path("data").path("members").get(0).path("id").asText();
    mvc.perform(
            post("/api/v1/customer/medicines")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"memberId":"%s","name":"Tablet","doseAmount":1,"doseUnit":"tablet","food":"after","weekdays":"1111111","startsOn":"%s","stockUnits":10,"reminders":true,"times":["08:00","20:00"]}
                    """
                        .formatted(self, today)))
        .andExpect(status().isCreated());
    jdbc.update("delete from care_reminder where account_id = ?", accountId);
    jdbc.update("delete from customer_dose where account_id = ?", accountId);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      List<Callable<Integer>> calls = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        calls.add(
            () ->
                mvc.perform(
                        get("/api/v1/customer/dosage")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andReturn()
                    .getResponse()
                    .getStatus());
      }
      for (Future<Integer> result : pool.invokeAll(calls)) {
        assertThat(result.get()).isEqualTo(200);
      }
    } finally {
      pool.shutdownNow();
    }
    assertThat(count("customer_dose", accountId)).isEqualTo(2);
    assertThat(count("care_reminder", accountId)).isEqualTo(2);
  }

  @Test
  void takenSubtractsOnceAndUndoRestoresTheRemovedUnits() throws Exception {
    String national = phone();
    String token = customer(national);
    UUID accountId = accountId(national);
    String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
    String memberId =
        mvc.perform(get("/api/v1/customer/family").header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.members[0].relation").value("self"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String self = json.readTree(memberId).path("data").path("members").get(0).path("id").asText();
    mvc.perform(
            post("/api/v1/customer/medicines")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"memberId":"%s","name":"Tablet","doseAmount":1,"doseUnit":"tablet","food":"after","weekdays":"1111111","startsOn":"%s","stockUnits":10,"reminders":true,"times":["08:00"]}
                    """
                        .formatted(self, today)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.medicine.stockUnits").value(10));
    String doseId =
        json.readTree(
                mvc.perform(
                        get("/api/v1/customer/dosage")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.week.length()").value(7))
                    .andExpect(jsonPath("$.data.groups[0].doses[0].status").value("pending"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .path("data")
            .path("groups")
            .get(0)
            .path("doses")
            .get(0)
            .path("id")
            .asText();
    mark(token, doseId, "taken");
    assertThat(stock(accountId)).isEqualByComparingTo("9.00");
    assertThat(removed(doseId)).isEqualByComparingTo("1.00");
    mvc.perform(
            post("/api/v1/customer/dosage/doses/" + doseId + "/taken")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isBadRequest());
    assertThat(stock(accountId)).isEqualByComparingTo("9.00");
    mark(token, doseId, "pending");
    assertThat(stock(accountId)).isEqualByComparingTo("10.00");
    assertThat(removed(doseId)).isNull();
    mark(token, doseId, "taken");
    assertThat(stock(accountId)).isEqualByComparingTo("9.00");
    mvc.perform(
            post("/api/v1/customer/dosage/doses/" + doseId + "/taken")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isBadRequest());
    assertThat(stock(accountId)).isEqualByComparingTo("9.00");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from care_reminder where account_id = ? and sent_at is null",
                Long.class,
                accountId))
        .isEqualTo(1);
    mvc.perform(delete("/api/v1/customer/profile").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk());
    assertThat(count("customer_family_member", accountId)).isEqualTo(1);
    assertThat(count("customer_prescription", accountId)).isZero();
    assertThat(count("customer_medicine", accountId)).isEqualTo(1);
    assertThat(count("customer_dose", accountId)).isEqualTo(1);
    assertThat(count("care_reminder", accountId)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select disabled from account where id = ?", Boolean.class, accountId))
        .isTrue();
    assertThat(
            jdbc.queryForObject("select count(*) from account where id = ?", Long.class, accountId))
        .isEqualTo(1);
  }

  private void mark(String token, String doseId, String action) throws Exception {
    mvc.perform(
            post("/api/v1/customer/dosage/doses/" + doseId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.dose.status").value("taken".equals(action) ? "taken" : action));
  }

  private BigDecimal stock(UUID accountId) {
    return jdbc.queryForObject(
        "select stock_units from customer_medicine where account_id = ?",
        BigDecimal.class,
        accountId);
  }

  private BigDecimal removed(String doseId) {
    return jdbc.queryForObject(
        "select units_removed from customer_dose where id = ?",
        BigDecimal.class,
        UUID.fromString(doseId));
  }

  private long count(String table, UUID accountId) {
    return jdbc.queryForObject(
        "select count(*) from " + table + " where account_id = ?", Long.class, accountId);
  }

  private UUID accountId(String national) {
    return jdbc.queryForObject(
        "select id from account where phone = ? and account_type = 'customer'",
        UUID.class,
        "+91" + national);
  }

  private String customer(String national) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national, "customer", "login")))
        .andExpect(status().isOk());
    return verify(national, "customer", "login").path("accessToken").asText();
  }

  private JsonNode verify(String national, String type, String purpose) throws Exception {
    String code = sms.lastCode("+91" + national, purpose);
    return body(
        mvc.perform(json(post("/auth/otp/verify"), verifyBody(national, type, purpose, code)))
            .andExpect(status().isOk())
            .andReturn());
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
  }

  private static String bearer(String token) {
    return "Bearer " + token;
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
}
