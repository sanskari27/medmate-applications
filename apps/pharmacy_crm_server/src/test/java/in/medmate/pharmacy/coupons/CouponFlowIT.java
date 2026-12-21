package in.medmate.pharmacy.coupons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.nio.charset.StandardCharsets;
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
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class CouponFlowIT {

  private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};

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
  void pharmacyCouponPreviewsWithoutARedemption() throws Exception {
    SignedIn owner = owner();
    String customer = customer(phone());
    String code = "W" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    String body =
        mvc.perform(
                multipart("/pharmacy/coupons")
                    .file(coupon(code))
                    .file(new MockMultipartFile("banner", "banner.png", "image/png", PNG))
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.coupon.code").value(code))
            .andExpect(jsonPath("$.data.coupon.discountValue").value("10.00"))
            .andExpect(jsonPath("$.data.coupon.banner.contentType").value("image/png"))
            .andExpect(
                jsonPath("$.data.coupon.banner.url")
                    .value(
                        org.hamcrest.Matchers.startsWith(
                            "/pharmacies/" + owner.pharmacyId() + "/documents/coupon-")))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID couponId =
        UUID.fromString(json.readTree(body).path("data").path("coupon").path("id").asText());
    assertThat(
            jdbc.queryForObject(
                "select pharmacy_scope from coupon where id = ?", String.class, couponId))
        .isEqualTo("selected");
    assertThat(
            jdbc.queryForObject(
                "select owner_pharmacy_id from coupon where id = ?", UUID.class, couponId))
        .isEqualTo(owner.pharmacyId());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from coupon_pharmacy where coupon_id = ? and pharmacy_id = ?",
                Long.class,
                couponId,
                owner.pharmacyId()))
        .isEqualTo(1);

    mvc.perform(
            get("/api/v1/customer/pharmacies/" + owner.pharmacyId() + "/coupons")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.coupons[0].code").value(code))
        .andExpect(jsonPath("$.data.coupons[0].discountValue").value("10.00"))
        .andExpect(jsonPath("$.data.coupons[0].banner.contentType").value("image/png"))
        .andExpect(
            jsonPath("$.data.coupons[0].banner.url")
                .value(
                    org.hamcrest.Matchers.startsWith(
                        "/pharmacies/" + owner.pharmacyId() + "/documents/coupon-")));
    String banner =
        json.readTree(
                mvc.perform(
                        get("/api/v1/customer/pharmacies/" + owner.pharmacyId() + "/coupons")
                            .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .path("data")
            .path("coupons")
            .path(0)
            .path("banner")
            .path("url")
            .asText();
    mvc.perform(get(banner))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG))
        .andExpect(content().bytes(PNG));
    mvc.perform(get(banner).header(HttpHeaders.AUTHORIZATION, bearer(customer)))
        .andExpect(status().isOk())
        .andExpect(content().bytes(PNG));
    mvc.perform(get(banner).header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
        .andExpect(status().isOk())
        .andExpect(content().bytes(PNG));

    mvc.perform(
            post("/api/v1/customer/coupons/preview")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\""
                        + code.toLowerCase()
                        + "\",\"orderTotal\":\"500\",\"pharmacyId\":\""
                        + owner.pharmacyId()
                        + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.code").value(code))
        .andExpect(jsonPath("$.data.discount").value("50.00"))
        .andExpect(jsonPath("$.data.payable").value("450.00"))
        .andExpect(jsonPath("$.data.orderTotal").value("500.00"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from coupon_redemption where coupon_id = ?", Long.class, couponId))
        .isZero();
  }

  private MockMultipartFile coupon(String code) {
    String payload =
        "{\"code\":\""
            + code
            + "\",\"title\":\"Welcome offer\",\"discountType\":\"pct\",\"discountValue\":\"10.00\",\"pharmacyScope\":\"all\",\"pharmacyIds\":[]}";
    return new MockMultipartFile(
        "coupon", "coupon.json", "application/json", payload.getBytes(StandardCharsets.UTF_8));
  }

  private SignedIn owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(national, "pharmacy", "signup");
    String token = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    jdbc.update(
        "update pharmacy set verification_status = 'approved', pharmacy_type = 'pharmacy' where id = ?",
        pharmacyId);
    return new SignedIn(token, pharmacyId);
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
