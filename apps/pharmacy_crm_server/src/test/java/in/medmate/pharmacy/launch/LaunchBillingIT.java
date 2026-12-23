package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LaunchBillingIT extends LaunchIT {

  @Test
  void anOnlineBillHoldsTheAgreedPriceAndOnlyThePharmacysMoney() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    UUID order =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 2, "15.00");
    jdbc.update(
        "update customer_order set platform_fee = 5, wallet_spent = 3, payable = 32 where id = ?",
        order);
    jdbc.update("update inventory_product set online_price = 17 where product_id = ?", product);

    Reply accepted =
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token());
    assertThat(accepted.status()).as("%s", accepted.body()).isEqualTo(200);
    assertThat(
            text(
                "select payable || ' ' || fee || ' ' || discount from bill where order_id = ?",
                order))
        .isEqualTo("30.00 0.00 0.00");
  }

  @Test
  void anOnlineOrderIsNotFilledFromAPackWithALowerPrintedPrice() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    UUID order =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 2, "15.00");
    jdbc.update("update inventory_batch set mrp = 12 where product_id = ?", product);
    Reply accepted =
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token());
    assertThat(accepted.status()).isEqualTo(400);
    assertThat(onHand(shop, product)).isEqualTo(10);
  }

  @Test
  void aSaleReturnSentTwiceIsPostedOnce() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    String number =
        sell(owner, sale(product, 4, "cash", null)).body().at("/data/bill/number").asText();
    for (int at = 0; at < 2; at++) {
      Reply back = giveBack(owner, number, 1, "again");
      assertThat(back.status()).as("%s", back.body()).isEqualTo(201);
    }
    assertThat(onHand(shop, product)).isEqualTo(7);
    // The same goods can come back in two visits.
    assertThat(giveBack(owner, number, 1, "later").status()).isEqualTo(201);
    assertThat(onHand(shop, product)).isEqualTo(8);
  }

  @Test
  void aReturnOnAPartPaidBillLowersTheDuesBeforeItPaysCash() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    // 4 packs of 18.00 make 72.00. The patient pays 40.00 and owes 32.00.
    String number =
        sell(owner, sale(product, 4, "cash", "40.00")).body().at("/data/bill/number").asText();
    assertThat(giveBack(owner, number, 1, "one").status()).isEqualTo(201);
    assertThat(giveBack(owner, number, 1, "two").status()).isEqualTo(201);
    assertThat(
            jdbc.queryForList(
                "select refunded::text from sale_return where pharmacy_id = ? order by code",
                String.class,
                shop))
        .containsExactly("0.00", "4.00");
  }

  @Test
  void staffCannotPassTheirDiscountLimitOnTheWholeBill() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 10);
    jdbc.update("update inventory_batch set rate = 5 where product_id = ?", product);
    Login staff = staff(shop, "billing:create", "billing:read");
    assertThat(sell(staff, discounted(product, "50", "0")).status()).isEqualTo(400);
    assertThat(sell(staff, discounted(product, "10", "10")).status()).isEqualTo(400);
    Reply allowed = sell(staff, discounted(product, "10", "0"));
    assertThat(allowed.status()).as("%s", allowed.body()).isEqualTo(201);
  }

  @Test
  void aHospitalPaysTaxOnTopOfThePurchaseRate() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    jdbc.update("update pharmacy set gstin = '29ABCDE1234F1Z5' where id = ?", shop);
    String product = stock(shop, 10);
    jdbc.update("update inventory_batch set gst = 12 where product_id = ?", product);
    Reply hospital =
        call(
            "POST",
            "/pharmacy/hospitals",
            Map.of(
                "name", "City Hospital",
                "phone", "9800011122",
                "contactName", "Ravi",
                "gstin", "27ABCDE1234F1Z9"),
            owner.token());
    assertThat(hospital.status()).as("%s", hospital.body()).isEqualTo(201);
    assertThat(hospital.body().at("/data/hospital/gstin").asText()).isEqualTo("27ABCDE1234F1Z9");
    Reply bill =
        call(
            "POST",
            "/pharmacy/hospitals/" + hospital.body().at("/data/hospital/id").asText() + "/bills",
            Map.of(
                "lines",
                List.of(
                    Map.of("productId", product, "batchNo", "B1", "qty", 5, "rate", "purchase"))),
            owner.token(),
            "Idempotency-Key",
            "hospital-1");
    assertThat(bill.status()).as("%s", bill.body()).isEqualTo(201);
    assertThat(bill.body().at("/data/bill/buyerGstin").asText()).isEqualTo("27ABCDE1234F1Z9");
    assertThat(bill.body().at("/data/bill/interstate").asBoolean()).isTrue();
    assertThat(
            text(
                "select payable || ' ' || buyer_gstin || ' ' || interstate from bill where"
                    + " pharmacy_id = ?",
                shop))
        .isEqualTo("56.00 27ABCDE1234F1Z9 true");
    assertThat(text("select taxable || ' ' || tax from bill_line where pharmacy_id = ?", shop))
        .isEqualTo("50.00 6.00");
    Reply pack = call("GET", "/pharmacy/reports/gstr1-pack", null, owner.token());
    assertThat(pack.status()).as("%s", pack.body()).isEqualTo(200);
    assertThat(pack.body().toString()).contains("27ABCDE1234F1Z9");
  }

  private Reply sell(Login who, Map<String, Object> body) {
    return call(
        "POST",
        "/pharmacy/bills",
        body,
        who.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private Reply giveBack(Login who, String number, int qty, String key) {
    return call(
        "POST",
        "/pharmacy/bills/" + number + "/returns",
        Map.of("lines", List.of(Map.of("position", 0, "qty", qty))),
        who.token(),
        "Idempotency-Key",
        key);
  }

  private static Map<String, Object> sale(String product, int qty, String tender, String paid) {
    Map<String, Object> body =
        new java.util.HashMap<>(
            Map.of(
                "patientName",
                "Asha",
                "patientPhone",
                "9800011122",
                "tender",
                tender,
                "lines",
                List.of(Map.of("productId", product, "batchNo", "B1", "qty", qty))));
    if (paid != null) {
      body.put("paid", paid);
    }
    return body;
  }

  private static Map<String, Object> discounted(String product, String bill, String line) {
    return Map.of(
        "patientName",
        "Asha",
        "patientPhone",
        "9800011122",
        "tender",
        "cash",
        "discount",
        Map.of("type", "percent", "value", bill),
        "lines",
        List.of(
            Map.of(
                "productId",
                product,
                "batchNo",
                "B1",
                "qty",
                1,
                "discount",
                Map.of("type", "percent", "value", line))));
  }
}
