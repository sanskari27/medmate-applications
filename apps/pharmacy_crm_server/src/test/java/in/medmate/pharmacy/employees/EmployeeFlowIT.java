package in.medmate.pharmacy.employees;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.List;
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
class EmployeeFlowIT {

  private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
  private static final byte[] PDF = {'%', 'P', 'D', 'F'};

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
    jdbc.update("delete from employee_document");
    jdbc.update("delete from employee");
  }

  @Test
  void createHidesPanOnTheListAndReadsThePhotoThroughTheApi() throws Exception {
    String token = owner();
    String documentId =
        body(mvc.perform(
                    multipart("/pharmacy/employees")
                        .file(new MockMultipartFile("photo", "face.png", "image/gif", PNG))
                        .file(new MockMultipartFile("documents", "id.pdf", "text/plain", PDF))
                        .param("name", "Anjali Menon")
                        .param("phone", "9886012345")
                        .param("position", "Pharmacist")
                        .param("department", "Night counter")
                        .param("pan", "ABCDE1234F")
                        .param("aadhaar", "234567890123")
                        .param("accountNumber", "0011223344")
                        .param("documentTypes", "Aadhaar card")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.employee.id").value("EMP-001"))
                .andExpect(jsonPath("$.data.employee.pan").value("ABCDE1234F"))
                .andExpect(jsonPath("$.data.employee.photo.contentType").value("image/png"))
                .andExpect(
                    jsonPath("$.data.employee.documents[0].contentType").value("application/pdf"))
                .andReturn())
            .path("employee")
            .path("documents")
            .path(0)
            .path("id")
            .asText();
    for (String column : List.of("pan", "aadhaar", "account_number")) {
      assertThat(jdbc.queryForObject("select " + column + " from employee", String.class))
          .startsWith("enc1:");
    }

    String list =
        mvc.perform(get("/pharmacy/employees").header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.employees[0].id").value("EMP-001"))
            .andExpect(jsonPath("$.data.employees[0].department").value("Night counter"))
            .andExpect(jsonPath("$.data.employees[0].pan").doesNotExist())
            .andExpect(jsonPath("$.data.employees[0].aadhaar").doesNotExist())
            .andExpect(jsonPath("$.data.employees[0].accountNumber").doesNotExist())
            .andExpect(jsonPath("$.data.employees[0].photo.fileName").value("face.png"))
            .andExpect(jsonPath("$.data.employees[0].photo.url").doesNotExist())
            .andExpect(jsonPath("$.data.employees[0].documents[0].url").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String employeeCsv =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(employeeCsv).contains("EMP-001");
    jdbc.update(
        "update employee set department = null, emergency_name = 'Bea', emergency_phone = null where code = 'EMP-001'");
    mvc.perform(
            multipart("/pharmacy/employees")
                .param("name", "Kiran Shah")
                .param("phone", "9886012347")
                .param("position", "Cashier")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.employee.id").value("EMP-002"));
    mvc.perform(
            patch("/pharmacy/employees/EMP-002")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"inactive\"}"))
        .andExpect(status().isOk());
    String filteredEmployees =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("q", "Anjali")
                    .param("position", "Pharmacist")
                    .param("status", "active")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(filteredEmployees).contains("EMP-001").contains("Bea").doesNotContain("EMP-002");
    String activeEmployees =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("status", "active")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(activeEmployees).contains("EMP-001").doesNotContain("EMP-002");
    String missedEmployees =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("q", "zzz")
                    .param("position", "Cashier")
                    .param("status", "inactive")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(missedEmployees).doesNotContain("EMP-002");
    String blankFilters =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("position", "")
                    .param("status", "")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(blankFilters).contains("EMP-001").contains("EMP-002");
    jdbc.update("update employee set emergency_phone = '9886012399' where code = 'EMP-001'");
    String emergencyCsv =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("q", "Anjali")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(emergencyCsv).contains("Bea 9886012399");
    String nightCsv =
        mvc.perform(
                get("/pharmacy/employees/export")
                    .param("q", "Night")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(nightCsv).doesNotContain("EMP-001");
    jdbc.update("update employee set department = 'Night counter' where code = 'EMP-001'");
    assertThat(list).doesNotContain("ABCDE1234F");
    assertThat(list).doesNotContain("234567890123");
    assertThat(list).doesNotContain("0011223344");
    assertThat(list).doesNotContain("/pharmacy/employees/");

    mvc.perform(
            get("/pharmacy/employees/EMP-001/photo")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
        .andExpect(content().bytes(PNG));
    mvc.perform(get("/pharmacy/employees/EMP-001/photo")).andExpect(status().isUnauthorized());
    mvc.perform(
            get("/pharmacy/employees/EMP-001/documents/" + documentId)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
        .andExpect(content().bytes(PDF));

    mvc.perform(
            patch("/pharmacy/employees/EMP-001")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"9886012346\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.employee.phone").value("9886012346"))
        .andExpect(jsonPath("$.data.employee.pan").value("ABCDE1234F"))
        .andExpect(jsonPath("$.data.employee.department").value("Night counter"));
    assertThat(
            jdbc.queryForObject("select phone from employee where code = 'EMP-001'", String.class))
        .isEqualTo("9886012346");
    assertThat(
            jdbc.queryForObject(
                "select department from employee where code = 'EMP-001'", String.class))
        .isEqualTo("Night counter");
  }

  private String owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(national, "pharmacy", "signup");
    String token = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    jdbc.update("update pharmacy set verification_status = 'approved' where id = ?", pharmacyId);
    return token;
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
