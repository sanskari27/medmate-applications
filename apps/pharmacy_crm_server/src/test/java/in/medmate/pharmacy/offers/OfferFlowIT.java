package in.medmate.pharmacy.offers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
class OfferFlowIT {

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
  void createOnAStockedProductThenDelete() throws Exception {
    SignedIn owner = owner();
    String productId = "med" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    stock(owner.pharmacyId(), productId);

    String bearer = bearer(owner.token());
    mvc.perform(
            post("/pharmacy/offers")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(offer(productId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.offer.id").value("OFR-001"))
        .andExpect(jsonPath("$.data.offer.code").value("NAMMA25"))
        .andExpect(jsonPath("$.data.offer.type").value("pct"))
        .andExpect(jsonPath("$.data.offer.value").value("10.00"))
        .andExpect(jsonPath("$.data.offer.scope").value("product"))
        .andExpect(jsonPath("$.data.offer.target").value(productId))
        .andExpect(jsonPath("$.data.offer.active").value(true))
        .andExpect(jsonPath("$.data.offer.itemCount").value(1));
    mvc.perform(get("/pharmacy/offers").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.offers[0].id").value("OFR-001"))
        .andExpect(jsonPath("$.data.offers[0].code").value("NAMMA25"));
    String offerCsv =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("status", "")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(offerCsv).contains("NAMMA25");
    String activeHit =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("status", "active")
                    .param("q", "NAMMA")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(activeHit).contains("NAMMA25");
    String pausedOnly =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("status", "paused")
                    .param("q", "NAMMA")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(pausedOnly).doesNotContain("NAMMA25");
    String missedOffer =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("q", "zzz")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(missedOffer).doesNotContain("NAMMA25");
    assertThat(coupon(owner)).isEqualTo("NAMMA25");
    assertThat(batchQty(owner, productId)).isEqualTo(3);

    mvc.perform(
            patch("/pharmacy/offers/OFR-001")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Winter Sale\",\"active\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.offer.title").value("Winter Sale"))
        .andExpect(jsonPath("$.data.offer.active").value(false))
        .andExpect(jsonPath("$.data.offer.code").value("NAMMA25"));
    assertThat(active(owner)).isFalse();
    String activeOnly =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("status", "active")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(activeOnly).doesNotContain("NAMMA25");
    String pausedOffer =
        mvc.perform(
                get("/pharmacy/offers/export")
                    .param("status", "paused")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(pausedOffer).contains("NAMMA25").contains("paused");

    mvc.perform(delete("/pharmacy/offers/OFR-001").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isNoContent());
    mvc.perform(get("/pharmacy/offers").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.offers.length()").value(0));
    assertThat(count(owner)).isZero();
    assertThat(lastNumber(owner)).isEqualTo(1);
    assertThat(batchQty(owner, productId)).isEqualTo(3);

    insert(owner.pharmacyId(), "OFR-100", "Hundred", "pct", "100.00", "all", null);
    insert(owner.pharmacyId(), "OFR-500", "Flat", "flat", "500.00", "all", null);
    jdbc.update(
        "delete from offer where pharmacy_id = ? and code in ('OFR-100', 'OFR-500')",
        owner.pharmacyId());
    assertThatThrownBy(
            () -> insert(owner.pharmacyId(), "OFR-101", "Over", "pct", "100.01", "all", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                insert(owner.pharmacyId(), "OFR-161", "t".repeat(161), "pct", "10.00", "all", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () -> insert(owner.pharmacyId(), "OFR-102", "Loose", "pct", "10.00", "product", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(count(owner)).isZero();
    assertThat(lastNumber(owner)).isEqualTo(1);
  }

  private void stock(UUID pharmacyId, String productId) {
    jdbc.update(
        """
        insert into inventory_product (
          id, pharmacy_id, product_id, name, reorder_level, prescription_required)
        values (?, ?, ?, 'Crocin', 20, false)
        """,
        UUID.randomUUID(),
        pharmacyId,
        productId);
    jdbc.update(
        """
        insert into inventory_batch (
          id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 3, 2, 10.50, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacyId,
        productId);
  }

  private void insert(
      UUID pharmacyId,
      String code,
      String title,
      String type,
      String value,
      String scope,
      String productId) {
    jdbc.update(
        """
        insert into offer (
          id, pharmacy_id, code, title, coupon, discount_type, discount_value,
          scope, product_id, active, created_at)
        values (?, ?, ?, ?, 'LABEL', ?, ?, ?, ?, true, ?)
        """,
        UUID.randomUUID(),
        pharmacyId,
        code,
        title,
        type,
        new BigDecimal(value),
        scope,
        productId,
        Timestamp.from(Instant.parse("2026-12-13T08:00:00Z")));
  }

  private String coupon(SignedIn owner) {
    return jdbc.queryForObject(
        "select coupon from offer where pharmacy_id = ? and code = 'OFR-001'",
        String.class,
        owner.pharmacyId());
  }

  private boolean active(SignedIn owner) {
    return jdbc.queryForObject(
        "select active from offer where pharmacy_id = ? and code = 'OFR-001'",
        Boolean.class,
        owner.pharmacyId());
  }

  private int batchQty(SignedIn owner, String productId) {
    return jdbc.queryForObject(
        "select qty from inventory_batch where pharmacy_id = ? and product_id = ?",
        Integer.class,
        owner.pharmacyId(),
        productId);
  }

  private long count(SignedIn owner) {
    return jdbc.queryForObject(
        "select count(*) from offer where pharmacy_id = ?", Long.class, owner.pharmacyId());
  }

  private int lastNumber(SignedIn owner) {
    return jdbc.queryForObject(
        "select last_number from offer_code where pharmacy_id = ?",
        Integer.class,
        owner.pharmacyId());
  }

  private static String offer(String productId) {
    return "{\"title\":\"Monsoon Health Sale\",\"code\":\"namma25\",\"type\":\"pct\",\"value\":\"10.00\","
        + "\"scope\":\"product\",\"target\":\""
        + productId
        + "\"}";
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
