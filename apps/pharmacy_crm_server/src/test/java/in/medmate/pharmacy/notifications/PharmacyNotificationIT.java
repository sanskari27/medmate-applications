package in.medmate.pharmacy.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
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
class PharmacyNotificationIT {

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
    jdbc.update("delete from pharmacy_notification");
    jdbc.update("delete from rider_ride_offers");
    jdbc.update("delete from order_offers");
    jdbc.update("delete from cashfree_event");
    jdbc.update("delete from customer_order_event");
    jdbc.update("delete from customer_order_line");
    jdbc.update("delete from customer_order_pharmacy");
    jdbc.update("delete from rider_duty");
    jdbc.update("delete from rider_cash_entry");
    jdbc.update("delete from pharmacy_payout");
    jdbc.update("delete from customer_order");
    jdbc.update("delete from order_checkout");
  }

  @Test
  void checkoutPersistsANewOrderNoticeThatTheOwnerCanClear() throws Exception {
    OpenedPharmacy pharmacy = pharmacy();
    String productId = "ntf" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
        values (?, ?, ?, 'Crocin', 0, false, 100.00, 90.00)
        """,
        UUID.randomUUID(),
        pharmacy.id(),
        productId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 4, 4, 10.00, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacy.id(),
        productId);

    mvc.perform(
            get("/pharmacy/notifications/stream")
                .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token()))
                .accept(MediaType.TEXT_EVENT_STREAM))
        .andExpect(request().asyncStarted());

    String customer = customer(phone());
    mvc.perform(
            post("/api/v1/customer/addresses")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"label":"Home","line1":"12 Sample Street","line2":"Sample Layout","city":"Bengaluru","pincode":"560001",
                     "latitude":12.9716,"longitude":77.5946,"receiverName":"Asha","receiverPhone":"9800011122",
                     "selected":true}
                    """))
        .andExpect(status().isCreated());
    mvc.perform(
            put("/api/v1/customer/cart/lines")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":\"" + productId + "\",\"qty\":1}"))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/v1/customer/cart/pharmacies")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pharmacyIds\":[\"" + pharmacy.id() + "\"]}"))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/v1/customer/cart/payment-method")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"cod\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/v1/customer/cart/delivery-type")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"standard\"}"))
        .andExpect(status().isOk());
    String orderId =
        body(mvc.perform(
                    post("/api/v1/customer/cart/checkout")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .header("Idempotency-Key", "notice-once")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applyWallet\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orders[0].status").value("CONFIRMATION_PENDING"))
                .andReturn())
            .path("orders")
            .path(0)
            .path("id")
            .asText();

    JsonNode inbox =
        body(
            mvc.perform(
                    get("/pharmacy/notifications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notifications[0].type").value("order_new"))
                .andExpect(jsonPath("$.data.notifications[0].subjectId").value(orderId))
                .andReturn());
    String noticeId = inbox.path("notifications").path(0).path("id").asText();
    mvc.perform(
            delete("/pharmacy/notifications/" + noticeId)
                .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
        .andExpect(status().isOk());
    mvc.perform(
            get("/pharmacy/notifications")
                .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.notifications.length()").value(0));

    jdbc.update(
        """
        insert into pharmacy_notification (
            id, pharmacy_id, type, title, body, subject_id, href, dedupe_key, created_at)
        values (?, ?, 'stock_low', 'Low stock', '1 product is low stock', '2026-12-21',
            '/inventory?filter=low', 'stock-low:2026-12-21', now())
        """,
        UUID.randomUUID(),
        pharmacy.id());
    mvc.perform(
            delete("/pharmacy/notifications")
                .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pharmacy_notification where pharmacy_id = ? and cleared_at is null",
                Long.class,
                pharmacy.id()))
        .isZero();
  }

  private OpenedPharmacy pharmacy() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode verified = verify(national, "pharmacy", "signup");
    UUID pharmacyId = UUID.fromString(verified.path("account").path("pharmacyId").asText());
    jdbc.update(
        """
        update pharmacy
        set verification_status = 'approved', accept_online_orders = true,
            latitude = 12.9716, longitude = 77.5946, name = 'Sample Pharmacy',
            address = '12 Sample Street', city = 'Bengaluru', invoice_prefix = 'INV-'
        where id = ?
        """,
        pharmacyId);
    return new OpenedPharmacy(pharmacyId, verified.path("accessToken").asText());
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

  private record OpenedPharmacy(UUID id, String token) {}
}
