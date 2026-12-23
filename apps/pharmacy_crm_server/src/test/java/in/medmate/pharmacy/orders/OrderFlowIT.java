package in.medmate.pharmacy.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class OrderFlowIT {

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
  void resetOrders() {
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
  void codCheckoutForOnePharmacyIsAcceptedAndDecrementsStock() throws Exception {
    OpenedPharmacy pharmacy = pharmacy();
    String productId = "ord" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
        values (?, ?, ?, 'B1', '2027-06', 4, 4, 10.00, 100.00, 0)
        """,
        UUID.randomUUID(),
        pharmacy.id(),
        productId);

    String national = phone();
    String customer = customer(national);
    UUID accountId = accountId(national);
    try {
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
                          .header("Idempotency-Key", "cod-once")
                          .contentType(MediaType.APPLICATION_JSON)
                          .content("{\"applyWallet\":false}"))
                  .andExpect(status().isOk())
                  .andExpect(jsonPath("$.data.orders.length()").value(1))
                  .andExpect(jsonPath("$.data.orders[0].status").value("CONFIRMATION_PENDING"))
                  .andExpect(jsonPath("$.data.orders[0].paymentStatus").value("PENDING"))
                  .andReturn())
              .path("orders")
              .path(0)
              .path("id")
              .asText();
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from customer_cart_line where account_id = ?",
                  Long.class,
                  accountId))
          .isZero();

      mvc.perform(
              post("/api/v1/customer/cart/checkout")
                  .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                  .header("Idempotency-Key", "cod-once")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.orders[0].id").value(orderId));
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from customer_cart_line where account_id = ?",
                  Long.class,
                  accountId))
          .isZero();

      String orderCsv =
          mvc.perform(
                  get("/api/v1/pharmacy/online-orders/export")
                      .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token()))
                      .accept(MediaType.parseMediaType("text/csv")))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(orderCsv)
          .startsWith("id,customer,phone,delivery,payment,items,payable,status,placed\n");
      assertThat(orderCsv).contains(orderId);
      mvc.perform(
              get("/api/v1/pharmacy/online-orders")
                  .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.orders[0].id").value(orderId));
      jdbc.update(
          "update customer_order set ship_receiver_name = null, ship_receiver_phone = null where"
              + " id = ?",
          UUID.fromString(orderId));
      String bareOrderCsv =
          mvc.perform(
                  get("/api/v1/pharmacy/online-orders/export")
                      .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token()))
                      .accept(MediaType.parseMediaType("text/csv")))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(bareOrderCsv).contains(orderId).doesNotContain("Asha");

      mvc.perform(
              post("/api/v1/pharmacy/online-orders/" + orderId + "/decision")
                  .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token()))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"decision\":\"accept\"}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.status").value("ASSIGNING_RIDER"));
      mvc.perform(
              get("/api/v1/pharmacy/online-orders")
                  .header(HttpHeaders.AUTHORIZATION, bearer(pharmacy.token())))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.orders[0].id").value(orderId))
          .andExpect(jsonPath("$.data.orders[0].status").value("ASSIGNING_RIDER"));
      mvc.perform(
              get("/api/v1/admin/orders")
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                  .param("q", "a%b_c")
                  .param("status", "ASSIGNING_RIDER")
                  .param("paymentStatus", "PENDING")
                  .param("paymentMethod", "COD")
                  .param("deliveryType", "STANDARD")
                  .param("prescription", "none")
                  .param("from", "2020-01-01T00:00:00Z")
                  .param("to", "2030-01-01T00:00:00Z")
                  .param("sort", "oldest"))
          .andExpect(status().isOk());
      mvc.perform(
              get("/api/v1/admin/orders")
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                  .param("prescription", "required")
                  .param("sort", "payable"))
          .andExpect(status().isOk());
      mvc.perform(get("/api/v1/admin/orders").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.orders[0].id").value(orderId));
      jdbc.update(
          """
          insert into order_parcel_photo (order_id, content_type, file_name, body, created_at)
          values (?, 'image/jpeg', 'parcel.jpg', ?, now())
          """,
          UUID.fromString(orderId),
          new byte[] {1, 2, 3});
      mvc.perform(
              get("/api/v1/admin/orders/" + orderId)
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.order.id").value(orderId));
      mvc.perform(
              get("/api/v1/admin/orders/" + orderId + "/parcel-photo")
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isOk())
          .andExpect(content().contentType("image/jpeg"));
      mvc.perform(
              get("/api/v1/admin/order-prescriptions")
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                  .param("status", "all"))
          .andExpect(status().isOk());
      mvc.perform(
              get("/api/v1/admin/order-prescriptions/" + orderId)
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isNotFound());
      mvc.perform(
              post("/api/v1/admin/order-prescriptions/" + orderId + "/decision")
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isBadRequest());
      assertThat(
              jdbc.queryForObject(
                  "select qty from inventory_batch where pharmacy_id = ? and product_id = ?",
                  Integer.class,
                  pharmacy.id(),
                  productId))
          .isEqualTo(3);
    } finally {
      jdbc.update("delete from inventory_batch where product_id = ?", productId);
      jdbc.update("delete from inventory_product where product_id = ?", productId);
    }
  }

  private UUID accountId(String national) {
    return jdbc.queryForObject(
        "select id from account where phone = ? and account_type = 'customer'",
        UUID.class,
        "+91" + national);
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
