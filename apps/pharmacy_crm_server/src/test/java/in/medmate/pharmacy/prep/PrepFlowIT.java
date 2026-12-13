package in.medmate.pharmacy.prep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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
class PrepFlowIT {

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

  @Autowired
  @Qualifier("catalogDataSource")
  private DataSource catalogDataSource;

  @Test
  void salesSheetExportsTheCatalogNameAndDoesNotReceiveStock() throws Exception {
    String owner = ownerToken();
    mvc.perform(get("/api/v1/inventory-prep").header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.message").value("This action is not allowed."));

    String admin = admin();
    String productId = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId, "Catalog Prep Tablet")))
        .andExpect(status().isCreated());

    String listId =
        body(mvc.perform(
                    post("/api/v1/inventory-prep")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"City opening\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.list.name").value("City opening"))
                .andExpect(jsonPath("$.data.list.lineCount").value(0))
                .andReturn())
            .path("list")
            .path("id")
            .asText();
    mvc.perform(
            post("/api/v1/inventory-prep")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"City opening\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("List name already exists"));
    mvc.perform(
            post("/api/v1/inventory-prep")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Alpha sheet\"}"))
        .andExpect(status().isCreated());
    mvc.perform(get("/api/v1/inventory-prep").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.lists[0].name").value("Alpha sheet"))
        .andExpect(jsonPath("$.data.lists[1].name").value("City opening"));

    String lines =
        """
        {"lines":[{
          "productId":"%s",
          "productName":"Counter draft label",
          "batchNo":"B1",
          "expiry":"2027-08",
          "qty":4,
          "free":2,
          "rate":"9.50",
          "mrp":"1.00",
          "gst":12
        }]}
        """
            .formatted(productId);
    mvc.perform(
            put("/api/v1/inventory-prep/" + listId + "/lines")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(lines))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.list.lines[0].productName").value("Counter draft label"))
        .andExpect(jsonPath("$.data.list.lines[0].rate").value("9.50"))
        .andExpect(jsonPath("$.data.list.lines[0].mrp").value("1.00"))
        .andExpect(jsonPath("$.data.list.lines[0].gst").value(12));

    String csv =
        """
        # This file is not a goods receipt.
        product_id,product_name,batch_no,expiry,qty,free,rate,mrp,gst,loose,units_per_pack
        %s,Catalog Prep Tablet,B1,2027-08,4,2,9.50,25.00,,false,
        """
            .formatted(productId);
    mvc.perform(
            get("/api/v1/inventory-prep/" + listId + "/export")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("text/csv")))
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"city-opening.csv\""))
        .andExpect(content().string(csv));

    mvc.perform(
            get("/api/v1/inventory-prep/" + listId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.list.lines[0].productName").value("Counter draft label"))
        .andExpect(jsonPath("$.data.list.lines[0].mrp").value("1.00"));
    UUID id = UUID.fromString(listId);
    assertThat(
            jdbc.queryForObject(
                "select product_name from prep_line where list_id = ?", String.class, id))
        .isEqualTo("Counter draft label");
    assertThat(count("inventory_product", productId)).isZero();
    assertThat(count("inventory_batch", productId)).isZero();
    assertThat(count("purchase_line", productId)).isZero();
    JdbcTemplate catalog = new JdbcTemplate(catalogDataSource);
    assertThat(regclass(catalog, "prep_list")).isNull();
    assertThat(regclass(catalog, "prep_line")).isNull();

    mvc.perform(
            patch("/api/v1/inventory-prep/" + listId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"City opening stock\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.list.name").value("City opening stock"))
        .andExpect(jsonPath("$.data.list.lineCount").value(1));
    mvc.perform(
            delete("/api/v1/inventory-prep/" + listId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNoContent());
    mvc.perform(
            get("/api/v1/inventory-prep/" + listId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("List was not found"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from prep_line where list_id = ?", Integer.class, id))
        .isZero();
  }

  private int count(String table, String productId) {
    return jdbc.queryForObject(
        "select count(*) from " + table + " where product_id = ?", Integer.class, productId);
  }

  private static String regclass(JdbcTemplate catalog, String table) {
    return catalog.query(
        "select to_regclass(?)::text",
        ps -> ps.setString(1, table),
        rs -> rs.next() ? rs.getString(1) : null);
  }

  private String drug(String id, String name) {
    return """
        {"productId":"%s","productName":"%s","prescriptionRequired":false,"mrp":25}
        """
        .formatted(id, name);
  }

  private String ownerToken() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    return verify(national, "pharmacy", "signup").path("accessToken").asText();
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
