package in.medmate.pharmacy.distributors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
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
class DistributorFlowIT {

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
    jdbc.update("delete from distributor_transaction");
    jdbc.update("delete from distributor");
  }

  @Test
  void aPaymentCannotExceedOutstandingAndARetryDoesNotPayTwice() throws Exception {
    SignedIn owner = owner();
    String created =
        mvc.perform(
                post("/pharmacy/distributors")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"name\":\"North Wind Wholesale\",\"phone\":\"9000000000\","
                            + "\"openingBalanceRupees\":10000}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.distributor.id").value("DST-001"))
            .andExpect(jsonPath("$.data.distributor.paymentTerms").value("30 days credit"))
            .andExpect(jsonPath("$.data.distributor.openingBalanceRupees").value(10000))
            .andExpect(jsonPath("$.data.distributor.outstandingRupees").value(10000))
            .andExpect(jsonPath("$.data.distributor.transactions").isEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(created).doesNotContain("paise");

    mvc.perform(
            get("/pharmacy/distributors").header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distributors[0].id").value("DST-001"))
        .andExpect(jsonPath("$.data.distributors[0].outstandingRupees").value(10000))
        .andExpect(jsonPath("$.data.distributors[0].transactions").doesNotExist());
    String distributorCsv =
        mvc.perform(
                get("/pharmacy/distributors/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(distributorCsv).contains("North Wind Wholesale").contains("name,contactPerson");
    String missedDistributor =
        mvc.perform(
                get("/pharmacy/distributors/export")
                    .param("q", "zzz")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(missedDistributor).doesNotContain("North Wind Wholesale");
    String hitDistributor =
        mvc.perform(
                get("/pharmacy/distributors/export")
                    .param("q", "North")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(hitDistributor).contains("North Wind Wholesale");
    mvc.perform(
            patch("/pharmacy/distributors/DST-001")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"gstin\":\"29AAAAA0000A1Z5\",\"contactPerson\":\"Kiran Rao\","
                        + "\"email\":\"desk@northwind.test\"}"))
        .andExpect(status().isOk());
    assertThat(exportDistributors(owner, "29aaaaa0000a1z5")).contains("North Wind Wholesale");
    assertThat(exportDistributors(owner, "9000000000")).contains("North Wind Wholesale");
    assertThat(exportDistributors(owner, "kiran")).contains("North Wind Wholesale");
    assertThat(exportDistributors(owner, "northwind.test")).contains("North Wind Wholesale");
    mvc.perform(
            get("/pharmacy/distributors/DST-001")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distributor.city").value(nullValue()));
    mvc.perform(
            patch("/pharmacy/distributors/DST-001")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"city\":\"Mysuru\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distributor.city").value("Mysuru"))
        .andExpect(jsonPath("$.data.distributor.outstandingRupees").value(10000));
    assertThat(exportDistributors(owner, "mysuru")).contains("North Wind Wholesale");
    mvc.perform(
            get("/pharmacy/distributors/DST-001/payments")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.payments").isEmpty())
        .andExpect(jsonPath("$.data.openingBalanceRupees").value(10000))
        .andExpect(jsonPath("$.data.total").value(0));

    mvc.perform(
            post("/pharmacy/distributors/DST-001/payments")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .header("Idempotency-Key", "pay-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountRupees\":10000,\"mode\":\"upi\",\"note\":\"settled\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distributor.outstandingRupees").value(0))
        .andExpect(jsonPath("$.data.distributor.transactions[0].id").value("TXN-001"))
        .andExpect(jsonPath("$.data.distributor.transactions[0].amountRupees").value(10000))
        .andExpect(jsonPath("$.data.distributor.transactions[0].runningBalanceRupees").value(0));
    mvc.perform(
            post("/pharmacy/distributors/DST-001/payments")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .header("Idempotency-Key", "pay-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountRupees\":1,\"mode\":\"cash\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distributor.outstandingRupees").value(0))
        .andExpect(jsonPath("$.data.distributor.transactions.length()").value(1));
    mvc.perform(
            post("/pharmacy/distributors/DST-001/payments")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .header("Idempotency-Key", "pay-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountRupees\":1,\"mode\":\"cash\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Payment is more than the outstanding"));
    mvc.perform(
            patch("/pharmacy/distributors/DST-001")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"openingBalanceRupees\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Opening balance is locked"));

    assertThat(
            jdbc.queryForObject(
                "select count(*) from distributor_transaction where pharmacy_id = ? and type = 'payment'",
                Long.class,
                owner.pharmacyId()))
        .isEqualTo(1L);
    assertThat(
            jdbc.queryForObject(
                "select actor_account_id from distributor_transaction where pharmacy_id = ?",
                UUID.class,
                owner.pharmacyId()))
        .isEqualTo(owner.accountId());
    assertThat(
            jdbc.queryForObject(
                "select amount_rupees from distributor_transaction where pharmacy_id = ?",
                Integer.class,
                owner.pharmacyId()))
        .isEqualTo(10000);
    mvc.perform(
            get("/pharmacy/distributors/DST-001/payments?page=1&size=25")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.paymentTotalRupees").value(10000))
        .andExpect(jsonPath("$.data.payments[0].runningBalanceRupees").value(0))
        .andExpect(jsonPath("$.data.openingBalanceRupees").value(10000));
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

  private String exportDistributors(SignedIn owner, String q) throws Exception {
    return mvc.perform(
            get("/pharmacy/distributors/export")
                .param("q", q)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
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
