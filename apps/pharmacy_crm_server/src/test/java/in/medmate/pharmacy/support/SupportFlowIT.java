package in.medmate.pharmacy.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class SupportFlowIT {

  private static final byte[] PNG =
      new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};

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
    jdbc.update("delete from otp_dispatch");
    jdbc.update("delete from support_message");
    jdbc.update("delete from support_case");
    jdbc.update("delete from support_faq");
  }

  @Test
  void ownerOpensACaseThatSupportClaimsRepliesAndTheOwnerResolves() throws Exception {
    String admin = admin();
    String supportPhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + supportPhone
                        + "\",\"displayName\":\"Nia\",\"subtypes\":[\"support\"]}"))
        .andExpect(status().isCreated());
    String support = token(supportPhone, "staff", "login");

    String ownerPhone = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(ownerPhone, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(ownerPhone, "pharmacy", "signup");
    String owner = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    UUID ownerId = UUID.fromString(signedUp.path("account").path("id").asText());
    jdbc.update(
        "update pharmacy set verification_status = 'approved', name = 'Sri Sai Medicals' where id = ?",
        pharmacyId);
    jdbc.update("update account set display_name = 'Ada' where id = ?", ownerId);

    mvc.perform(get("/api/v1/support/cases")).andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/support/cases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"kind\":\"ticket\",\"subject\":\"GST\",\"category\":\"Billing\",\"orderId\":\"bad ref\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Order reference is not valid."));

    String caseId =
        body(mvc.perform(
                    post("/api/v1/support/cases")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            """
                                {"kind":"ticket","subject":"GST rate","category":"Billing","details":"One line is wrong.","orderId":"ORD-1","billNumber":"BILL-9"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("waiting"))
                .andExpect(jsonPath("$.data.ticketNumber", startsWith("TKT-")))
                .andExpect(jsonPath("$.data.pharmacyId").value(pharmacyId.toString()))
                .andExpect(jsonPath("$.data.pharmacyName").value("Sri Sai Medicals"))
                .andExpect(jsonPath("$.data.openedByName").value("Ada"))
                .andExpect(jsonPath("$.data.assigneeId").value(nullValue()))
                .andExpect(jsonPath("$.data.orderId").value("ORD-1"))
                .andExpect(jsonPath("$.data.messages[0].body").value("One line is wrong."))
                .andExpect(jsonPath("$.data.messages[0].hasImage").value(false))
                .andExpect(jsonPath("$.data.createdAt", endsWith("+05:30")))
                .andExpect(jsonPath("$.data.messages[0].createdAt", endsWith("+05:30")))
                .andReturn())
            .path("id")
            .asText();

    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/claim")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/claim")
                .header(HttpHeaders.AUTHORIZATION, bearer(support)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("open"))
        .andExpect(jsonPath("$.data.assigneeName").value("Nia"));
    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/claim")
                .header(HttpHeaders.AUTHORIZATION, bearer(support)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("This chat has already been picked up."));

    String messageId =
        body(mvc.perform(
                    multipart("/api/v1/support/cases/" + caseId + "/messages")
                        .file(new MockMultipartFile("image", "a.png", "image/gif", PNG))
                        .header(HttpHeaders.AUTHORIZATION, bearer(support)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.body").value(""))
                .andExpect(jsonPath("$.data.hasImage").value(true))
                .andExpect(jsonPath("$.data.authorName").value("Nia"))
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(
            get("/api/v1/support/messages/" + messageId + "/image")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
        .andExpect(content().bytes(PNG));
    String detail =
        mvc.perform(
                get("/api/v1/support/cases/" + caseId)
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(detail).doesNotContain("base64");
    assertThat(detail).doesNotContain("image/gif");

    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"We corrected the slab.\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.body").value("We corrected the slab."))
        .andExpect(jsonPath("$.data.hasImage").value(false))
        .andExpect(jsonPath("$.data.createdAt", endsWith("+05:30")));
    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/resolve")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("resolved"));
    assertThat(
            jdbc.queryForObject(
                "select resolved_by from support_case where id = ?",
                UUID.class,
                UUID.fromString(caseId)))
        .isEqualTo(ownerId);
    mvc.perform(
            post("/api/v1/support/cases/" + caseId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"Again\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("This chat is already resolved."));

    mvc.perform(
            get("/api/v1/support/cases/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Support case was not found."));

    String faqId =
        body(mvc.perform(
                    post("/api/v1/support/faqs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(support))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"question\":\"How do I renew?\",\"answer\":\"Open Subscription.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.published").value(true))
                .andExpect(jsonPath("$.data.position").value(1))
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(get("/api/v1/support/faqs").header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].id").value(faqId));
    mvc.perform(
            patch("/api/v1/support/faqs/" + faqId)
                .header(HttpHeaders.AUTHORIZATION, bearer(support))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"question\":\"How do I renew?\",\"answer\":\"Open Subscription.\",\"published\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.published").value(false));
    mvc.perform(get("/api/v1/support/faqs").header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isEmpty());
    mvc.perform(get("/api/v1/support/faqs").header(HttpHeaders.AUTHORIZATION, bearer(support)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].published").value(false));
    mvc.perform(
            post("/api/v1/support/faqs/order")
                .header(HttpHeaders.AUTHORIZATION, bearer(support))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[\"" + faqId + "\"]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].position").value(1));

    String customer = token(phone(), "customer", "login");
    String personalId =
        body(mvc.perform(
                    post("/api/v1/support/cases")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"kind\":\"ticket\",\"subject\":\"Where is it\",\"category\":\"Orders\",\"details\":\"Late\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pharmacyId").value(nullValue()))
                .andExpect(jsonPath("$.data.pharmacyName").value(""))
                .andExpect(jsonPath("$.data.openedByName").value(""))
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(
            post("/api/v1/support/cases")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"ticket\",\"subject\":\"Stock\",\"category\":\"Inventory\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Category is not recognised."));
    mvc.perform(
            get("/api/v1/support/cases/" + personalId)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/v1/support/cases/" + caseId)
                .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/v1/support/cases")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .param("page", "1")
                .param("size", "25"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.cases[0].id").value(personalId));

    String staff = pharmacyStaff(pharmacyId);
    mvc.perform(
            get("/api/v1/support/cases/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, bearer(staff)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/v1/support/cases/" + caseId).header(HttpHeaders.AUTHORIZATION, bearer(staff)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("This action is not allowed."));
    mvc.perform(
            get("/api/v1/support/messages/" + messageId + "/image")
                .header(HttpHeaders.AUTHORIZATION, bearer(staff)))
        .andExpect(status().isForbidden());
  }

  private String pharmacyStaff(UUID pharmacyId) throws Exception {
    String national = phone();
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        insert into account (id, phone, account_type, display_name, disabled, created_at)
        values (?, ?, 'pharmacy', 'Sam', false, now())
        """,
        id,
        "+91" + national);
    jdbc.update(
        "insert into pharmacy_membership (account_id, pharmacy_id) values (?, ?)", id, pharmacyId);
    jdbc.update(
        "insert into pharmacy_permission (id, account_id, permission_key) values (?, ?, 'support:read')",
        UUID.randomUUID(),
        id);
    jdbc.update(
        "insert into pharmacy_permission (id, account_id, permission_key) values (?, ?, 'support:write')",
        UUID.randomUUID(),
        id);
    return token(national, "pharmacy", "login");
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

  private String token(String national, String type, String purpose) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national, type, purpose)))
        .andExpect(status().isOk());
    return verify(national, type, purpose).path("accessToken").asText();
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

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
