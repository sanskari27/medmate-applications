package in.medmate.pharmacy.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.customer.ShownCatalogService;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class CatalogFlowIT {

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

  @Autowired
  @Qualifier("catalogDataSource")
  private DataSource catalogDataSource;

  @Autowired private JdbcTemplate jdbc;
  @Autowired private ShownCatalogService shown;

  @Test
  void searchAndStaffCreate() throws Exception {
    JdbcTemplate catalog = new JdbcTemplate(catalogDataSource);
    assertThat(
            catalog.queryForObject(
                "select count(*) from pg_extension where extname = 'pg_trgm'", Integer.class))
        .isEqualTo(1);
    assertThat(
            catalog.queryForObject(
                "select count(*) from flyway_schema_history where version = '1'", Integer.class))
        .isEqualTo(1);

    String token = "cat" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    mvc.perform(get("/api/search").param("q", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.drug").isEmpty());
    mvc.perform(get("/api/v1/catalog")).andExpect(status().isUnauthorized());

    String admin = admin();
    String accountId =
        body(mvc.perform(get("/session").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn())
            .path("accountId")
            .asText();
    String aaa = token + "a";
    String bbb = token + "b";
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(aaa, "Aaa " + token, "Cat" + token, "Paracetamol")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.drug[0].package").value("Strip"))
        .andExpect(jsonPath("$.data.drug[0].mrp").value("25.00"))
        .andExpect(jsonPath("$.data.drug[0].marketerAddress").value("Mumbai"))
        .andExpect(jsonPath("$.data.drug[0].sourceFile").value("sheet.csv"))
        .andExpect(jsonPath("$.data.drug[0].ingredients[0].name").value("Paracetamol"))
        .andExpect(jsonPath("$.data.fmcg").isEmpty());
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(bbb, "Bbb " + token, "Cat" + token, "Caffeine")))
        .andExpect(status().isCreated());
    mvc.perform(get("/api/search").param("q", token).param("limit", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug").isEmpty());
    mvc.perform(
            get("/api/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .param("q", token)
                .param("limit", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug[0].productId").value(aaa))
        .andExpect(jsonPath("$.data.drug[1].productId").value(bbb));
    catalog.update(
        "insert into drug_images (product_id, position, url) values (?, 0, ?)",
        bbb,
        "https://cdn.example/bbb.png");
    mvc.perform(
            get("/api/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .param("q", token)
                .param("limit", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug[0].productId").value(bbb))
        .andExpect(jsonPath("$.data.drug[0].image").value("https://cdn.example/bbb.png"))
        .andExpect(jsonPath("$.data.drug[1].productId").value(aaa));
    mvc.perform(
            get("/api/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .param("category", "Cat" + token)
                .param("page", "1")
                .param("size", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(20))
        .andExpect(jsonPath("$.data.drug[0].productId").value(bbb))
        .andExpect(jsonPath("$.data.drug[0].image").value("https://cdn.example/bbb.png"))
        .andExpect(jsonPath("$.data.drug[1].productId").value(aaa));
    mvc.perform(get("/api/products/" + aaa)).andExpect(status().isNotFound());
    mvc.perform(get("/api/products/" + aaa).header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug[0].productName").value("Aaa " + token))
        .andExpect(jsonPath("$.data.drug[0].marketerAddress").doesNotExist())
        .andExpect(jsonPath("$.data.drug[0].sourceFile").doesNotExist());
    mvc.perform(get("/api/products").param("ids", aaa + ",missing"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.missing[0]").value("missing"))
        .andExpect(jsonPath("$.data.drug").isEmpty());
    mvc.perform(
            get("/api/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .param("ids", aaa + ",missing"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.missing[0]").value("missing"))
        .andExpect(jsonPath("$.data.drug[0].productId").value(aaa));

    String fmcgId = token + "f";
    mvc.perform(
            post("/api/v1/catalog/fmcg")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(fmcg(fmcgId, "Soap " + token)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.fmcg[0].type").value("Soap"))
        .andExpect(jsonPath("$.data.fmcg[0].packagingType").value("Bottle"))
        .andExpect(jsonPath("$.data.fmcg[0].looselySellable").value(false))
        .andExpect(jsonPath("$.data.drug").isEmpty());
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(fmcgId, "Clash " + token, "Pain", "Salt")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("Product already exists"));

    String nullId = token + "n";
    catalog.update("insert into catalog_product (product_id) values (?)", nullId);
    catalog.update(
        """
        insert into otc_fmcg (
          product_id, product_name, marketer_name, created_by, created_at, updated_by, updated_at
        ) values (?, null, ?, ?::uuid, now(), ?::uuid, now())
        """,
        nullId,
        token,
        accountId,
        accountId);
    mvc.perform(
            get("/api/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .param("q", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.fmcg[0].productId").value(fmcgId))
        .andExpect(jsonPath("$.data.fmcg[1].productId").value(nullId));

    UUID pharmacyId = pharmacy();
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, ?, 'Aaa', 0, false, 20.00, 18.00)
        """,
        UUID.randomUUID(),
        pharmacyId,
        aaa);
    jdbc.update(
        """
        insert into inventory_batch (
            id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty, rate, mrp, gst)
        values (?, ?, ?, 'B1', '2027-06', 4, 4, 10.00, 18.00, 0)
        """,
        UUID.randomUUID(),
        pharmacyId,
        aaa);
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required, online_mrp, online_price)
        values (?, ?, ?, 'Bbb', 0, false, 20.00, 18.00)
        """,
        UUID.randomUUID(),
        pharmacyId,
        bbb);
    // Listed products are remembered for a minute.
    ReflectionTestUtils.setField(shown, "listed", null);
    mvc.perform(get("/api/search").param("q", token).param("limit", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug.length()").value(1))
        .andExpect(jsonPath("$.data.drug[0].productId").value(aaa));
    mvc.perform(get("/api/products/" + aaa))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug[0].productId").value(aaa));
    mvc.perform(get("/api/products/" + bbb)).andExpect(status().isNotFound());

    mvc.perform(
            get("/api/v1/catalog")
                .header("Authorization", "Bearer " + admin)
                .param("kind", "drug")
                .param("q", token)
                .param("page", "1")
                .param("size", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug.total").value(2))
        .andExpect(jsonPath("$.data.drug.missingDisplayName").isNumber())
        .andExpect(jsonPath("$.data.drug.items[0].productId").value(aaa))
        .andExpect(jsonPath("$.data.fmcg.total").value(0));
    mvc.perform(get("/api/v1/catalog/categories").header("Authorization", "Bearer " + admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.categories").isArray());
    mvc.perform(
            get("/api/v1/catalog/categories")
                .header("Authorization", "Bearer " + admin)
                .param("q", "Cat" + token)
                .param("limit", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.categories[0]").value("Cat" + token));
    mvc.perform(
            get("/api/v1/catalog/categories")
                .header("Authorization", "Bearer " + admin)
                .param("q", "a".repeat(81)))
        .andExpect(status().isBadRequest());
    mvc.perform(
            put("/api/v1/catalog/drugs/" + aaa)
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(aaa, "Aaa " + token, "Pain", "Ibuprofen")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.drug[0].ingredients[0].name").value("Ibuprofen"));

    assertThat(
            catalog.queryForObject(
                "select created_by from drugs where product_id = ?", String.class, aaa))
        .isEqualTo(accountId);
    assertThat(
            catalog.queryForObject(
                "select updated_by from drugs where product_id = ?", String.class, aaa))
        .isEqualTo(accountId);
  }

  private String drug(String id, String name, String category, String ingredient) {
    return """
        {
          "productId": "%s",
          "productName": "%s",
          "marketerName": "GSK",
          "marketerAddress": "Mumbai",
          "sourceFile": "sheet.csv",
          "prescriptionRequired": false,
          "package": "Strip",
          "mrp": 25,
          "categories": ["%s"],
          "ingredients": [{"name": "%s", "strength": "500 mg"}]
        }
        """
        .formatted(id, name, category, ingredient);
  }

  private String fmcg(String id, String name) {
    return """
        {
          "productId": "%s",
          "productName": "%s",
          "type": "Soap",
          "marketingCompany": "%s",
          "package": "Bottle",
          "packagingType": "Bottle",
          "looselySellable": false,
          "qtyUnit": "ml",
          "categories": ["Skin"]
        }
        """
        .formatted(id, name, name);
  }

  private UUID pharmacy() throws Exception {
    String national = phone();
    mvc.perform(
            post("/auth/otp/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + national
                        + "\",\"accountType\":\"pharmacy\",\"purpose\":\"signup\"}"))
        .andExpect(status().isOk());
    String code = sms.lastCode("+91" + national, "signup");
    UUID pharmacyId =
        UUID.fromString(
            body(mvc.perform(
                        post("/auth/otp/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                "{\"phone\":\""
                                    + national
                                    + "\",\"accountType\":\"pharmacy\",\"purpose\":\"signup\",\"code\":\""
                                    + code
                                    + "\"}"))
                    .andExpect(status().isOk())
                    .andReturn())
                .path("account")
                .path("pharmacyId")
                .asText());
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

  private String admin() throws Exception {
    String phone = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header("Authorization", "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            post("/auth/otp/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + phone
                        + "\",\"accountType\":\"admin\",\"purpose\":\"login\"}"))
        .andExpect(status().isOk());
    String code = sms.lastCode("+91" + phone, "login");
    return body(mvc.perform(
                post("/auth/otp/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"phone\":\""
                            + phone
                            + "\",\"accountType\":\"admin\",\"purpose\":\"login\",\"code\":\""
                            + code
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn())
        .path("accessToken")
        .asText();
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
