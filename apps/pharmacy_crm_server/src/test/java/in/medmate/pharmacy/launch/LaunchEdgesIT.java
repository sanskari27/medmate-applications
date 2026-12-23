package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.identity.IdentityPurge;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The refusals and rare cases of the operations screens. */
class LaunchEdgesIT extends LaunchIT {

  private static final String ADJUST = "/pharmacy/stock-adjustments";

  @Autowired BillingService billing;
  @Autowired IdentityPurge purge;

  @Test
  void theCashDeskListsWhatEachRiderHolds() throws Exception {
    Login admin = login("admin");
    Login rider = rider();
    collected(rider, "120");
    JsonNode mine = null;
    Reply listed = call("GET", "/api/v1/admin/rider-cash", null, admin.token());
    for (JsonNode row : listed.body().at("/data/riders")) {
      mine = rider.id().toString().equals(row.path("accountId").asText()) ? row : mine;
    }
    assertThat(mine).as("%s", listed.body()).isNotNull();
    assertThat(mine.path("held").asText()).isEqualTo("120.00");
    assertThat(mine.path("phone").asText()).startsWith("+91");
    String unknown = "/api/v1/admin/riders/" + UUID.randomUUID() + "/cash-deposits";
    assertThat(deposit(unknown, admin, "k")).isEqualTo(404);
    String known = "/api/v1/admin/riders/" + rider.id() + "/cash-deposits";
    assertThat(deposit(known, admin, " ")).isEqualTo(400);
    assertThat(deposit(known, admin, "k".repeat(65))).isEqualTo(400);
  }

  @Test
  void stockChangesThatCannotBeRightAreRefused() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    assertThat(call("GET", ADJUST, null, owner.token()).body().at("/data/total").asInt()).isZero();
    assertThat(call("GET", ADJUST + "?productId=%20", null, owner.token()).status()).isEqualTo(200);
    assertThat(adjust(owner, "lost", line(product, "NONE", Map.of("qty", 1)))).isEqualTo(404);
    Map<String, Object> loose = line(product, "B1", Map.of("qty", 10, "looseQty", 4));
    assertThat(adjust(owner, "count", loose)).isEqualTo(400);
    jdbc.update(
        "update inventory_product set loosely_sellable = true, sell_loose = true, units_per_pack ="
            + " 10 where product_id = ?",
        product);
    assertThat(adjust(owner, "count", loose)).isEqualTo(201);
    assertThat(number("select loose_qty from inventory_batch where product_id = ?", product))
        .isEqualTo(4);
    assertThat(adjust(owner, "count", loose)).isEqualTo(201);
    assertThat(adjust(owner, "count", line(product, "B1", Map.of("qty", 10, "looseQty", 10))))
        .isEqualTo(400);

    assertThat(adjust(owner, "count", line(product, "B1", Map.of("qty", 0, "looseQty", 0))))
        .isEqualTo(201);
    assertThat(adjust(owner, "correction", line(product, "B1", Map.of("mrp", "12.00"))))
        .isEqualTo(201);
    assertThat(adjust(owner, "correction", line(product, "B1", Map.of("rate", "9.00"))))
        .isEqualTo(201);
    assertThat(
            text(
                "select b.rate || ' ' || b.mrp || ' ' || p.online_mrp from inventory_batch b join"
                    + " inventory_product p using (pharmacy_id, product_id) where product_id = ?",
                product))
        .isEqualTo("9.00 12.00 18.00");
    // The empty batch has a lower price, but nobody can buy from it.
    ready(
        call(
            "PUT",
            "/pharmacy/inventory/" + product + "/online-price",
            Map.of("onlineMrp", "18.00", "onlinePrice", "16.00"),
            owner.token()));

    String offline = stock(shop, 5);
    jdbc.update(
        "update inventory_product set online_mrp = null, online_price = null where product_id = ?",
        offline);
    assertThat(adjust(owner, "correction", line(offline, "B1", Map.of("mrp", "14.00"))))
        .isEqualTo(201);
    String cheap = stock(shop, 5);
    assertThat(adjust(owner, "correction", line(cheap, "B1", Map.of("mrp", "20.00"))))
        .isEqualTo(201);
    assertThat(text("select online_mrp from inventory_product where product_id = ?", cheap))
        .isEqualTo("18.00");
  }

  @Test
  void supportStepsAreRefusedWhenTheOrderHasMovedOn() throws Exception {
    Login admin = login("admin");
    UUID done = order(login("customer").id(), rider().id(), "DELIVERED", "50");
    String path = "/api/v1/admin/orders/";
    Map<String, Object> why = Map.of("reason", "Rider is ill");
    assertThat(call("POST", path + done + "/reassign", why, admin.token()).status()).isEqualTo(409);
    assertThat(call("POST", path + done + "/reassign", null, admin.token()).status())
        .isEqualTo(400);
    assertThat(call("POST", path + done + "/reassign", Map.of("reason", 5), admin.token()).status())
        .isEqualTo(400);
    assertThat(call("POST", path + done + "/delivery-code", null, admin.token()).status())
        .isEqualTo(409);
    assertThat(
            call("POST", path + UUID.randomUUID() + "/delivery-code", null, admin.token()).status())
        .isEqualTo(404);
  }

  @Test
  void payoutsStayWithTheirReaders() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    Login admin = login("admin");
    String mine = "/api/v1/pharmacy/payouts";
    assertThat(call("GET", mine, null, staff(shop, "billing:read").token()).status())
        .isEqualTo(403);
    assertThat(call("GET", mine, null, staff(shop, "reports:read").token()).status())
        .isEqualTo(200);
    Map<String, Object> unknown =
        Map.of("ids", List.of(UUID.randomUUID().toString()), "reference", "NEFT 2");
    assertThat(call("POST", "/api/v1/admin/payouts/paid", unknown, admin.token()).status())
        .isEqualTo(404);
    UUID order = order(login("customer").id(), null, "DELIVERED", "50");
    jdbc.update(
        "insert into pharmacy_payout (id, order_id, pharmacy_id, delivered_at, gross,"
            + " commission_percent, commission, net, status, paid_at, reference, paid_by)"
            + " values (?, ?, ?, now(), 50, 0, 0, 50, 'paid', now(), 'NEFT 3', ?)",
        UUID.randomUUID(),
        order,
        shop,
        admin.id());
    assertThat(raw("/api/v1/admin/payouts/export?status=paid", admin.token())).isEqualTo(200);
    assertThat(call("GET", "/api/v1/admin/payouts", null, admin.token()).status()).isEqualTo(200);
  }

  @Test
  void smallRefusals() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String open = "/api/v1/pharmacy/online-orders/availability";
    assertThat(call("POST", open, null, owner.token()).status()).isEqualTo(400);
    assertThat(call("POST", open, Map.of("open", "yes"), owner.token()).status()).isEqualTo(400);
    assertThat(call("DELETE", "/api/v1/customer/profile", null, owner.token()).status())
        .isEqualTo(403);
    assertThat(
            call(
                    "POST",
                    "/pharmacy/hospitals",
                    Map.of(
                        "name", "City", "phone", "9800011122", "contactName", "Ravi", "gstin", "X"),
                    owner.token())
                .status())
        .isEqualTo(400);
    jdbc.update(
        "insert into distributor (id, pharmacy_id, code, code_number, name, phone, payment_terms,"
            + " opening_balance_rupees, active, show_in_purchases) values (?, ?, 'DST-001', 1,"
            + " 'North Pharma', '9800011122', 'Advance', 0, true, true)",
        UUID.randomUUID(),
        shop);
    assertThat(
            call(
                    "POST",
                    "/pharmacy/distributors/DST-001/payments/PAY-9/reverse",
                    Map.of("reason", "Typed twice"),
                    owner.token())
                .status())
        .isEqualTo(404);
    Login customer = login("customer");
    String shelf = "/api/v1/customer/pharmacies/" + shop + "/catalog";
    assertThat(call("GET", shelf, null, customer.token()).status()).isEqualTo(200);
    jdbc.update("update account set disabled = true where id = ?", owner.id());
    assertThat(call("GET", shelf, null, customer.token()).status()).isEqualTo(404);
    jdbc.update("update account set disabled = false where id = ?", owner.id());
    assertThat(raw("/v3/api-docs", login("staff").token())).isEqualTo(200);
    assertThat(raw("/v3/api-docs", owner.token())).isEqualTo(403);
  }

  @Test
  void anExportNamesTheReceiver() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    Login customer = shopper(shop, stock(shop, 10), 1);
    ready(checkout(customer, "edge-1"));
    placed(customer.id(), null, shop, "CONFIRMATION_PENDING", stock(shop, 10), 1, "15");
    assertThat(raw("/api/v1/pharmacy/online-orders/export", owner.token())).isEqualTo(200);
  }

  @Test
  void aCancelledOrderPutsBackOnlyWhatIsStillSold() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    String other = stock(shop, 10);
    UUID order =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 2, "15");
    jdbc.update(
        "insert into customer_order_line (id, order_id, pharmacy_id, product_id, name, qty,"
            + " unit_price, line_total, requires_prescription) values (?, ?, ?, ?, 'Crocin', 1,"
            + " 15, 15, false)",
        UUID.randomUUID(),
        order,
        shop,
        other);
    jdbc.update(
        "update customer_order_pharmacy set merchandise = 45, payable = 45 where order_id = ?",
        order);
    ready(
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token()));
    String bill = text("select number from bill where order_id = ?", order);
    int line =
        number(
            "select position from bill_line l join bill b on b.id = l.bill_id where b.order_id = ?"
                + " and l.product_id = ?",
            order,
            product);
    assertThat(
            call(
                    "POST",
                    "/pharmacy/bills/" + bill + "/returns",
                    Map.of("lines", List.of(Map.of("position", line, "qty", 2))),
                    owner.token(),
                    "Idempotency-Key",
                    " ")
                .status())
        .isEqualTo(409);
    jdbc.update(
        "update bill_line set returned_qty = 2 where product_id = ? and pharmacy_id = ?",
        product,
        shop);
    jdbc.update("update inventory_batch set qty = 10, paid_qty = 10 where product_id = ?", product);
    assertThat(onHand(shop, other)).isEqualTo(9);
    billing.reverseOnline(shop, order, null);
    assertThat(onHand(shop, product)).isEqualTo(10);
    assertThat(onHand(shop, other)).isEqualTo(10);
    billing.reverseOnline(shop, order, null);
    assertThat(onHand(shop, other)).isEqualTo(10);
  }

  @Test
  void aRiderFindsTheRunningTripAfterANewInstall() throws Exception {
    Login rider = rider();
    UUID shop = pharmacy(login("pharmacy").id());
    UUID mine =
        placed(
            login("customer").id(), rider.id(), shop, "RIDER_ON_THE_WAY", stock(shop, 10), 1, "15");
    Reply trips = call("GET", "/api/v1/rider/orders", null, rider.token());
    assertThat(trips.body().at("/data/0/id").asText())
        .as("%s", trips.body())
        .isEqualTo(mine.toString());
    assertThat(trips.body().at("/data/0/customer/phone").asText()).isNotBlank();
    assertThat(call("GET", "/api/v1/rider/orders", null, rider().token()).body().toString())
        .doesNotContain(mine.toString());
  }

  @Test
  void theCustomerIsNotShownTheRidersPayAsAReward() throws Exception {
    Login customer = login("customer");
    Login rider = rider();
    UUID order = order(customer.id(), rider.id(), "DELIVERED", "50");
    jdbc.update("update customer_order set rider_earn_rupees = 40 where id = ?", order);
    Reply seen = call("GET", "/api/v1/customer/orders/" + order, null, customer.token());
    assertThat(seen.body().at("/data/reward/earned").asInt(-1)).as("%s", seen.body()).isZero();
  }

  @Test
  void aSplitCheckoutNamesAllItsOrders() throws Exception {
    Login customer = login("customer");
    UUID one = order(customer.id(), null, "CONFIRMATION_PENDING", "50");
    UUID two = order(customer.id(), null, "CONFIRMATION_PENDING", "60");
    jdbc.update(
        "update customer_order set checkout_key = 'pair' where account_id = ?", customer.id());
    Reply seen = call("GET", "/api/v1/customer/orders/" + one, null, customer.token());
    assertThat(seen.body().at("/data/checkoutOrderIds")).hasSize(2);
    assertThat(seen.body().at("/data/checkoutOrderIds").toString())
        .contains(one.toString(), two.toString());
  }

  @Test
  void staffSeeWhatTheirJobNeeds() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String open = "/api/v1/pharmacy/online-orders/availability";
    assertThat(
            call("GET", open, null, staff(shop, "online-orders:read").token())
                .body()
                .at("/data/open")
                .asBoolean())
        .isTrue();
    assertThat(call("GET", open, null, staff(shop, "billing:read").token()).status())
        .isEqualTo(403);
    String search = "/pharmacy/medicines/search?q=crocin";
    assertThat(call("GET", search, null, staff(shop, "inventory:adjust").token()).status())
        .isEqualTo(200);
    assertThat(call("GET", search, null, staff(shop, "billing:read").token()).status())
        .isEqualTo(403);
  }

  @Test
  void oldSignInRowsAreDeleted() throws Exception {
    Login customer = login("customer");
    String hash = "old-" + UUID.randomUUID();
    jdbc.update(
        "insert into refresh_session (token_hash, account_id, expires_at, revoked) values (?, ?,"
            + " now() - interval '1 day', false)",
        hash,
        customer.id());
    purge.purge();
    assertThat(number("select count(*) from refresh_session where token_hash = ?", hash)).isZero();
    assertThat(number("select count(*) from refresh_session where account_id = ?", customer.id()))
        .isPositive();
  }

  private void collected(Login rider, String amount) throws Exception {
    jdbc.update(
        "insert into rider_cash_entry (id, account_id, kind, amount, order_id, recorded_by,"
            + " recorded_at) values (?, ?, 'collected', ?::numeric, ?, ?, now())",
        UUID.randomUUID(),
        rider.id(),
        amount,
        order(login("customer").id(), rider.id(), "DELIVERED", amount),
        rider.id());
  }

  private int deposit(String path, Login who, String key) {
    return call("POST", path, Map.of("amount", "10"), who.token(), "Idempotency-Key", key).status();
  }

  private int adjust(Login who, String reason, Map<String, Object> line) {
    return call(
            "POST",
            ADJUST,
            Map.of("reason", reason, "lines", List.of(line)),
            who.token(),
            "Idempotency-Key",
            UUID.randomUUID().toString())
        .status();
  }

  private static Map<String, Object> line(
      String product, String batch, Map<String, Object> changes) {
    Map<String, Object> line = new java.util.HashMap<>(changes);
    line.put("productId", product);
    line.put("batchNo", batch);
    return line;
  }
}
