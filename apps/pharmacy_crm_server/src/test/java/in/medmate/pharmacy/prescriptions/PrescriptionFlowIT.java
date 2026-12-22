package in.medmate.pharmacy.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
class PrescriptionFlowIT {

  private static final byte[] PDF = "%PDF-1.4\n".getBytes();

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
  @Autowired private DocumentStore documents;

  @BeforeEach
  void reset() {
    jdbc.update("delete from medicine_request");
    jdbc.update("delete from prescription_upload_line");
    jdbc.update("delete from prescription_upload_page");
    jdbc.update("delete from prescription_upload");
  }

  @Test
  void pharmacistApprovesAnUploadAndAPharmacyOwnerCannotReadTheFile() throws Exception {
    String admin = admin();
    String pharmacistPhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + pharmacistPhone
                        + "\",\"displayName\":\"Nia\",\"subtypes\":[\"pharmacist\"]}"))
        .andExpect(status().isCreated());
    String pharmacist = token(pharmacistPhone, "staff", "login");

    String ownerPhone = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(ownerPhone, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(ownerPhone, "pharmacy", "signup");
    String owner = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    jdbc.update(
        "update pharmacy set verification_status = 'approved', accept_online_orders = true where id = ?",
        pharmacyId);

    String productId = "rx" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
        values (?, ?, ?, 'Crocin', 0, true, 100.00, 90.00)
        """,
        UUID.randomUUID(),
        pharmacyId,
        productId);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 4, 4, 10.00, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacyId,
        productId);

    String national = phone();
    String customer = token(national, "customer", "login");
    UUID accountId = accountId(national);
    String expires = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(30).toString();
    try {
      MockMultipartFile file = new MockMultipartFile("file", "dir/rx.pdf", "text/plain", PDF);
      String uploadId =
          body(mvc.perform(
                      multipart("/api/v1/customer/prescription-uploads")
                          .file(file)
                          .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                  .andExpect(status().isCreated())
                  .andExpect(jsonPath("$.data.status").value("pending"))
                  .andExpect(jsonPath("$.data.contentType").value("application/pdf"))
                  .andExpect(jsonPath("$.data.fileName").value("rx.pdf"))
                  .andExpect(jsonPath("$.data.pages.length()").value(1))
                  .andReturn())
              .path("id")
              .asText();

      MockMultipartFile photo =
          new MockMultipartFile(
              "file",
              "page.jpg",
              "image/jpeg",
              new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});
      String multiId =
          body(mvc.perform(
                      multipart("/api/v1/customer/prescription-uploads")
                          .file(file)
                          .file(photo)
                          .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                  .andExpect(status().isCreated())
                  .andExpect(jsonPath("$.data.pages.length()").value(2))
                  .andReturn())
              .path("id")
              .asText();
      mvc.perform(
              get("/api/v1/customer/prescription-uploads/" + multiId + "/file/1")
                  .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
          .andExpect(status().isOk())
          .andExpect(content().contentType("image/jpeg"));

      mvc.perform(
              get("/api/v1/prescription-uploads/" + uploadId + "/file")
                  .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.message").value("This action is not allowed."));

      mvc.perform(
              get("/api/v1/customer/prescription-uploads/" + uploadId + "/file")
                  .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
          .andExpect(status().isOk())
          .andExpect(content().contentType("application/pdf"))
          .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
          .andExpect(content().bytes(PDF));

      mvc.perform(
              post("/api/v1/prescription-uploads/" + uploadId + "/decision")
                  .header(HttpHeaders.AUTHORIZATION, bearer(pharmacist))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"decision":"approve","expiresOn":"%s","lines":[{"productId":"%s","qty":2}]}
                      """
                          .formatted(expires, productId)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.status").value("approved"))
          .andExpect(jsonPath("$.data.lines[0].qty").value(2))
          .andExpect(jsonPath("$.data.lines[0].name").value("Crocin"));

      mvc.perform(
              post("/api/v1/customer/prescription-uploads/" + uploadId + "/cart")
                  .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.lines[0].productId").value(productId))
          .andExpect(jsonPath("$.data.lines[0].qty").value(2))
          .andExpect(jsonPath("$.data.prescriptionUploadId").value(uploadId))
          .andExpect(jsonPath("$.data.prescription.items[0].status").value("VERIFIED"));

      String key =
          jdbc.queryForObject(
              "select object_key from prescription_upload where id = ?",
              String.class,
              UUID.fromString(uploadId));
      assertThat(documents.get(key)).isPresent();
      mvc.perform(
              delete("/api/v1/customer/profile")
                  .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
          .andExpect(status().isOk());
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from prescription_upload where account_id = ?",
                  Long.class,
                  accountId))
          .isEqualTo(2);
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from prescription_upload_line where upload_id = ?",
                  Long.class,
                  UUID.fromString(uploadId)))
          .isEqualTo(1);
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from medicine_request where account_id = ?",
                  Long.class,
                  accountId))
          .isZero();
      assertThat(documents.get(key)).isPresent();
      UUID attached =
          jdbc.query(
              "select prescription_upload_id from customer_cart where account_id = ?",
              rs -> rs.next() ? (UUID) rs.getObject(1) : UUID.randomUUID(),
              accountId);
      assertThat(attached).isEqualTo(UUID.fromString(uploadId));
      assertThat(
              jdbc.queryForObject(
                  "select disabled from account where id = ?", Boolean.class, accountId))
          .isTrue();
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

  private String token(String national, String type, String purpose) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national, type, purpose)))
        .andExpect(status().isOk());
    return verify(national, type, purpose).path("accessToken").asText();
  }

  private String admin() throws Exception {
    String national = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header(HttpHeaders.AUTHORIZATION, "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + national + "\"}"))
        .andExpect(status().isOk());
    return token(national, "admin", "login");
  }

  private JsonNode verify(String national, String type, String purpose) throws Exception {
    String code = sms.lastCode("+91" + national, purpose);
    return body(
        mvc.perform(json(post("/auth/otp/verify"), verifyBody(national, type, purpose, code)))
            .andExpect(status().isOk())
            .andReturn());
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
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
          "prescriptionRequired": true,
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
