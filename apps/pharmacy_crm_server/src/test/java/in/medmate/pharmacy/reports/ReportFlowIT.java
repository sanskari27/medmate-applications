package in.medmate.pharmacy.reports;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class ReportFlowIT {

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

  @Test
  void cashBillIsOnSalesSummaryAndUdhaarIsOnPartyOutstanding() throws Exception {
    SignedIn owner = owner();
    String productId = "rpt" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required)
        values (?, ?, ?, 'Para', 0, false)
        """,
        UUID.randomUUID(),
        owner.pharmacyId(),
        productId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 5, 5, 10.00, 30.00, 12)
        """,
        UUID.randomUUID(),
        owner.pharmacyId(),
        productId);

    String bearer = bearer(owner.token());
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "report-cash")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill("Ada", "9999999999", "cash", productId, 2)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "report-beena-cash")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill("Beena", "9886011111", "cash", productId, 1)))
        .andExpect(status().isCreated());
    jdbc.update(
        "update patient set credit_limit = 1000.00 where pharmacy_id = ? and phone = ?",
        owner.pharmacyId(),
        "9886011111");
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "report-udhaar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill("Beena", "9886011111", "udhaar", productId, 1)))
        .andExpect(status().isCreated());

    JsonNode sales =
        body(
            mvc.perform(
                    get("/pharmacy/reports/sales-summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andReturn());
    assertThat(sales.path("worksheet").asBoolean()).isTrue();
    assertThat(sales.path("disclaimer").asText())
        .isEqualTo("These figures are a management worksheet, not a filed return.");
    assertThat(sales.path("asOfToday").asBoolean()).isFalse();
    assertThat(amount(sales, "Cash sales")).isEqualTo("90.00");
    assertThat(amount(sales, "UPI sales")).isEqualTo("0.00");
    assertThat(amount(sales, "Card sales")).isEqualTo("0.00");
    assertThat(amount(sales, "Credit sales")).isEqualTo("30.00");
    assertThat(amount(sales, "Online sales")).isEqualTo("0.00");
    assertThat(sales.path("note").asText()).contains("3 bills");

    JsonNode dues =
        body(
            mvc.perform(
                    get("/pharmacy/reports/party-outstanding")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andReturn());
    assertThat(dues.path("worksheet").asBoolean()).isTrue();
    assertThat(dues.path("asOfToday").asBoolean()).isTrue();
    assertThat(dues.path("label").asText()).isEqualTo("As of today");
    assertThat(dues.path("rows")).hasSize(1);
    assertThat(dues.path("rows").get(0).path("party").asText()).isEqualTo("Beena");
    assertThat(dues.path("rows").get(0).path("phone").asText()).isEqualTo("9886011111");
    assertThat(dues.path("rows").get(0).path("outstanding").asText()).isEqualTo("30.00");
  }

  @Test
  void decemberReturnReversesNovemberSaleOnGstr1AndPnl() throws Exception {
    SignedIn owner = owner();
    String productId = "rpt" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required)
        values (?, ?, ?, 'Para', 0, false)
        """,
        UUID.randomUUID(),
        owner.pharmacyId(),
        productId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 5, 5, 10.00, 30.00, 18)
        """,
        UUID.randomUUID(),
        owner.pharmacyId(),
        productId);
    String bearer = bearer(owner.token());
    JsonNode created =
        body(
            mvc.perform(
                    post("/pharmacy/bills")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .header("Idempotency-Key", "report-cross-period")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bill("Ada", "9999999999", "cash", productId, 1)))
                .andExpect(status().isCreated())
                .andReturn());
    String number = created.path("bill").path("number").asText();
    jdbc.update(
        "update bill set sold_at = sold_at - interval '40 days' where pharmacy_id = ?",
        owner.pharmacyId());
    mvc.perform(
            post("/pharmacy/bills/" + number + "/returns")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lines\":[{\"position\":0,\"qty\":1}]}"))
        .andExpect(status().isCreated());
    java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
    java.time.YearMonth month = java.time.YearMonth.from(today);
    String from = month.atDay(1).toString();
    String to = month.atEndOfMonth().toString();
    JsonNode gstr1 =
        body(
            mvc.perform(
                    get("/pharmacy/reports/gstr1")
                        .param("from", from)
                        .param("to", to)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andReturn());
    assertThat(gstr1.path("rows")).isNotEmpty();
    assertThat(gstr1.path("rows").get(0).path("qty").asInt()).isNegative();
    JsonNode pnl =
        body(
            mvc.perform(
                    get("/pharmacy/reports/pnl")
                        .param("from", from)
                        .param("to", to)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andReturn());
    assertThat(amount(pnl, "Taxable sales")).startsWith("-");
  }

  private static String amount(JsonNode sheet, String particulars) {
    for (JsonNode row : sheet.path("rows")) {
      if (particulars.equals(row.path("particulars").asText())) {
        return row.path("amount").asText();
      }
    }
    return "";
  }

  private static String bill(String name, String phone, String tender, String productId, int qty) {
    return "{\"patientName\":\""
        + name
        + "\",\"patientPhone\":\""
        + phone
        + "\",\"tender\":\""
        + tender
        + "\",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"qty\":"
        + qty
        + "}]}";
  }

  private SignedIn owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(national, "pharmacy", "signup");
    String token = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    jdbcApprove(pharmacyId);
    return new SignedIn(token, pharmacyId);
  }

  @Autowired private JdbcTemplate jdbc;

  private void jdbcApprove(UUID pharmacyId) {
    jdbc.update(
        "update pharmacy set verification_status = 'approved', pharmacy_type = 'pharmacy' where id = ?",
        pharmacyId);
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

  private record SignedIn(String token, UUID pharmacyId) {}
}
