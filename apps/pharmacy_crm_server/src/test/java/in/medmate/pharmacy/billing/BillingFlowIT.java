package in.medmate.pharmacy.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.math.BigDecimal;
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
class BillingFlowIT {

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
  void cashBillFallsStockRetriesAndReturnsPartOfTheLine() throws Exception {
    SignedIn owner = owner();
    String productId = "bill" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
    assertThat(qty(owner, productId)).isEqualTo(5);
    jdbc.update("update pharmacy set invoice_prefix = 'INV-' where id = ?", owner.pharmacyId());

    String bearer = bearer(owner.token());
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "bill-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, 2)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.bill.number").value("INV-0001"))
        .andExpect(jsonPath("$.data.bill.billedBy").exists())
        .andExpect(jsonPath("$.data.bill.tender").value("cash"))
        .andExpect(jsonPath("$.data.bill.payable").value("60.00"))
        .andExpect(jsonPath("$.data.bill.subtotal").value("60.00"))
        .andExpect(jsonPath("$.data.bill.fee").value("0.00"))
        .andExpect(jsonPath("$.data.bill.lines[0].rate").value("10.00"))
        .andExpect(jsonPath("$.data.bill.lines[0].unitPrice").value("30.00"))
        .andExpect(jsonPath("$.data.bill.lines[0].qty").value(2));
    mvc.perform(
            get("/pharmacy/bills/customer")
                .param("phone", "9999999999")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.customer.known").value(true))
        .andExpect(jsonPath("$.data.customer.name").value("Ada"))
        .andExpect(jsonPath("$.data.customer.creditLimit").value("0.00"))
        .andExpect(jsonPath("$.data.customer.outstanding").value("0.00"));
    mvc.perform(
            get("/pharmacy/bills/customer")
                .param("phone", "9000000000")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.customer.known").value(false))
        .andExpect(jsonPath("$.data.customer.creditLimit").value("0.00"));
    assertThat(qty(owner, productId)).isEqualTo(3);
    assertThat(movements(owner, "sale")).isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "bill-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bill(productId, 1)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.bill.number").value("INV-0001"))
        .andExpect(jsonPath("$.data.bill.payable").value("60.00"));
    assertThat(qty(owner, productId)).isEqualTo(3);
    assertThat(movements(owner, "sale")).isEqualTo(1L);
    assertThat(bills(owner)).isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/bills/INV-0001/returns")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lines\":[{\"position\":0,\"qty\":1}]}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.saleReturn.number").value("RET-001"))
        .andExpect(jsonPath("$.data.saleReturn.amount").value("30.00"))
        .andExpect(jsonPath("$.data.saleReturn.lines[0].billPosition").value(0))
        .andExpect(jsonPath("$.data.saleReturn.lines[0].qty").value(1));
    assertThat(qty(owner, productId)).isEqualTo(4);
    assertThat(movements(owner, "sale_return")).isEqualTo(1L);
    assertThat(
            jdbc.queryForObject(
                "select rate from bill_line where pharmacy_id = ?",
                BigDecimal.class,
                owner.pharmacyId()))
        .isEqualByComparingTo("10.00");
    assertThat(
            jdbc.queryForObject(
                "select e_invoicing from pharmacy where id = ?", Boolean.class, owner.pharmacyId()))
        .isFalse();

    mvc.perform(get("/pharmacy/bills/INV-0001").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bill.lines[0].returnedQty").value(1))
        .andExpect(jsonPath("$.data.bill.tender").value("cash"));
    mvc.perform(get("/pharmacy/bills/RET-001").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bill").value(nullValue()))
        .andExpect(jsonPath("$.data.saleReturn.number").value("RET-001"))
        .andExpect(jsonPath("$.data.saleReturn.billNumber").value("INV-0001"))
        .andExpect(jsonPath("$.data.saleReturn.lines[0].qty").value(1));
    mvc.perform(get("/pharmacy/bills").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(25))
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.bills[0].number").value("RET-001"))
        .andExpect(jsonPath("$.data.bills[0].tender").value("return"))
        .andExpect(jsonPath("$.data.bills[0].payable").value("30.00"))
        .andExpect(jsonPath("$.data.bills[1].number").value("INV-0001"))
        .andExpect(jsonPath("$.data.bills[1].payable").value("60.00"))
        .andExpect(jsonPath("$.data.salesThisMonth").value("60.00"))
        .andExpect(jsonPath("$.data.returnsThisMonth").value("30.00"));
    String salesCsv =
        mvc.perform(
                get("/pharmacy/bills/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(salesCsv).startsWith("channel,number,customer,phone,tender,soldAt,items,payable\n");
    assertThat(salesCsv).contains("INV-0001").contains("return");
    jdbc.update(
        "update bill set tender = 'upi', tender_reference = 'UTR-9' where pharmacy_id = ?",
        owner.pharmacyId());
    String referencedCsv =
        mvc.perform(
                get("/pharmacy/bills/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(referencedCsv).contains("upi UTR-9");
    jdbc.update(
        "update bill set tender = 'cash', tender_reference = null where pharmacy_id = ?",
        owner.pharmacyId());
    String emptySalesCsv =
        mvc.perform(
                get("/pharmacy/bills/export")
                    .param("from", "2000-01-01")
                    .param("to", "2000-01-01")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(emptySalesCsv)
        .isEqualTo("channel,number,customer,phone,tender,soldAt,items,payable\n");
    mvc.perform(get("/pharmacy/bills").param("size", "1").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bills.length()").value(1))
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.bills[0].number").value("RET-001"));
    mvc.perform(
            get("/pharmacy/bills")
                .param("from", "2000-01-01")
                .param("to", "2000-01-01")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bills").isEmpty())
        .andExpect(jsonPath("$.data.total").value(0))
        .andExpect(jsonPath("$.data.salesThisMonth").value("60.00"))
        .andExpect(jsonPath("$.data.returnsThisMonth").value("30.00"));
    mvc.perform(
            get("/pharmacy/bills")
                .param("channel", "hospital")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(0));
    mvc.perform(
            get("/pharmacy/bills")
                .param("channel", "shop")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest());
    mvc.perform(
            get("/pharmacy/bills")
                .param("tender", "cash")
                .param("paid", "paid")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1));
    mvc.perform(
            get("/pharmacy/bills")
                .param("tender", "return")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.bills[0].number").value("RET-001"));
    mvc.perform(
            get("/pharmacy/bills").param("tender", "upi").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(0));
    mvc.perform(
            get("/pharmacy/bills")
                .param("paid", "unpaid")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(0));
    mvc.perform(
            get("/pharmacy/bills")
                .param("tender", "cheque")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest());
    mvc.perform(
            get("/pharmacy/bills").param("paid", "owing").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/pharmacy/bills/INV-0001/returns")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lines\":[{\"position\":0,\"qty\":2}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Return is more than the quantity sold"));
    assertThat(qty(owner, productId)).isEqualTo(4);

    MvcResult createdHospital =
        mvc.perform(
                post("/pharmacy/hospitals")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"name\":\"City Hospital\",\"phone\":\"9886012345\",\"contactName\":\"Ada\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    String hospitalId = body(createdHospital).path("hospital").path("id").asText();
    String hospitalCsv =
        mvc.perform(
                get("/pharmacy/hospitals/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(hospitalCsv).contains("City Hospital");
    mvc.perform(
            post("/pharmacy/hospitals/" + hospitalId + "/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .header("Idempotency-Key", "hosp-bill-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"lines\":[{\"productId\":\""
                        + productId
                        + "\",\"batchNo\":\"B1\",\"qty\":1}]}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.bill.channel").value("hospital"))
        .andExpect(jsonPath("$.data.bill.payable").value("10.00"));
    mvc.perform(get("/pharmacy/bills").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(3))
        .andExpect(jsonPath("$.data.bills[0].channel").value("hospital"))
        .andExpect(jsonPath("$.data.bills[0].payable").value("10.00"))
        .andExpect(jsonPath("$.data.salesThisMonth").value("70.00"))
        .andExpect(jsonPath("$.data.netThisMonth").value("40.00"));
    mvc.perform(
            get("/pharmacy/bills")
                .param("channel", "hospital")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1));
  }

  private int qty(SignedIn owner, String productId) {
    return jdbc.queryForObject(
        "select qty from inventory_batch where pharmacy_id = ? and product_id = ?",
        Integer.class,
        owner.pharmacyId(),
        productId);
  }

  private long movements(SignedIn owner, String kind) {
    return jdbc.queryForObject(
        "select count(*) from inventory_movement where pharmacy_id = ? and kind = ?",
        Long.class,
        owner.pharmacyId(),
        kind);
  }

  private long bills(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from bill where pharmacy_id = ?", Long.class, owner.pharmacyId());
  }

  private static String bill(String productId, int qty) {
    return "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"qty\":"
        + qty
        + "}]}";
  }

  private static String purchase(String productId) {
    return "{\"distributorId\":\"DST-001\",\"invoiceNo\":\"BILL-1\",\"invoiceDate\":\"2026-12-01\",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"expiry\":\"2027-06\",\"qty\":5,\"freeQty\":0,\"rate\":\"10.00\",\"mrp\":\"30.00\",\"gst\":12}]}";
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
