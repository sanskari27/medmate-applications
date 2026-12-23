package in.medmate.pharmacy.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class IdentityFlowIT {

  private static final byte[] PNG = new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47};
  private static final byte[] PDF = new byte[] {0x25, 0x50, 0x44, 0x46};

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
  @Autowired private DocumentStore documents;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ObjectMapper json;

  @BeforeEach
  void clearSendWindows() {
    jdbc.update("delete from otp_dispatch");
  }

  @Test
  void customerAndOwnerStaySeparateAccounts() throws Exception {
    String phone = phone();
    send(phone, "customer", "login");
    String customer = verify(phone, "customer", "login").path("account").path("id").asText();
    send(phone, "pharmacy", "signup");
    String owner = verify(phone, "pharmacy", "signup").path("account").path("id").asText();
    assertThat(customer).isNotEqualTo(owner);
  }

  @Test
  void unknownLoginDoesNotRevealTheAccount() throws Exception {
    String phone = phone();
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, "pharmacy", "login")))
        .andExpect(status().isNotFound())
        .andExpect(
            jsonPath("$.message").value("No account uses this phone number. Sign up to continue."));
    assertThat(sms.lastCode(phone, "login")).isNull();
    mvc.perform(jsonPost("/auth/otp/verify", verifyBody(phone, "pharmacy", "login", "000000")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Code was not accepted"));
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, "rider", "signup")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Signup is only for a pharmacy owner"));
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, "customer", "pin_reset")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("PIN reset is only for a pharmacy owner"));
    mvc.perform(
            jsonPost(
                "/auth/otp/send",
                "{\"phone\":\"123\",\"accountType\":\"customer\",\"purpose\":\"login\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Enter an Indian mobile number"));
    mvc.perform(
            jsonPost(
                "/auth/otp/send",
                "{\"phone\":\"" + phone + "\",\"accountType\":\"nope\",\"purpose\":\"login\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Account type is required"));
    mvc.perform(
            jsonPost(
                "/auth/otp/send",
                "{\"phone\":\"" + phone + "\",\"accountType\":\"customer\",\"purpose\":\"nope\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Purpose is required"));
  }

  @Test
  void approvedOwnerUsesPinStaffAndInvoice() throws Exception {
    String adminToken = admin();
    String phone = phone();
    send(phone, "pharmacy", "signup");
    JsonNode session = verify(phone, "pharmacy", "signup");
    String token = session.path("accessToken").asText();
    String pharmacyId = session.path("account").path("pharmacyId").asText();
    mvc.perform(get("/pharmacy/staff").header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Pharmacy is not approved"));
    mvc.perform(application(token, phone, false).param("gstin", "bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Enter a valid GSTIN"));
    mvc.perform(application(token, phone, true))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Low-stock alerts stay on"));
    mvc.perform(application(token, phone, false))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending_compliance"));
    mvc.perform(application(token, phone, false))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("The application is already under review"));
    mvc.perform(get("/pharmacy/application").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.gstin").value("29ABCDE1234F1Z5"))
        .andExpect(jsonPath("$.data.lowStockAlerts").value(true));
    String staffPhone = phone();
    String staffId = createPlatformStaff(adminToken, staffPhone, "compliance");
    mvc.perform(
            get("/pharmacy-applications").header("Authorization", bearer(staffToken(staffPhone))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").isNumber());
    String compliance = bearer(staffToken(staffPhone));
    mvc.perform(
            post("/pharmacy-applications/" + pharmacyId + "/compliance-decision")
                .header("Authorization", compliance)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"approve\",\"comment\":\"ok\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending_admin"));
    mvc.perform(
            post("/pharmacy-applications/" + pharmacyId + "/admin-decision")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"approve\",\"comment\":\"ok\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("approved"))
        .andExpect(jsonPath("$.data.pinSetupRequired").value(true));
    mvc.perform(get("/pharmacy/verification").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("approved"))
        .andExpect(jsonPath("$.data.pinSetupRequired").value(true));
    mvc.perform(
            post("/auth/pin/set")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pin\":\"2580\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.pinSetupRequired").value(false));
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, "pharmacy", "login")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.mode").value("pin"));
    JsonNode pinSession =
        body(
            mvc.perform(
                    jsonPost(
                        "/auth/pin",
                        "{\"phone\":\""
                            + phone
                            + "\",\"accountType\":\"pharmacy\",\"pin\":\"2580\"}"))
                .andExpect(status().isOk())
                .andReturn());
    String owner = pinSession.path("accessToken").asText();
    mvc.perform(get("/pharmacy/verification").header("Authorization", "Bearer " + owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.pinSetupRequired").value(false));
    String counterPhone = phone();
    String counterId =
        body(mvc.perform(
                    post("/pharmacy/staff")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"phone\":\""
                                + counterPhone
                                + "\",\"displayName\":\"Counter\",\"pin\":\"2590\",\"permissions\":[\"invoice-settings:read\",\"users:create\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.pinSet").value(true))
                .andExpect(jsonPath("$.data.permissions[1]").value("users:create"))
                .andReturn())
            .path("id")
            .asText();
    String staffCsv =
        mvc.perform(
                get("/pharmacy/staff/export")
                    .header("Authorization", "Bearer " + owner)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(staffCsv).contains("Counter");
    JsonNode counter =
        body(
            mvc.perform(
                    jsonPost(
                        "/auth/pin",
                        "{\"phone\":\""
                            + counterPhone
                            + "\",\"accountType\":\"pharmacy\",\"pin\":\"2590\"}"))
                .andExpect(status().isOk())
                .andReturn());
    mvc.perform(
            post("/pharmacy/staff")
                .header("Authorization", "Bearer " + counter.path("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + phone()
                        + "\",\"displayName\":\"Other\",\"pin\":\"1111\",\"permissions\":[]}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Only an approved pharmacy owner can manage staff"));
    mvc.perform(
            get("/pharmacy/staff/export")
                .header("Authorization", "Bearer " + counter.path("accessToken").asText())
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/pharmacy/inventory/export")
                .header("Authorization", "Bearer " + counter.path("accessToken").asText())
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isForbidden());
    mvc.perform(
            patch("/pharmacy/staff/" + counterId)
                .header("Authorization", "Bearer " + owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"disabled\":true}"))
        .andExpect(status().isOk());
    jdbc.update("delete from pin_credential where account_id = ?", UUID.fromString(counterId));
    String disabledStaffCsv =
        mvc.perform(
                get("/pharmacy/staff/export")
                    .header("Authorization", "Bearer " + owner)
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(disabledStaffCsv).contains("disabled").contains("missing");
    mvc.perform(get("/pharmacy/invoice-settings").header("Authorization", "Bearer " + owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.prefix").value("CARE"));
    mvc.perform(
            get("/pharmacies/" + pharmacyId + "/documents/gst")
                .header("Authorization", "Bearer " + owner))
        .andExpect(status().isOk());
    mvc.perform(get("/pharmacy-owners").header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk());
    mvc.perform(
            get("/pharmacy-owners/" + pharmacyId).header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.businessTypes").isArray())
        .andExpect(jsonPath("$.data.invoicePrefix").isString());
  }

  @Test
  void pinLockoutKeepsTheSameMessage() throws Exception {
    String phone = approvedOwner();
    for (int attempt = 0; attempt < 5; attempt++) {
      mvc.perform(
              jsonPost(
                  "/auth/pin",
                  "{\"phone\":\"" + phone + "\",\"accountType\":\"pharmacy\",\"pin\":\"0000\"}"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.message").value("PIN was not accepted."));
    }
    mvc.perform(
            jsonPost(
                "/auth/pin",
                "{\"phone\":\"" + phone + "\",\"accountType\":\"pharmacy\",\"pin\":\"2580\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("PIN was not accepted."));
    jdbc.update(
        "update pin_credential set locked_until = '2020-01-01T00:00:00Z' where account_id = (select id from account where phone = ? and account_type = 'pharmacy')",
        "+91" + phone);
    mvc.perform(
            jsonPost(
                "/auth/pin",
                "{\"phone\":\"" + phone + "\",\"accountType\":\"pharmacy\",\"pin\":\"2580\"}"))
        .andExpect(status().isOk());
  }

  @Test
  void resendKeepsGuessesAndSendCapStops() throws Exception {
    String phone = phone();
    send(phone, "customer", "login");
    mvc.perform(jsonPost("/auth/otp/verify", verifyBody(phone, "customer", "login", "000000")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Code was not accepted"));
    Integer attempts =
        jdbc.queryForObject(
            "select attempts from otp_challenge where phone = ? and purpose = 'login'",
            Integer.class,
            "+91" + phone);
    assertThat(attempts).isEqualTo(1);
    send(phone, "customer", "login");
    Integer kept =
        jdbc.queryForObject(
            "select attempts from otp_challenge where phone = ? and purpose = 'login'",
            Integer.class,
            "+91" + phone);
    assertThat(kept).isEqualTo(1);
    verify(phone, "customer", "login");
    for (int send = 0; send < 3; send++) {
      send(phone, "customer", "login");
    }
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, "customer", "login")))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.message").value("Too many codes were sent."));
  }

  @Test
  void profileInvoiceBlocksAndStaffUpdates() throws Exception {
    String phone = approvedOwner();
    send(phone, "pharmacy", "login");
    String token =
        body(mvc.perform(
                    jsonPost(
                        "/auth/pin",
                        "{\"phone\":\""
                            + phone
                            + "\",\"accountType\":\"pharmacy\",\"pin\":\"2580\"}"))
                .andExpect(status().isOk())
                .andReturn())
            .path("accessToken")
            .asText();
    String pharmacyId =
        body(mvc.perform(get("/pharmacy/verification").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pinSetupRequired").value(false))
                .andReturn())
            .path("pharmacyId")
            .asText();
    mvc.perform(profile(token, phone, "DL2", true))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending_compliance"));
    String admin = admin();
    decide(admin, pharmacyId, "compliance-decision");
    decide(admin, pharmacyId, "admin-decision");
    mvc.perform(
            profile(token, phone, "DL2", false)
                .param("openingHours", hours())
                .param("extraDetails", "[{\"label\":\"Shop\",\"value\":\"1\"}]"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("approved"));
    mvc.perform(profile(token, phone, "DL2", false).param("openingHours", hours()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("approved"));
    mvc.perform(
            multipart("/pharmacy/invoice-settings")
                .file(file("signature", "b.png", "image/png", PNG))
                .param("template", "classic")
                .param("accent", "#112233")
                .param("title", "TAX INVOICE")
                .param("prefix", "CARE")
                .param("signatory", "Owner")
                .param("showLogo", "true")
                .param("showStamp", "false")
                .param("showBank", "false")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending_compliance"));
    String staffPhone = phone();
    String staffId = createPlatformStaff(admin, staffPhone, "support");
    mvc.perform(get("/staff").header("Authorization", bearer(admin))).andExpect(status().isOk());
    mvc.perform(
            patch("/staff/" + staffId)
                .header("Authorization", bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"displayName\":\"Bea\",\"subtypes\":[\"support\",\"compliance\"],\"disabled\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.displayName").value("Bea"));
    String compliance = bearer(staffToken(staffPhone));
    mvc.perform(
            post("/pharmacy-owners/" + pharmacyId + "/block-requests")
                .header("Authorization", compliance)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Missing licence\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.blockState").value("requested"));
    String requestId =
        body(mvc.perform(
                    get("/pharmacy-owners/" + pharmacyId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn())
            .path("request")
            .path("id")
            .asText();
    mvc.perform(
            post("/pharmacy-owners/" + pharmacyId + "/block-requests/" + requestId + "/decision")
                .header("Authorization", bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"reject\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.blockState").value("clear"));
    mvc.perform(
            post("/pharmacy-owners/" + pharmacyId + "/block")
                .header("Authorization", bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.blockState").value("blocked"));
    mvc.perform(
            post("/pharmacy-owners/" + pharmacyId + "/unblock")
                .header("Authorization", bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.blockState").value("clear"));
    mvc.perform(
            get("/pharmacies/" + pharmacyId + "/documents/missing")
                .header("Authorization", bearer(admin)))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/pharmacies/not-a-uuid/documents/logo").header("Authorization", bearer(admin)))
        .andExpect(status().isBadRequest());
    mvc.perform(jsonPost("/auth/refresh", "{\"refreshToken\":\"\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            jsonPost(
                "/auth/pin",
                "{\"phone\":\"" + phone + "\",\"accountType\":\"pharmacy\",\"pin\":\"12\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header("Authorization", "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + staffPhone + "\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void refreshRotatesAndSignOutRevokes() throws Exception {
    String phone = phone();
    send(phone, "rider", "login");
    JsonNode session = verify(phone, "rider", "login");
    String refresh = session.path("refreshToken").asText();
    JsonNode rotated =
        body(
            mvc.perform(jsonPost("/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn());
    mvc.perform(jsonPost("/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            jsonPost(
                "/auth/sign-out",
                "{\"refreshToken\":\"" + rotated.path("refreshToken").asText() + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            jsonPost(
                "/auth/sign-out",
                "{\"refreshToken\":\"" + rotated.path("refreshToken").asText() + "\"}"))
        .andExpect(status().isUnauthorized());
  }

  private String approvedOwner() throws Exception {
    String phone = phone();
    send(phone, "pharmacy", "signup");
    JsonNode session = verify(phone, "pharmacy", "signup");
    String token = session.path("accessToken").asText();
    String pharmacyId = session.path("account").path("pharmacyId").asText();
    mvc.perform(application(token, phone, false)).andExpect(status().isOk());
    String admin = admin();
    decide(admin, pharmacyId, "compliance-decision");
    decide(admin, pharmacyId, "admin-decision");
    mvc.perform(
            post("/auth/pin/set")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pin\":\"2580\"}"))
        .andExpect(status().isOk());
    return phone;
  }

  private void decide(String adminToken, String pharmacyId, String path) throws Exception {
    mvc.perform(
            post("/pharmacy-applications/" + pharmacyId + "/" + path)
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"approve\",\"comment\":\"ok\"}"))
        .andExpect(status().isOk());
  }

  private String admin() throws Exception {
    String phone = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header("Authorization", "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.created").value(true));
    send(phone, "admin", "login");
    return verify(phone, "admin", "login").path("accessToken").asText();
  }

  private String createPlatformStaff(String adminToken, String phone, String subtype)
      throws Exception {
    MvcResult result =
        mvc.perform(
                post("/staff")
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"phone\":\""
                            + phone
                            + "\",\"displayName\":\"Ada\",\"subtypes\":[\""
                            + subtype
                            + "\"]}"))
            .andExpect(status().isCreated())
            .andReturn();
    return body(result).path("id").asText();
  }

  private String staffToken(String phone) throws Exception {
    send(phone, "staff", "login");
    return verify(phone, "staff", "login").path("accessToken").asText();
  }

  private String bearer(String token) {
    return "Bearer " + token;
  }

  private void send(String phone, String type, String purpose) throws Exception {
    mvc.perform(jsonPost("/auth/otp/send", otp(phone, type, purpose))).andExpect(status().isOk());
  }

  private JsonNode verify(String phone, String type, String purpose) throws Exception {
    String code = sms.lastCode("+91" + phone, purpose);
    if (code == null) {
      return null;
    }
    return body(
        mvc.perform(jsonPost("/auth/otp/verify", verifyBody(phone, type, purpose, code)))
            .andExpect(status().isOk())
            .andReturn());
  }

  private MockHttpServletRequestBuilder profile(
      String token, String phone, String drugLicence, boolean files) {
    return form("/pharmacy/profile", token, phone, false, drugLicence, files)
        .param("extraDetails", "[]");
  }

  private static String hours() {
    return "[{\"day\":\"monday\",\"closed\":false,\"opensAt\":\"09:00\",\"closesAt\":\"18:00\"},"
        + "{\"day\":\"tuesday\",\"closed\":false,\"opensAt\":\"09:00\",\"closesAt\":\"18:00\"},"
        + "{\"day\":\"wednesday\",\"closed\":false,\"opensAt\":\"09:00\",\"closesAt\":\"18:00\"},"
        + "{\"day\":\"thursday\",\"closed\":false,\"opensAt\":\"09:00\",\"closesAt\":\"18:00\"},"
        + "{\"day\":\"friday\",\"closed\":false,\"opensAt\":\"09:00\",\"closesAt\":\"18:00\"},"
        + "{\"day\":\"saturday\",\"closed\":true},"
        + "{\"day\":\"sunday\",\"closed\":true}]";
  }

  private MockHttpServletRequestBuilder application(String token, String phone, boolean alertsOff) {
    return form("/pharmacy/application", token, phone, alertsOff, "DL1", true);
  }

  private MockHttpServletRequestBuilder form(
      String path,
      String token,
      String phone,
      boolean alertsOff,
      String drugLicence,
      boolean files) {
    MockMultipartHttpServletRequestBuilder request = multipart(path);
    if (files) {
      request
          .file(file("gstCertificate", "a.pdf", "application/pdf", PDF))
          .file(file("panCard", "a.pdf", "application/pdf", PDF))
          .file(file("drugLicence", "a.pdf", "application/pdf", PDF))
          .file(file("fssaiLicence", "a.pdf", "application/pdf", PDF))
          .file(file("tradeLicence", "a.pdf", "application/pdf", PDF))
          .file(file("pharmacistCertificate", "a.pdf", "application/pdf", PDF))
          .file(file("signature", "a.png", "image/png", PNG));
    }
    request
        .param("name", "Care")
        .param("email", "owner@example.com")
        .param("address", "12 Road")
        .param("city", "Bengaluru")
        .param("state", "Karnataka")
        .param("pincode", "560001")
        .param("latitude", "12.97")
        .param("longitude", "77.59")
        .param("businessTypes", "Retail Pharmacy")
        .param("industry", "Pharmacy & Healthcare")
        .param("registrationType", "Proprietorship")
        .param("pharmacyType", "pharmacy")
        .param("gstin", "29ABCDE1234F1Z5")
        .param("pan", "ABCDE1234F")
        .param("drugLicenceNo", drugLicence)
        .param("fssaiNo", "FS1")
        .param("tradeLicenceNo", "TR1")
        .param("pharmacistName", "Ada")
        .param("invoicePrefix", "CARE")
        .param("phone", phone)
        .header("Authorization", "Bearer " + token);
    if (alertsOff) {
      request.param("lowStockAlerts", "false");
    }
    return request;
  }

  private static MockMultipartFile file(String name, String filename, String type, byte[] body) {
    return new MockMultipartFile(name, filename, type, body);
  }

  private MockHttpServletRequestBuilder jsonPost(String path, String body) {
    return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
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
