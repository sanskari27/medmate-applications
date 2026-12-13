package in.medmate.pharmacy.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class CrmFlowIT {

  private static final String PHONE = "8123456789";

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
  void udhaarOpensThePatientFileAndACardBillDoesNotIncreaseIt() throws Exception {
    SignedIn owner = owner();
    String productId = "crm" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String admin = admin();
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/distributors")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North Wind Wholesale\",\"phone\":\"9000000000\"}"))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(purchase(productId)))
        .andExpect(status().isCreated());
    jdbc.update("update pharmacy set invoice_prefix = 'INV-' where id = ?", owner.pharmacyId());
    String bearer = bearer(owner.token());

    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "cash-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, "Ada", "cash", 1)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "walk-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, "Walk-in", "cash", 1)))
        .andExpect(status().isCreated());
    assertThat(patients(owner)).isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "udhaar-too-soon")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, "Ada", "udhaar", 2)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Udhaar is above the credit limit"));
    assertThat(
            jdbc.update(
                "update patient set credit_limit = 1000.00 where pharmacy_id = ? and phone = ?",
                owner.pharmacyId(),
                PHONE))
        .isEqualTo(1);

    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "udhaar-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, "Ada", "udhaar", 2)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.bill.tender").value("udhaar"))
        .andExpect(jsonPath("$.data.bill.payable").value("60.00"));
    mvc.perform(get("/pharmacy/patients/" + PHONE).header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.patient.phone").value(PHONE))
        .andExpect(jsonPath("$.data.patient.name").value("Ada"))
        .andExpect(jsonPath("$.data.patient.outstanding").value("60.00"))
        .andExpect(jsonPath("$.data.patient.points").value(0));
    mvc.perform(get("/pharmacy/patients").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.patients[0].creditOutstanding").value("60.00"))
        .andExpect(jsonPath("$.data.total").value(1));

    mvc.perform(
            post("/pharmacy/patients/" + PHONE + "/repayments")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "repay-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":\"10.00\",\"mode\":\"upi\",\"note\":\"Counter\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.repayment.code").value("CR-001"))
        .andExpect(jsonPath("$.data.repayment.amount").value("10.00"));
    mvc.perform(
            post("/pharmacy/patients/" + PHONE + "/repayments")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "repay-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":\"10.00\",\"mode\":\"upi\",\"note\":\"Counter\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.repayment.code").value("CR-001"));
    assertThat(repayments(owner)).isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "card-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, "Ada", "card", 4)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.bill.payable").value("120.00"));
    mvc.perform(get("/pharmacy/patients/" + PHONE).header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.patient.outstanding").value("50.00"))
        .andExpect(jsonPath("$.data.patient.points").value(1));

    mvc.perform(get("/pharmacy/patients/export").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("text/csv"))
        .andExpect(content().string(org.hamcrest.Matchers.containsString(PHONE)));
    assertThat(exports(owner)).isEqualTo(1L);
  }

  private long patients(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from patient where pharmacy_id = ?", Long.class, owner.pharmacyId());
  }

  private long repayments(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from credit_repayment where pharmacy_id = ?",
        Long.class,
        owner.pharmacyId());
  }

  private long exports(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from patient_export where pharmacy_id = ?",
        Long.class,
        owner.pharmacyId());
  }

  private static String bill(String productId, String name, String tender, int qty) {
    String reference =
        "card".equals(tender) || "upi".equals(tender) ? ",\"tenderReference\":\"CARD-1\"" : "";
    return "{\"patientName\":\""
        + name
        + "\",\"patientPhone\":\""
        + PHONE
        + "\",\"tender\":\""
        + tender
        + "\""
        + reference
        + ",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"qty\":"
        + qty
        + "}]}";
  }

  private static String purchase(String productId) {
    return "{\"distributorId\":\"DST-001\",\"invoiceNo\":\"CRM-1\",\"invoiceDate\":\"2026-12-01\",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"expiry\":\"2027-06\",\"qty\":20,\"freeQty\":0,\"rate\":\"10.00\",\"mrp\":\"30.00\",\"gst\":12}]}";
  }

  private static String drug(String id) {
    return """
        {"productId":"%s","productName":"Para","marketerName":"GSK","prescriptionRequired":false,"package":"Strip","mrp":30,"categories":["Pain"],"ingredients":[{"name":"Paracetamol","strength":"500 mg"}]}
        """
        .formatted(id);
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

  private String admin() throws Exception {
    String national = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header(HttpHeaders.AUTHORIZATION, "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + national + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(json(post("/auth/otp/send"), otp(national, "admin", "login")))
        .andExpect(status().isOk());
    return verify(national, "admin", "login").path("accessToken").asText();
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
