package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.notifications.PharmacyInboxService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** Day to day work of a pharmacy, and rows that two requests create at the same moment. */
@TestPropertySource(properties = "app.support.sign-in-seconds=1")
class LaunchOpsIT extends LaunchIT {

  private static final String TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();

  @Autowired PharmacyInboxService inbox;
  @Autowired TransactionTemplate transactions;

  @Test
  void theFirstRequestsOfANewAccountCanArriveTogether() throws Exception {
    Login customer = login("customer");
    assertThat(
            count(
                together(
                    8,
                    () ->
                        call(
                            "PUT",
                            "/api/v1/customer/cart/payment-method",
                            Map.of("type", "COD"),
                            customer.token())),
                200))
        .isEqualTo(8);
    assertThat(
            count(
                together(8, () -> call("GET", "/api/v1/customer/family", null, customer.token())),
                200))
        .isEqualTo(8);
    Login rider = login("rider");
    assertThat(
            count(
                together(8, () -> call("GET", "/api/v1/rider/profile", null, rider.token())), 200))
        .isEqualTo(8);
  }

  @Test
  void aRepeatedNoticeDoesNotUndoTheWorkAroundIt() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    CompletableFuture<Void> other = new CompletableFuture<>();
    transactions.executeWithoutResult(
        first -> {
          inbox.record(shop, "order_new", "New order", "One", "1", "/orders", "same");
          // The second transaction can not see the first notice yet, so it inserts the same key.
          Thread.startVirtualThread(
              () -> {
                try {
                  transactions.executeWithoutResult(
                      second -> {
                        inbox.record(shop, "order_new", "New order", "One", "1", "/orders", "same");
                        jdbc.update("update pharmacy set name = 'Kept' where id = ?", shop);
                      });
                  other.complete(null);
                } catch (RuntimeException exception) {
                  other.completeExceptionally(exception);
                }
              });
          pause();
        });
    other.get(10, TimeUnit.SECONDS);
    assertThat(text("select name from pharmacy where id = ?", shop)).isEqualTo("Kept");
    assertThat(number("select count(*) from pharmacy_notification where pharmacy_id = ?", shop))
        .isEqualTo(1);
  }

  @Test
  void aSupportSocketMustSignInAndTheTokenIsNotReadFromTheAddress() throws Exception {
    Login owner = login("pharmacy");
    pharmacy(owner.id());
    assertThat(closed("/support/stream", null).get(5, TimeUnit.SECONDS)).isEqualTo(1008);
    assertThat(
            closed("/support/stream?accessToken=" + owner.token(), null).get(5, TimeUnit.SECONDS))
        .isEqualTo(1008);
    CompletableFuture<Integer> signedIn =
        closed("/support/stream", "{\"type\":\"auth\",\"accessToken\":\"" + owner.token() + "\"}");
    Thread.sleep(2500);
    assertThat(signedIn).isNotDone();
    assertThat(call("GET", "/orders/track", null, owner.token()).status()).isEqualTo(404);
  }

  @Test
  void aWrongExpenseIsVoidedAndStaysVisible() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String number = expense(owner, "500.00");
    expense(owner, "20.00");
    String path = "/pharmacy/expenses/" + number + "/void";
    assertThat(call("POST", path, Map.of(), owner.token()).status()).isEqualTo(400);
    assertThat(call("POST", path, null, owner.token()).status()).isEqualTo(400);
    Login other = login("pharmacy");
    pharmacy(other.id());
    assertThat(call("POST", path, Map.of("reason", "Typed twice"), other.token()).status())
        .isEqualTo(404);
    ready(call("POST", path, Map.of("reason", "Typed twice"), owner.token()));
    assertThat(call("POST", path, Map.of("reason", "Again"), owner.token()).status())
        .isEqualTo(409);
    JsonNode page = call("GET", "/pharmacy/expenses", null, owner.token()).body().path("data");
    assertThat(page.at("/summary/total").asText()).isEqualTo("20.00");
    assertThat(page.path("expenses").findValuesAsText("voidReason")).contains("Typed twice");
    assertThat(report(owner, "cash-book").toString()).doesNotContain("500.00");
    assertThat(number("select count(*) from expense where pharmacy_id = ?", shop)).isEqualTo(2);
  }

  @Test
  void aSupplierPaymentCanBeReversedOnceAndAnAdvanceIsAllowed() throws Exception {
    Login owner = login("pharmacy");
    pharmacy(owner.id());
    String supplier = supplier(owner, 1000);
    String base = "/pharmacy/distributors/" + supplier + "/payments";
    JsonNode paid = pay(owner, base, Map.of("amountRupees", 400, "mode", "cash")).body();
    String payment = paid.at("/data/distributor/transactions/0/id").asText();
    String reverse = base + "/" + payment + "/reverse";
    assertThat(call("POST", reverse, Map.of(), owner.token()).status()).isEqualTo(400);
    JsonNode back = call("POST", reverse, Map.of("reason", "Wrong supplier"), owner.token()).body();
    assertThat(back.at("/data/distributor/outstandingRupees").asInt()).isEqualTo(1000);
    assertThat(call("POST", reverse, Map.of("reason", "Again"), owner.token()).status())
        .isEqualTo(409);
    JsonNode statement = call("GET", base, null, owner.token()).body().path("data");
    assertThat(statement.path("paymentTotalRupees").asInt()).isZero();
    JsonNode book = report(owner, "cash-book");
    assertThat(book.at("/totals/balance").asText()).isEqualTo("0.00");

    assertThat(pay(owner, base, Map.of("amountRupees", 1500, "mode", "cash")).status())
        .isEqualTo(400);
    JsonNode ahead =
        pay(owner, base, Map.of("amountRupees", 1500, "mode", "cash", "advance", true)).body();
    assertThat(ahead.at("/data/distributor/outstandingRupees").asInt()).isEqualTo(-500);
  }

  @Test
  void theCreditLimitStopsABillThatPassesIt() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 100);
    ready(sell(owner, product, 1, "udhaar"));
    // No limit is set, so credit is open.
    ready(sell(owner, product, 5, "udhaar"));
    jdbc.update("update patient set credit_limit = 120 where pharmacy_id = ?", shop);
    Reply refused = sell(owner, product, 1, "udhaar");
    assertThat(refused.status()).isEqualTo(400);
    assertThat(refused.body().at("/message").asText()).contains("credit limit");
    assertThat(onHand(shop, product)).isEqualTo(94);
    ready(sell(owner, product, 1, "cash"));
  }

  @Test
  void aSupplierMayUseAnInvoiceNumberAgainNextFinancialYear() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    jdbc.update(
        "insert into distributor (id, pharmacy_id, code, code_number, name, phone, payment_terms,"
            + " opening_balance_rupees, active, show_in_purchases) values (?, ?, 'DST-1', 1,"
            + " 'Supplier', '9800011122', 'Advance', 0, true, true)",
        UUID.randomUUID(),
        shop);
    purchase(shop, 1, "2026-03-31");
    purchase(shop, 2, "2026-04-01");
    assertThatThrownBy(() -> purchase(shop, 3, "2026-12-01"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void cashIsCountedPerDay() throws Exception {
    Login owner = login("pharmacy");
    pharmacy(owner.id());
    assertThat(report(owner, "cash-book").toString()).contains("Opening cash not set");
    assertThat(
            call("POST", "/pharmacy/opening-cash", Map.of("amount", "-1"), owner.token()).status())
        .isEqualTo(400);
    assertThat(
            call(
                    "POST",
                    "/pharmacy/opening-cash",
                    Map.of("amount", "10", "day", "2099-01-01"),
                    owner.token())
                .status())
        .isEqualTo(400);
    ready(call("POST", "/pharmacy/opening-cash", Map.of("amount", "900.00"), owner.token()));
    ready(call("POST", "/pharmacy/opening-cash", Map.of("amount", "1000.00"), owner.token()));
    assertThat(report(owner, "cash-book").at("/totals/balance").asText()).isEqualTo("1000.00");
    JsonNode earlier =
        call(
                "GET",
                "/pharmacy/reports/cash-book?from=2026-01-01&to=2026-01-02",
                null,
                owner.token())
            .body();
    assertThat(earlier.toString()).contains("Opening cash not set");
    Login staff = staff(pharmacy(login("pharmacy").id()), "reports:read");
    assertThat(
            call("POST", "/pharmacy/opening-cash", Map.of("amount", "5"), staff.token()).status())
        .isEqualTo(403);
  }

  @Test
  void staffWithoutReportsDoNotSeeProfit() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    ready(sell(owner, stock(shop, 10), 1, "cash"));
    String path = "/pharmacy/dashboard?range=7d";
    JsonNode full = call("GET", path, null, owner.token()).body().path("data");
    assertThat(full.at("/window/profit/gross").asText()).isNotBlank();
    JsonNode desk =
        call("GET", path, null, staff(shop, "billing:read").token()).body().path("data");
    assertThat(desk.at("/window/sales").isMissingNode()).isFalse();
    assertThat(desk.at("/window/profit").isNull()).isTrue();
    assertThat(desk.findValues("cogs")).allMatch(JsonNode::isNull);
    JsonNode manager =
        call("GET", path, null, staff(shop, "reports:read").token()).body().path("data");
    assertThat(manager.at("/window/profit/gross").asText()).isNotBlank();
  }

  @Test
  void aPharmacyCanPauseOnlineOrdersAndSeeOldOnes() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    UUID done = placed(login("customer").id(), null, shop, "DELIVERED", product, 1, "15.00");
    UUID open =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 1, "15.00");
    String orders = "/api/v1/pharmacy/online-orders";
    String past = call("GET", orders + "/history", null, owner.token()).body().toString();
    assertThat(past).contains(done.toString()).doesNotContain(open.toString());
    assertThat(call("GET", orders + "/history?page=2", null, owner.token()).body().toString())
        .doesNotContain(done.toString());
    assertThat(call("GET", orders + "/history?page=0", null, owner.token()).status())
        .isEqualTo(400);

    Login customer = shopper(shop, product, 1);
    assertThat(call("POST", orders + "/availability", Map.of("open", "no"), owner.token()).status())
        .isEqualTo(400);
    ready(call("POST", orders + "/availability", Map.of("open", false), owner.token()));
    assertThat(checkout(customer, UUID.randomUUID().toString()).status()).isBetween(400, 422);
    ready(call("POST", orders + "/availability", Map.of("open", true), owner.token()));
    ready(checkout(customer, UUID.randomUUID().toString()));
    assertThat(
            call(
                    "POST",
                    orders + "/availability",
                    Map.of("open", false),
                    staff(shop, "online-orders:read").token())
                .status())
        .isEqualTo(403);
  }

  @Test
  void aStaffMemberWhoLeftCanJoinAnotherPharmacy() throws Exception {
    Login first = login("pharmacy");
    UUID shop = pharmacy(first.id());
    Login second = login("pharmacy");
    pharmacy(second.id());
    String phone = phone();
    String id = hire(first, phone).body().at("/data/id").asText();
    assertThat(hire(second, phone).status()).isEqualTo(409);
    ready(call("PATCH", "/pharmacy/staff/" + id, Map.of("disabled", true), first.token()));
    ready(hire(second, phone));
    assertThat(number("select count(*) from pharmacy_membership where pharmacy_id = ?", shop))
        .isEqualTo(1);
    // An owner's number is never released this way.
    String owner = text("select phone from account where id = ?", first.id());
    jdbc.update("update account set disabled = true where id = ?", first.id());
    assertThat(hire(second, owner.substring(3)).status()).isEqualTo(409);
  }

  @Test
  void aPharmacyWithBillsCannotBeDeleted() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    ready(sell(owner, stock(shop, 10), 1, "cash"));
    assertThatThrownBy(() -> jdbc.update("delete from pharmacy where id = ?", shop))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void supportFindsOrdersThatStoppedMoving() throws Exception {
    Login admin = login("admin");
    UUID customer = login("customer").id();
    UUID stuck = order(customer, null, "ASSIGNING_RIDER", "50");
    UUID fresh = order(customer, null, "ASSIGNING_RIDER", "50");
    UUID done = order(customer, null, "DELIVERED", "50");
    jdbc.update(
        "update customer_order set updated_at = now() - interval '31 minutes', patient_name = ?"
            + " where id in (?, ?)",
        "Stuck " + customer,
        stuck,
        done);
    jdbc.update(
        "update customer_order set patient_name = ? where id = ?", "Stuck " + customer, fresh);
    Reply found =
        call("GET", "/api/v1/admin/orders?status=STUCK&q=" + customer, null, admin.token());
    assertThat(found.status()).as("%s", found.body()).isEqualTo(200);
    assertThat(found.body().at("/data/total").asInt()).isEqualTo(1);
    assertThat(found.body().at("/data/orders/0/id").asText()).isEqualTo(stuck.toString());

    // Placed later, but nothing happened to it for longer.
    jdbc.update(
        "update customer_order set updated_at = now() - interval '2 hours', created_at = now() +"
            + " interval '1 minute' where id = ?",
        fresh);
    found =
        call(
            "GET",
            "/api/v1/admin/orders?status=STUCK&sort=oldest&q=" + customer,
            null,
            admin.token());
    assertThat(found.body().at("/data/orders/0/id").asText()).isEqualTo(fresh.toString());
    assertThat(found.body().at("/data/orders/1/id").asText()).isEqualTo(stuck.toString());
  }

  @Test
  void aRepeatedCashDepositCountsOnce() throws Exception {
    Login admin = login("admin");
    Login rider = rider();
    jdbc.update(
        "insert into rider_cash_entry (id, account_id, kind, amount, order_id, recorded_by,"
            + " recorded_at) values (?, ?, 'collected', 500, ?, ?, now())",
        UUID.randomUUID(),
        rider.id(),
        order(login("customer").id(), rider.id(), "DELIVERED", "500"),
        rider.id());
    String path = "/api/v1/admin/riders/" + rider.id() + "/cash-deposits";
    Map<String, Object> body = Map.of("amount", "200");
    assertThat(call("POST", path, body, admin.token()).status()).isEqualTo(400);
    String key = UUID.randomUUID().toString();
    assertThat(
            count(
                together(3, () -> call("POST", path, body, admin.token(), "Idempotency-Key", key)),
                200))
        .isEqualTo(3);
    assertThat(text("select sum(amount) from rider_cash_entry where account_id = ?", rider.id()))
        .isEqualTo("300.00");
  }

  @Test
  void reviewersSeeWhatTheyMustCheck() throws Exception {
    Login admin = login("admin");
    Login rider = rider();
    jdbc.update(
        "insert into rider_cashout (id, account_id, amount, status, payout_kind, upi_id,"
            + " created_at) values (?, ?, 50, 'requested', 'upi', 'launch@upi', now())",
        UUID.randomUUID(),
        rider.id());
    assertThat(
            call("GET", "/api/v1/admin/riders/" + rider.id(), null, admin.token())
                .body()
                .at("/data/aadhaarNumber")
                .isNull())
        .isTrue();
    jdbc.update(
        "update rider_profile set aadhaar_number = '123412342341', pan_number = 'ABCDE1234F' where"
            + " account_id = ?",
        rider.id());
    JsonNode queue = call("GET", "/api/v1/admin/rider-cashouts", null, admin.token()).body();
    JsonNode mine = null;
    for (JsonNode row : queue.at("/data/cashouts")) {
      mine = rider.id().toString().equals(row.path("accountId").asText()) ? row : mine;
    }
    assertThat(mine).isNotNull();
    assertThat(mine.path("name").asText()).isEqualTo("Launch Rider");
    JsonNode detail =
        call("GET", "/api/v1/admin/riders/" + rider.id(), null, admin.token()).body().path("data");
    assertThat(detail.path("upiId").asText()).isEqualTo("launch@upi");
    assertThat(detail.path("accountHolder").asText()).isEqualTo("Rider");
    assertThat(detail.path("aadhaarNumber").asText()).isEqualTo("XXXXXXXX2341");
    assertThat(detail.path("panNumber").asText()).isEqualTo("ABCDE1234F");

    UUID live = pharmacy(login("pharmacy").id());
    jdbc.update(
        "update pharmacy set recheck_status = 'pending_compliance', submitted_at = now()"
            + " where id = ?",
        live);
    boolean seen = false;
    for (JsonNode row :
        call(
                "GET",
                "/pharmacy-applications?status=pending_compliance&size=100",
                null,
                admin.token())
            .body()
            .at("/data/applications")) {
      if (live.toString().equals(row.path("pharmacyId").asText())) {
        seen = row.path("live").asBoolean();
      }
    }
    assertThat(seen).isTrue();
  }

  private Reply hire(Login owner, String phone) {
    return call(
        "POST",
        "/pharmacy/staff",
        Map.of(
            "phone",
            phone,
            "displayName",
            "Ravi",
            "pin",
            "1234",
            "permissions",
            List.of("billing:read")),
        owner.token());
  }

  private String expense(Login owner, String amount) {
    Reply saved =
        call(
            "POST",
            "/pharmacy/expenses",
            Map.of(
                "spentOn",
                TODAY,
                "party",
                "Vendor",
                "category",
                "Canteen",
                "paymentMode",
                "cash",
                "amount",
                amount,
                "gst",
                0),
            owner.token(),
            "Idempotency-Key",
            UUID.randomUUID().toString());
    ready(saved);
    return saved.body().at("/data/expense/number").asText();
  }

  private String supplier(Login owner, int opening) {
    Reply saved =
        call(
            "POST",
            "/pharmacy/distributors",
            Map.of(
                "name",
                "Supplier",
                "phone",
                "9800011122",
                "paymentTerms",
                "Advance",
                "openingBalanceRupees",
                opening),
            owner.token());
    ready(saved);
    return saved.body().at("/data/distributor/id").asText();
  }

  private Reply pay(Login owner, String path, Map<String, Object> body) {
    return call("POST", path, body, owner.token(), "Idempotency-Key", UUID.randomUUID().toString());
  }

  private JsonNode report(Login owner, String id) {
    Reply reply =
        call(
            "GET",
            "/pharmacy/reports/" + id + "?from=" + TODAY + "&to=" + TODAY,
            null,
            owner.token());
    ready(reply);
    return reply.body().path("data");
  }

  private Reply sell(Login owner, String product, int qty, String tender) {
    Map<String, Object> body = new HashMap<>();
    body.put("patientName", "Asha");
    body.put("patientPhone", "9800011122");
    body.put("tender", tender);
    body.put("lines", List.of(Map.of("productId", product, "batchNo", "B1", "qty", qty)));
    return call(
        "POST",
        "/pharmacy/bills",
        body,
        owner.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private void purchase(UUID shop, int number, String day) {
    jdbc.update(
        "insert into purchase (id, pharmacy_id, code, code_number, distributor_code, invoice_no,"
            + " invoice_date, taxable, gst, total, ledger_amount, actor_account_id, recorded_at)"
            + " values (?, ?, ?, ?, 'DST-1', 'INV-1', ?::date, 1, 0, 1, 1, ?, now())",
        UUID.randomUUID(),
        shop,
        "PUR-" + number,
        number,
        day,
        UUID.randomUUID());
  }

  private CompletableFuture<Integer> closed(String path, String first) {
    CompletableFuture<Integer> code = new CompletableFuture<>();
    WebSocket socket =
        HttpClient.newHttpClient()
            .newWebSocketBuilder()
            .buildAsync(
                URI.create("ws://127.0.0.1:" + port + path),
                new WebSocket.Listener() {
                  @Override
                  public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
                    code.complete(status);
                    return null;
                  }
                })
            .join();
    if (first != null) {
      socket.sendText(first, true).join();
    }
    return code;
  }

  private static void pause() {
    try {
      Thread.sleep(500);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
    }
  }
}
