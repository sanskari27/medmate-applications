package in.medmate.pharmacy.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class CartFlowIT {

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
  void resetCarts() {
    jdbc.update("delete from customer_cart_pharmacy");
    jdbc.update("delete from customer_cart_line");
    jdbc.update("delete from customer_cart");
  }

  @Test
  void addsALineFromTheOnlinePriceAndRejectsAnUnknownPharmacy() throws Exception {
    UUID pharmacyId = pharmacy();
    String productId = "cart" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String admin = admin();
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId)))
        .andExpect(status().isCreated());
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, ?, 'Shelf name', 0, false, 100.00, 90.00)
        """,
        UUID.randomUUID(),
        pharmacyId,
        productId);

    String national = phone();
    String token = customer(national);
    UUID accountId = accountId(national);
    try {
      mvc.perform(
              put("/api/v1/customer/cart/lines")
                  .header(HttpHeaders.AUTHORIZATION, bearer(token))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"productId\":\"" + productId + "\",\"qty\":2}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.lines[0].name").value("Crocin"))
          .andExpect(jsonPath("$.data.lines[0].onlineMrp").value("100.00"))
          .andExpect(jsonPath("$.data.lines[0].onlinePrice").value("90.00"))
          .andExpect(jsonPath("$.data.lines[0].lineTotal").value("180.00"))
          .andExpect(jsonPath("$.data.totals.payable").value("195.00"));

      UUID missing = UUID.randomUUID();
      mvc.perform(
              put("/api/v1/customer/cart/pharmacies")
                  .header(HttpHeaders.AUTHORIZATION, bearer(token))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"pharmacyIds\":[\"" + missing + "\"]}"))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.message").value("Pharmacy was not found"));
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from customer_cart_pharmacy where account_id = ?",
                  Long.class,
                  accountId))
          .isZero();

      mvc.perform(
              put("/api/v1/customer/cart/pharmacies")
                  .header(HttpHeaders.AUTHORIZATION, bearer(token))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"pharmacyIds\":[\"" + pharmacyId + "\"]}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.pharmacies[0].payable").value("180.00"))
          .andExpect(jsonPath("$.data.stacks[0].pharmacies[0].payable").value("180.00"))
          .andExpect(jsonPath("$.data.stacks[0].estimatedTotal").value("180.00"));
      jdbc.update(
          "insert into pharmacy_hours (id, pharmacy_id, day, closed) values (?, ?, 'monday', true)",
          UUID.randomUUID(),
          pharmacyId);
      mvc.perform(get("/api/v1/customer/cart").header(HttpHeaders.AUTHORIZATION, bearer(token)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.lines[0].lineTotal").value("180.00"))
          .andExpect(jsonPath("$.data.checkoutBlockers[1]").value("PHARMACY_CLOSED"));
      jdbc.update("delete from pharmacy_hours where pharmacy_id = ?", pharmacyId);
      jdbc.update(
          "update inventory_product set online_sellable = false where pharmacy_id = ? and product_id = ?",
          pharmacyId,
          productId);
      mvc.perform(get("/api/v1/customer/cart").header(HttpHeaders.AUTHORIZATION, bearer(token)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.unfulfillableItems[0]").value(productId))
          .andExpect(jsonPath("$.data.checkoutAllowed").value(false));
    } finally {
      jdbc.update("delete from inventory_product where product_id = ?", productId);
    }
  }

  private UUID accountId(String national) {
    return jdbc.queryForObject(
        "select id from account where phone = ? and account_type = 'customer'",
        UUID.class,
        "+91" + national);
  }

  private UUID pharmacy() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    UUID pharmacyId =
        UUID.fromString(
            verify(national, "pharmacy", "signup").path("account").path("pharmacyId").asText());
    jdbc.update(
        """
        update pharmacy
        set verification_status = 'approved', accept_online_orders = true,
            latitude = 12.9716, longitude = 77.5946, name = 'Sample Pharmacy',
            address = '12 Sample Street', city = 'Bengaluru'
        where id = ?
        """,
        pharmacyId);
    return pharmacyId;
  }

  private String customer(String national) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national, "customer", "login")))
        .andExpect(status().isOk());
    return verify(national, "customer", "login").path("accessToken").asText();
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

  private static String drug(String id) {
    return """
        {
          "productId": "%s",
          "productName": "Crocin",
          "marketerName": "GSK",
          "marketerAddress": "Mumbai",
          "sourceFile": "sheet.csv",
          "prescriptionRequired": false,
          "package": "Strip",
          "mrp": 25,
          "categories": ["Pain"],
          "ingredients": [{"name": "Paracetamol", "strength": "500 mg"}]
        }
        """
        .formatted(id);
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
