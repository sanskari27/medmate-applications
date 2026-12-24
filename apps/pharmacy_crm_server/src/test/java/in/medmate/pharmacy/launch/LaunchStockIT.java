package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LaunchStockIT extends LaunchIT {

  private static final String ADJUST = "/pharmacy/stock-adjustments";

  @Test
  void openingStockIsEnteredOnceAndOwesNoSupplier() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = drug();
    Map<String, Object> body =
        Map.of("reason", "opening", "lines", List.of(line(product, "B7", 40, "10.00", "18.00", 5)));

    Reply first = adjust(owner, "open-1", body);
    assertThat(first.status()).as("%s", first.body()).isEqualTo(201);
    Reply again = adjust(owner, "open-1", body);
    assertThat(again.body().at("/data/adjustment/code"))
        .isEqualTo(first.body().at("/data/adjustment/code"));
    assertThat(onHand(shop, product)).isEqualTo(40);
    assertThat(number("select count(*) from purchase where pharmacy_id = ?", shop)).isZero();
    assertThat(
            number(
                "select sum(qty) from inventory_movement where pharmacy_id = ? and kind ="
                    + " 'opening'",
                shop))
        .isEqualTo(40);

    assertThat(adjust(owner, "open-2", body).status()).isEqualTo(409);
    assertThat(onHand(shop, product)).isEqualTo(40);
  }

  @Test
  void aCountAndAWriteOffCorrectTheShelf() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);

    assertThat(adjust(owner, "a", change("count", product, 7)).status()).isEqualTo(201);
    assertThat(onHand(shop, product)).isEqualTo(7);
    assertThat(adjust(owner, "b", change("count", product, 9)).status()).isEqualTo(201);
    assertThat(adjust(owner, "c", change("damaged", product, 2)).status()).isEqualTo(201);
    assertThat(onHand(shop, product)).isEqualTo(7);
    assertThat(adjust(owner, "d", change("lost", product, 8)).status()).isEqualTo(409);
    assertThat(adjust(owner, "e", change("because", product, 1)).status()).isEqualTo(400);
    assertThat(onHand(shop, product)).isEqualTo(7);

    Reply list = call("GET", ADJUST + "?productId=" + product, null, owner.token());
    assertThat(list.status()).isEqualTo(200);
    assertThat(list.body().at("/data/total").asInt()).isEqualTo(3);
    assertThat(list.body().at("/data/adjustments/0/qtyBefore").asInt()).isEqualTo(9);
    assertThat(list.body().at("/data/adjustments/0/qtyAfter").asInt()).isEqualTo(7);
  }

  @Test
  void aWrongBatchIsCorrectedAndTheOldValuesAreKept() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    Reply reply =
        adjust(
            owner,
            "fix",
            Map.of(
                "reason",
                "correction",
                "note",
                "Label read wrong",
                "lines",
                List.of(
                    Map.of(
                        "productId",
                        product,
                        "batchNo",
                        "B1",
                        "expiry",
                        "2027-03",
                        "mrp",
                        "14.00",
                        "gst",
                        "5"))));
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(201);
    assertThat(
            text(
                "select expiry || ' ' || mrp || ' ' || gst || ' ' || rate from inventory_batch"
                    + " where product_id = ?",
                product))
        .isEqualTo("2027-03 14.00 5 10.00");
    assertThat(
            text(
                "select expiry_before || ' ' || mrp_before || ' ' || gst_before from"
                    + " stock_adjustment where product_id = ?",
                product))
        .isEqualTo("2099-06 18.00 0");
    // The app may never ask more than the price printed on the pack.
    assertThat(
            text(
                "select online_mrp || ' ' || online_price from inventory_product where product_id ="
                    + " ?",
                product))
        .isEqualTo("14.00 14.00");
    Reply above =
        call(
            "PUT",
            "/pharmacy/inventory/" + product + "/online-price",
            Map.of("onlineMrp", "18.00", "onlinePrice", "16.00"),
            owner.token());
    assertThat(above.status()).isEqualTo(400);
  }

  @Test
  void staffNeedTheirOwnPermissionToAdjust() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 10);
    Login staff = staff(shop, "inventory:read", "inventory:update");
    assertThat(adjust(staff, "s1", change("lost", product, 1)).status()).isEqualTo(403);
    Login keeper = staff(shop, "inventory:adjust");
    assertThat(adjust(keeper, "s2", change("lost", product, 1)).status()).isEqualTo(201);
  }

  @Test
  void theSameBatchCanBeBoughtAgainAtANewRateAndTax() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = drug();
    distributor(shop);
    assertThat(buy(owner, "INV-1", line(product, "B7", 10, "10.00", "18.00", 12)).status())
        .isEqualTo(201);
    Reply second = buy(owner, "INV-2", line(product, "B7", 30, "12.00", "18.00", 5));
    assertThat(second.status()).as("%s", second.body()).isEqualTo(201);
    assertThat(
            text(
                "select qty || ' ' || rate || ' ' || gst from inventory_batch where product_id = ?",
                product))
        .isEqualTo("40 11.50 5");
    assertThat(buy(owner, "INV-3", line(product, "B7", 1, "12.00", "20.00", 5)).status())
        .isEqualTo(409);
  }

  @Test
  void aSupplierReturnSentTwiceIsPostedOnce() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = drug();
    distributor(shop);
    String code =
        buy(owner, "INV-1", line(product, "B7", 10, "10.00", "18.00", 5))
            .body()
            .at("/data/purchase/id")
            .asText();
    Map<String, Object> body =
        Map.of(
            "reason", "Damaged", "lines", List.of(Map.of("position", 1, "qty", 2, "freeQty", 0)));
    for (int at = 0; at < 2; at++) {
      Reply sent =
          call(
              "POST",
              "/pharmacy/purchases/" + code + "/returns",
              body,
              owner.token(),
              "Idempotency-Key",
              "back-1");
      assertThat(sent.status()).as("%s", sent.body()).isEqualTo(201);
    }
    assertThat(onHand(shop, product)).isEqualTo(8);
  }

  @Test
  void aSupplierInAnotherStateWithATradeDiscountIsBookedRight() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    jdbc.update("update pharmacy set gstin = '29ABCDE1234F1Z5' where id = ?", shop);
    distributor(shop);
    jdbc.update("update distributor set gstin = '27ABCDE1234F1Z9' where pharmacy_id = ?", shop);
    String product = drug();
    Map<String, Object> line = line(product, "B7", 10, "100.00", "150.00", 12);
    line.put("discount", 10);
    Reply bought = buy(owner, "INV-1", line);
    assertThat(bought.status()).as("%s", bought.body()).isEqualTo(201);
    JsonNode purchase = bought.body().at("/data/purchase");
    assertThat(purchase.at("/interstate").asBoolean()).isTrue();
    assertThat(purchase.at("/total").asText()).isEqualTo("1008.00");
    assertThat(purchase.at("/lines/0/rate").asText()).isEqualTo("100.00");
    assertThat(purchase.at("/lines/0/discount").asText()).isEqualTo("10.00");
    assertThat(text("select rate::text from inventory_batch where product_id = ?", product))
        .isEqualTo("90.00");

    // The bill keeps its tax when the supplier's GSTIN changes later.
    jdbc.update("update distributor set gstin = '29ABCDE1234F1Z7' where pharmacy_id = ?", shop);
    Reply back =
        call(
            "POST",
            "/pharmacy/purchases/" + purchase.at("/id").asText() + "/returns",
            Map.of(
                "reason",
                "Damaged",
                "lines",
                List.of(Map.of("position", 1, "qty", 2, "freeQty", 0))),
            owner.token(),
            "Idempotency-Key",
            "back-1");
    assertThat(back.status()).as("%s", back.body()).isEqualTo(201);
    assertThat(back.body().at("/data/purchase/interstate").asBoolean()).isTrue();
    assertThat(back.body().at("/data/purchase/lines/0/amount").asText()).isEqualTo("180.00");
    assertThat(back.body().at("/data/purchase/total").asText()).isEqualTo("201.60");

    // 8 packs stay: 720.00 taxable and 86.40 of IGST.
    Reply report = call("GET", "/pharmacy/reports/gstr2", null, owner.token());
    assertThat(report.status()).as("%s", report.body()).isEqualTo(200);
    JsonNode slab = report.body().findValue("rows").get(0);
    assertThat(slab.at("/taxable").asText()).isEqualTo("720.00");
    assertThat(slab.at("/igst").asText()).isEqualTo("86.40");
    assertThat(slab.at("/cgst").asText()).isEqualTo("0.00");
  }

  private Reply adjust(Login who, String key, Map<String, Object> body) {
    return call("POST", ADJUST, body, who.token(), "Idempotency-Key", key);
  }

  private static Map<String, Object> change(String reason, String product, int qty) {
    return Map.of(
        "reason",
        reason,
        "lines",
        List.of(Map.of("productId", product, "batchNo", "B1", "qty", qty)));
  }

  private Reply buy(Login owner, String invoice, Map<String, Object> line) {
    return call(
        "POST",
        "/pharmacy/purchases",
        Map.of(
            "distributorId",
            "DST-001",
            "invoiceNo",
            invoice,
            "invoiceDate",
            "2026-12-01",
            "lines",
            List.of(line)),
        owner.token());
  }

  private static Map<String, Object> line(
      String product, String batch, int qty, String rate, String mrp, int gst) {
    Map<String, Object> line = new HashMap<>();
    line.put("productId", product);
    line.put("batchNo", batch);
    line.put("expiry", "2099-06");
    line.put("qty", qty);
    line.put("freeQty", 0);
    line.put("rate", rate);
    line.put("mrp", mrp);
    line.put("gst", gst);
    return line;
  }

  private void distributor(UUID shop) {
    jdbc.update(
        "insert into distributor (id, pharmacy_id, code, code_number, name, phone, payment_terms,"
            + " opening_balance_rupees, active, show_in_purchases)"
            + " values (?, ?, 'DST-001', 1, 'North Pharma', '9800011122', 'Advance', 0, true,"
            + " true)",
        UUID.randomUUID(),
        shop);
  }

  /** A medicine in the shared catalogue that this shop does not stock yet. */
  private String drug() throws Exception {
    String id = "lcd" + UUID.randomUUID().toString().substring(0, 8);
    Map<String, Object> body = new HashMap<>();
    body.put("productId", id);
    body.put("productName", "Launch " + id);
    body.put("prescriptionRequired", false);
    body.put("package", "Strip");
    body.put("mrp", 18);
    ready(call("POST", "/api/v1/catalog/drugs", body, login("admin").token()));
    return id;
  }
}
