package in.medmate.pharmacy.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class CustomerFlowIT {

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
    jdbc.update("delete from app_section_category_image");
    jdbc.update("delete from app_section_category");
    jdbc.update("delete from app_section");
    jdbc.update("delete from wallet_entry");
    jdbc.update("delete from customer_wallet");
    jdbc.update("delete from customer_partner_interest");
    jdbc.update("delete from customer_delivery_address");
    jdbc.update("delete from customer_privacy");
    jdbc.update("delete from customer_profile");
  }

  @Test
  void customerSavesABengaluruAddressAndDeleteErasesIt() throws Exception {
    UUID pharmacyId = pharmacy();
    String national = phone();
    String token = customer(national);
    mvc.perform(get("/api/v1/customer/profile").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.profile.allergies").isEmpty());
    UUID accountId = accountId(national);
    UUID patientId = UUID.randomUUID();
    jdbc.update(
        """
        insert into patient (
            id, pharmacy_id, phone, name, orders, units, spent, paid_spend, rx,
            first_at, first_number, last_at, udhaar_given, udhaar_returned, repaid, redeemed_points, note)
        values (?, ?, ?, 'Ada', 1, 1, 10, 10, false, now(), 'B1', now(), 0, 0, 0, 0, 'morning dose')
        """,
        patientId,
        pharmacyId,
        national);
    mvc.perform(
            put("/api/v1/customer/profile")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Asha Rao\",\"email\":\"Asha.Rao@Example.com\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.profile.displayName").value("Asha Rao"))
        .andExpect(jsonPath("$.data.profile.email").value("asha.rao@example.com"));
    assertThat(
            jdbc.queryForObject(
                "select display_name from account where id = ?", String.class, accountId))
        .isEqualTo("Asha Rao");
    assertThat(
            jdbc.queryForObject(
                "select customer_account_id from patient where id = ?", UUID.class, patientId))
        .isEqualTo(accountId);
    assertThat(
            jdbc.queryForObject("select note from patient where id = ?", String.class, patientId))
        .isEqualTo("morning dose");

    mvc.perform(
            put("/api/v1/customer/privacy")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"permissions\":{\"location\":true,\"notifications\":false,\"camera\":false},\"consents\":{\"health\":false,\"usage\":false,\"offers\":false,\"payments\":false}}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.privacy.permissions.location").value(true));
    mvc.perform(
            post("/api/v1/customer/partner-interest")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"pharmacyName\":\"Example Pharmacy\",\"area\":\"Sample Layout\",\"phone\":\"9800011122\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").exists());

    mvc.perform(
            post("/api/v1/customer/addresses")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(address("560 001")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.address.pincode").value("560001"))
        .andExpect(jsonPath("$.data.address.selected").value(true))
        .andExpect(jsonPath("$.data.address.city").value("Bengaluru"));
    mvc.perform(
            post("/api/v1/customer/addresses")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(address("560002").replace("Home", "Work")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.address.label").value("work"))
        .andExpect(jsonPath("$.data.address.selected").value(true));
    mvc.perform(
            post("/api/v1/customer/addresses")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(address("400001")))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message").value("We deliver across Bengaluru (pincodes starting 560)"));
    mvc.perform(get("/api/v1/customer/addresses").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.addresses.length()").value(2));
    assertThat(
            jdbc.queryForObject(
                "select label from customer_delivery_address where account_id = ? and selected",
                String.class,
                accountId))
        .isEqualTo("work");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from customer_delivery_address where account_id = ? and selected",
                Long.class,
                accountId))
        .isEqualTo(1);
    String nearby =
        mvc.perform(
                get("/api/v1/customer/pharmacies/nearby")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(nearby).contains(pharmacyId.toString());
    assertThat(nearby).contains("Sample Pharmacy");

    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, 'DR-A', 'Alpha', 0, false, 20.00, 18.00)
        """,
        UUID.randomUUID(),
        pharmacyId);
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, 'DR-B', 'Beta', 0, true, 30.00, 25.00)
        """,
        UUID.randomUUID(),
        pharmacyId);
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, 'DR-C', 'Gamma', 0, false, 40.00, 35.00)
        """,
        UUID.randomUUID(),
        pharmacyId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, 'DR-A', 'B1', '2027-06', 4, 4, 10.00, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacyId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, 'DR-B', 'B1', '2027-06', 4, 4, 10.00, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacyId);
    mvc.perform(
            get("/api/v1/customer/pharmacies/" + pharmacyId + "/catalog")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .param("page", "1")
                .param("size", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.items.length()").value(1))
        .andExpect(jsonPath("$.data.items[0].name").value("Alpha"))
        .andExpect(jsonPath("$.data.items[0].onlinePrice").value("18.00"));
    jdbc.update(
        "update inventory_product set online_sellable = false where pharmacy_id = ? and product_id = 'DR-A'",
        pharmacyId);
    mvc.perform(
            get("/api/v1/customer/pharmacies/" + pharmacyId + "/catalog")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .param("page", "1")
                .param("size", "25"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.items[0].name").value("Beta"));
    mvc.perform(get("/api/v1/customer/wallet").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.wallet.balance").value(0))
        .andExpect(jsonPath("$.data.wallet.referralCode").isNotEmpty());

    mvc.perform(delete("/api/v1/customer/profile").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk());
    assertThat(count("customer_delivery_address", accountId)).isEqualTo(2);
    assertThat(count("customer_profile", accountId)).isEqualTo(1);
    assertThat(count("customer_privacy", accountId)).isEqualTo(1);
    assertThat(count("customer_partner_interest", accountId)).isEqualTo(1);
    assertThat(count("customer_wallet", accountId)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from wallet_entry where customer_id = ?", Long.class, accountId))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select disabled from account where id = ?", Boolean.class, accountId))
        .isTrue();
    assertThat(
            jdbc.queryForObject("select count(*) from account where id = ?", Long.class, accountId))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject("select note from patient where id = ?", String.class, patientId))
        .isEqualTo("morning dose");
    mvc.perform(get("/api/v1/customer/profile").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void customersReadPublishedSections() throws Exception {
    String admin = admin();
    String token = customer(phone());
    mvc.perform(
            post("/api/v1/app-sections")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Hidden from customers\"}"))
        .andExpect(status().isForbidden());
    String section =
        body(mvc.perform(
                    post("/api/v1/app-sections")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"title\":\"Seasonal\",\"published\":true,\"categories\":[{\"name\":\"Pain\",\"images\":[\"https://cdn.example/a.png\"]}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.section.published").value(true))
                .andReturn())
            .path("section")
            .path("id")
            .asText();
    mvc.perform(
            post("/api/v1/app-sections")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Draft\",\"published\":false}"))
        .andExpect(status().isCreated());
    mvc.perform(
            get("/api/v1/customer/app-sections").header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sections.length()").value(1))
        .andExpect(jsonPath("$.data.sections[0].title").value("Seasonal"));
    mvc.perform(
            put("/api/v1/app-sections/" + section)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Seasonal care\",\"published\":true,\"position\":2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.section.title").value("Seasonal care"));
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

  private long count(String table, UUID accountId) {
    String column = "customer_wallet".equals(table) ? "customer_id" : "account_id";
    return jdbc.queryForObject(
        "select count(*) from " + table + " where " + column + " = ?", Long.class, accountId);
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

  private static String address(String pincode) {
    return """
        {"label":"Home","line1":"12 Sample Street","line2":"Sample Layout","city":"Bengaluru","pincode":"%s","latitude":12.9716,"longitude":77.5946,"receiverName":"Asha Rao","receiverPhone":"9800011122","selected":true}
        """
        .formatted(pincode);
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
