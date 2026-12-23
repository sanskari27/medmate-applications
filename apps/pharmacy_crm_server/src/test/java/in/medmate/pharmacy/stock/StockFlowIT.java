package in.medmate.pharmacy.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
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
class StockFlowIT {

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

  @Test
  void purchasePostsTheBatchAndLedgerAndAReturnCannotGoNegative() throws Exception {
    SignedIn owner = owner();
    String productId = "stk" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String admin = admin();
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/distributors")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North Wind Wholesale\",\"phone\":\"9000000000\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.distributor.id").value("DST-001"));

    LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    String expiry = YearMonth.now(ZoneId.of("Asia/Kolkata")).toString();
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(purchase(productId, today.toString(), expiry, "10.50", 2, 1, 0)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.purchase.id").value("PUR-001"))
        .andExpect(jsonPath("$.data.purchase.ledgerAmount").value(21))
        .andExpect(jsonPath("$.data.purchase.lines[0].onHand").value(3))
        .andExpect(jsonPath("$.data.purchase.lines[0].rate").value("10.50"));

    assertThat(batchQty(owner, productId)).isEqualTo(3);
    assertThat(paidQty(owner, productId)).isEqualTo(2);
    assertThat(ledger(owner, "purchase")).isEqualTo(21);
    mvc.perform(
            get("/pharmacy/inventory/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.batches[0].qty").value(3))
        .andExpect(jsonPath("$.data.product.batches[0].rate").value("10.50"))
        .andExpect(jsonPath("$.data.product.reorderLevel").value(20))
        .andExpect(jsonPath("$.data.product.sellLoose").value(false))
        .andExpect(jsonPath("$.data.product.onlineSellable").value(true))
        .andExpect(jsonPath("$.data.product.batches[0].looseQty").value(0));
    mvc.perform(
            put("/pharmacy/inventory/" + productId + "/online-sellable")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"onlineSellable\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.onlineSellable").value(false));
    String inventoryCsv =
        mvc.perform(
                get("/pharmacy/inventory/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(inventoryCsv).contains("Para").contains("Product,Type,Batches");
    String purchaseCsv =
        mvc.perform(
                get("/pharmacy/purchases/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(purchaseCsv).contains("PUR-001");
    String rackCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rackCsv).contains("Rack,2nd slot,Medicine");

    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(purchase(productId, today.toString(), "2039-01", "11.00", 1, 0, 0)))
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.message")
                .value(
                    "Expiry or MRP does not match this batch on the shelf. Correct the batch first."));
    assertThat(batchQty(owner, productId)).isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "select rate from inventory_batch where pharmacy_id = ? and product_id = ?",
                String.class,
                owner.pharmacyId(),
                productId))
        .isEqualTo("10.50");

    mvc.perform(
            post("/pharmacy/purchases/PUR-001/returns")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reason\":\"Damaged\",\"lines\":[{\"position\":1,\"qty\":9,\"freeQty\":0}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Return is more than the quantity received"));
    assertThat(batchQty(owner, productId)).isEqualTo(3);
    assertThat(ledgerCount(owner, "return")).isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from inventory_movement where pharmacy_id = ? and kind = 'purchase'",
                Long.class,
                owner.pharmacyId()))
        .isEqualTo(1L);

    mvc.perform(
            post("/pharmacy/purchases/PUR-001/returns")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reason\":\"Damaged\",\"lines\":[{\"position\":1,\"qty\":1,\"freeQty\":0}]}"))
        .andExpect(status().isCreated());
    String returnedCsv =
        mvc.perform(
                get("/pharmacy/purchases/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(returnedCsv).contains("PUR-001").contains("return");
    String missedPurchases =
        mvc.perform(
                get("/pharmacy/purchases/export")
                    .param("q", "zzz")
                    .param("from", "2000-01-01")
                    .param("to", "2000-01-01")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(missedPurchases).doesNotContain("PUR-001");
    String datedPurchases =
        mvc.perform(
                get("/pharmacy/purchases/export")
                    .param("from", "2000-01-01")
                    .param("to", "2000-01-01")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(datedPurchases).doesNotContain("PUR-001");

    String otherId = "stk" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(otherId).replace("Para", "Crocin")))
        .andExpect(status().isCreated());
    jdbc.update(
        """
        insert into inventory_product (
            id, pharmacy_id, product_id, name, reorder_level, prescription_required,
            loosely_sellable, sell_loose)
        values (?, ?, ?, 'Crocin', 0, false, false, false)
        """,
        UUID.randomUUID(),
        owner.pharmacyId(),
        otherId);
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    purchase(productId, today.toString(), expiry, "10.50", 1, 0, 0)
                        .replace("INV-10.50", "INV-B2")
                        .replace("\"batchNo\":\"B1\"", "\"batchNo\":\"B2\"")))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    purchase(
                            productId,
                            today.toString(),
                            YearMonth.now(ZoneId.of("Asia/Kolkata")).minusMonths(1).toString(),
                            "10.50",
                            1,
                            0,
                            0)
                        .replace("INV-10.50", "INV-OLD")
                        .replace("\"batchNo\":\"B1\"", "\"batchNo\":\"OLD\"")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Batch is expired"));
    jdbc.update(
        "update inventory_batch set expiry = ? where pharmacy_id = ? and product_id = ? and batch_no = 'B2'",
        YearMonth.now(ZoneId.of("Asia/Kolkata")).minusMonths(1).toString(),
        owner.pharmacyId(),
        productId);
    mvc.perform(
            post("/pharmacy/racks")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"rack\":\"A1\"}"))
        .andExpect(status().isCreated());
    mvc.perform(
            patch("/pharmacy/inventory/" + productId + "/location")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"rack\":\"A1\",\"rackAlt\":\"B2\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            get("/pharmacy/inventory/export")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk());
    String outInventory =
        mvc.perform(
                get("/pharmacy/inventory/export")
                    .param("filter", "out")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(outInventory).contains("Crocin").doesNotContain("Para");
    String filteredInventory =
        mvc.perform(
                get("/pharmacy/inventory/export")
                    .param("q", productId)
                    .param("filter", "all")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(filteredInventory).contains("Para").doesNotContain("Crocin");
    jdbc.update(
        "update inventory_product set name = ? where pharmacy_id = ? and product_id = ?",
        "Crocin " + productId,
        owner.pharmacyId(),
        otherId);
    String exactInventory =
        mvc.perform(
                get("/pharmacy/inventory/export")
                    .param("q", productId)
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(exactInventory).contains("Para").contains("Crocin " + productId);
    String missedInventory =
        mvc.perform(
                get("/pharmacy/inventory/export")
                    .param("q", "zzz")
                    .param("filter", "out")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(missedInventory).doesNotContain("Para");
    jdbc.update(
        "update inventory_batch set qty = 0, paid_qty = 0 where pharmacy_id = ? and product_id = ? and batch_no = 'B1'",
        owner.pharmacyId(),
        productId);
    mvc.perform(
            get("/pharmacy/inventory/export")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk());
    String rackHitCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .param("q", "A1")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rackHitCsv).contains("Para").contains("A1");
    String rackNameCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .param("q", "para")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rackNameCsv).contains("Para");
    String rackAltCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .param("q", "b2")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rackAltCsv).contains("Para").contains("B2");
    String rackMissCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .param("q", "zzz")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rackMissCsv).doesNotContain("Para");
    jdbc.update(
        "update inventory_batch set expiry = ? where pharmacy_id = ? and product_id = ? and batch_no = 'B1'",
        YearMonth.now(ZoneId.of("Asia/Kolkata")).minusYears(1).toString(),
        owner.pharmacyId(),
        productId);
    jdbc.update(
        "update inventory_batch set expiry = ? where pharmacy_id = ? and product_id = ? and batch_no = 'B2'",
        YearMonth.now(ZoneId.of("Asia/Kolkata")).plusMonths(6).toString(),
        owner.pharmacyId(),
        productId);
    String agedRackCsv =
        mvc.perform(
                get("/pharmacy/racks/export")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                    .accept(MediaType.parseMediaType("text/csv")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(agedRackCsv).contains("Expired").contains("OK").contains("UNASSIGNED");
    jdbc.update(
        "update inventory_batch set expiry = '2027' where pharmacy_id = ? and product_id = ? and batch_no = 'B1'",
        owner.pharmacyId(),
        productId);
    jdbc.update(
        "update inventory_batch set expiry = 'aa-bb' where pharmacy_id = ? and product_id = ? and batch_no = 'B2'",
        owner.pharmacyId(),
        productId);
    mvc.perform(
            get("/pharmacy/racks/export")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk());
  }

  @Test
  void firstPurchaseCopiesCatalogLooseAndABillRejectsLooseWhenTheToggleIsOff() throws Exception {
    SignedIn owner = owner();
    String productId = "loo" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String admin = admin();
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(looseDrug(productId)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/distributors")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North Wind Wholesale\",\"phone\":\"9000000000\"}"))
        .andExpect(status().isCreated());
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    String expiry = YearMonth.now(ZoneId.of("Asia/Kolkata")).plusMonths(6).toString();
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(purchase(productId, today.toString(), expiry, "10.50", 2, 0, 12)))
        .andExpect(status().isCreated());
    mvc.perform(
            get("/pharmacy/inventory/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.sellLoose").value(true))
        .andExpect(jsonPath("$.data.product.unitsPerPack").value(10))
        .andExpect(jsonPath("$.data.product.looselySellable").value(true))
        .andExpect(jsonPath("$.data.product.batches[0].qty").value(2));
    mvc.perform(
            put("/pharmacy/inventory/" + productId + "/sell-loose")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellLoose\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.sellLoose").value(false));
    jdbc.update("update pharmacy set invoice_prefix = 'INV-' where id = ?", owner.pharmacyId());
    mvc.perform(
            post("/pharmacy/bills")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .header("Idempotency-Key", "loose-off")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\""
                        + productId
                        + "\",\"batchNo\":\"B1\",\"qty\":1,\"looseQty\":1}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("This batch is not sold loose"));
    jdbc.update(
        "update inventory_batch set qty = 0, paid_qty = 0, loose_qty = 1 where pharmacy_id = ? and product_id = ?",
        owner.pharmacyId(),
        productId);
    mvc.perform(
            get("/pharmacy/inventory/export")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .accept(MediaType.parseMediaType("text/csv")))
        .andExpect(status().isOk());
  }

  @Test
  void inventoryFollowsTheCatalogLooseFlagWithoutAnotherPurchase() throws Exception {
    SignedIn owner = owner();
    String productId = "syn" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String admin = admin();
    mvc.perform(
            post("/api/v1/catalog/drugs")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId)))
        .andExpect(status().isCreated());
    mvc.perform(
            post("/pharmacy/distributors")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North Wind Wholesale\",\"phone\":\"9000000000\"}"))
        .andExpect(status().isCreated());
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    String expiry = YearMonth.now(ZoneId.of("Asia/Kolkata")).plusMonths(6).toString();
    mvc.perform(
            post("/pharmacy/purchases")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(purchase(productId, today.toString(), expiry, "10.50", 2, 0, 12)))
        .andExpect(status().isCreated());
    mvc.perform(
            get("/pharmacy/inventory/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.looselySellable").value(false))
        .andExpect(jsonPath("$.data.product.sellLoose").value(false));
    mvc.perform(
            put("/pharmacy/inventory/" + productId + "/sell-loose")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellLoose\":true}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("This product cannot be sold loose"));
    mvc.perform(
            put("/api/v1/catalog/drugs/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(looseDrug(productId)))
        .andExpect(status().isOk());
    mvc.perform(
            get("/pharmacy/inventory/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.looselySellable").value(true))
        .andExpect(jsonPath("$.data.product.unitsPerPack").value(10))
        .andExpect(jsonPath("$.data.product.sellLoose").value(false));
    mvc.perform(
            put("/pharmacy/inventory/" + productId + "/sell-loose")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellLoose\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.product.sellLoose").value(true));
    mvc.perform(
            put("/api/v1/catalog/drugs/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(drug(productId)))
        .andExpect(status().isOk());
    mvc.perform(get("/pharmacy/inventory").header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.products[0].looselySellable").value(false))
        .andExpect(jsonPath("$.data.products[0].sellLoose").value(false));
    mvc.perform(
            put("/pharmacy/inventory/" + productId + "/sell-loose")
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellLoose\":true}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("This product cannot be sold loose"));
  }

  private int batchQty(SignedIn owner, String productId) {
    return jdbc.queryForObject(
        "select qty from inventory_batch where pharmacy_id = ? and product_id = ?",
        Integer.class,
        owner.pharmacyId(),
        productId);
  }

  private int paidQty(SignedIn owner, String productId) {
    return jdbc.queryForObject(
        "select paid_qty from inventory_batch where pharmacy_id = ? and product_id = ?",
        Integer.class,
        owner.pharmacyId(),
        productId);
  }

  private int ledger(SignedIn owner, String type) {
    return jdbc.queryForObject(
        "select amount_rupees from distributor_transaction where pharmacy_id = ? and type = ?",
        Integer.class,
        owner.pharmacyId(),
        type);
  }

  private long ledgerCount(SignedIn owner, String type) {
    return jdbc.queryForObject(
        "select count(*) from distributor_transaction where pharmacy_id = ? and type = ?",
        Long.class,
        owner.pharmacyId(),
        type);
  }

  private static String purchase(
      String productId, String date, String expiry, String rate, int qty, int free, int gst) {
    return "{\"distributorId\":\"DST-001\",\"invoiceNo\":\"INV-"
        + rate
        + "\",\"invoiceDate\":\""
        + date
        + "\",\"lines\":[{\"productId\":\""
        + productId
        + "\",\"batchNo\":\"B1\",\"expiry\":\""
        + expiry
        + "\",\"qty\":"
        + qty
        + ",\"freeQty\":"
        + free
        + ",\"rate\":\""
        + rate
        + "\",\"mrp\":\"18.00\",\"gst\":"
        + gst
        + "}]}";
  }

  private static String drug(String id) {
    return """
        {"productId":"%s","productName":"Para","marketerName":"GSK","prescriptionRequired":false,"package":"Strip","mrp":25,"categories":["Pain"],"ingredients":[{"name":"Paracetamol","strength":"500 mg"}]}
        """
        .formatted(id);
  }

  private static String looseDrug(String id) {
    return """
        {"productId":"%s","productName":"Para","marketerName":"GSK","prescriptionRequired":false,"package":"Strip","packagingType":"Strip","qtyAmount":10,"qtyUnit":"count","looselySellable":true,"mrp":25,"categories":["Pain"],"ingredients":[{"name":"Paracetamol","strength":"500 mg"}]}
        """
        .formatted(id);
  }

  private SignedIn owner() throws Exception {
    String national = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(national, "pharmacy", "signup")))
        .andExpect(status().isOk());
    JsonNode signedUp = verify(national, "pharmacy", "signup");
    String token = signedUp.path("accessToken").asText();
    UUID pharmacyId = UUID.fromString(signedUp.path("account").path("pharmacyId").asText());
    UUID accountId = UUID.fromString(signedUp.path("account").path("id").asText());
    jdbc.update(
        "update pharmacy set verification_status = 'approved', pharmacy_type = 'pharmacy' where id = ?",
        pharmacyId);
    return new SignedIn(token, pharmacyId, accountId);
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

  private record SignedIn(String token, UUID pharmacyId, UUID accountId) {}
}
