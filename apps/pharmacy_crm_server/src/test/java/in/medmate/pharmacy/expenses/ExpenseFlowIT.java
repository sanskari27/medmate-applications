package in.medmate.pharmacy.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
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
class ExpenseFlowIT {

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
    jdbc.update("delete from expense");
  }

  @Test
  void createIsIdempotentAndExportIsCsv() throws Exception {
    SignedIn owner = owner();
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    String bearer = bearer(owner.token());
    mvc.perform(
            post("/pharmacy/expenses")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "exp-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(expense(today.toString(), "Rent Expense", "118.00", 18, "November rent")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.expense.number").value("EXP-1001"))
        .andExpect(jsonPath("$.data.expense.amount").value("118.00"))
        .andExpect(jsonPath("$.data.expense.gst").value(18))
        .andExpect(jsonPath("$.data.expense.category").value("Rent Expense"));
    mvc.perform(
            post("/pharmacy/expenses")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "exp-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(expense(today.toString(), "Rent Expense", "1.00", 0, null)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.expense.number").value("EXP-1001"))
        .andExpect(jsonPath("$.data.expense.amount").value("118.00"));
    assertThat(count(owner)).isEqualTo(1L);
    mvc.perform(
            post("/pharmacy/expenses")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(expense(today.toString(), "Rent Expense", "118.00", 18, null)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Idempotency key is required"));
    mvc.perform(
            post("/pharmacy/expenses")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "exp-future")
                .contentType(MediaType.APPLICATION_JSON)
                .content(expense(today.plusDays(1).toString(), "Rent Expense", "118.00", 18, null)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Spent on date cannot be after today"));
    assertThat(count(owner)).isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/expenses")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "exp-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(expense(today.toString(), "Raw Material", "50.00", 28, null)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.expense.number").value("EXP-1002"))
        .andExpect(jsonPath("$.data.expense.gst").value(28))
        .andExpect(jsonPath("$.data.expense.category").value("Raw Material"));
    mvc.perform(get("/pharmacy/expenses").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(25))
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.expenses[0].number").value("EXP-1002"))
        .andExpect(jsonPath("$.data.expenses[0].amount").value("50.00"))
        .andExpect(jsonPath("$.data.summary.count").value(2))
        .andExpect(jsonPath("$.data.summary.total").value("168.00"))
        .andExpect(jsonPath("$.data.summary.gst").value("28.94"))
        .andExpect(jsonPath("$.data.categories.length()").value(11));

    String csv =
        mvc.perform(
                get("/pharmacy/expenses/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("text/csv")))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(csv)
        .startsWith(
            "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note,voidReason\n");
    assertThat(csv.indexOf("EXP-1002")).isLessThan(csv.indexOf("EXP-1001"));
    assertThat(csv).contains("118.00").contains("18.00").contains("10.94").contains("Raw Material");
    assertThat(csv).doesNotContain("\"success\"");
    assertThat(count(owner)).isEqualTo(2L);
    assertThat(
            jdbc.queryForObject(
                "select actor_account_id from expense where pharmacy_id = ? and number = 'EXP-1001'",
                UUID.class,
                owner.pharmacyId()))
        .isEqualTo(owner.accountId());
    assertThat(
            jdbc.queryForObject(
                "select inserted_at is not null from expense where pharmacy_id = ? and number = 'EXP-1001'",
                Boolean.class,
                owner.pharmacyId()))
        .isTrue();
  }

  private long count(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from expense where pharmacy_id = ?", Long.class, owner.pharmacyId());
  }

  private static String expense(String date, String category, String amount, int gst, String note) {
    return "{\"spentOn\":\""
        + date
        + "\",\"party\":\"Example Vendor\",\"category\":\""
        + category
        + "\",\"paymentMode\":\"cash\",\"amount\":\""
        + amount
        + "\",\"gst\":"
        + gst
        + ",\"note\":"
        + (note == null ? "null" : "\"" + note + "\"")
        + "}";
  }

  private SignedIn owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(national, "pharmacy", "signup");
    String token = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    UUID accountId = UUID.fromString(signedUp.path("account").path("id").asText());
    jdbc.update(
        "update pharmacy set verification_status = 'approved', pharmacy_type = 'pharmacy' where id = ?",
        pharmacyId);
    return new SignedIn(token, pharmacyId, accountId);
  }

  private JsonNode verify(String national, String type, String purpose) throws Exception {
    String code = sms.lastCode("+91" + national, purpose);
    return body(
        mvc.perform(json(post("/auth/otp/verify"), verifyBody(national, type, purpose, code)))
            .andExpect(status().isOk())
            .andReturn());
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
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

  private record SignedIn(String token, UUID pharmacyId, UUID accountId) {}
}
