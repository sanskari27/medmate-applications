package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.medmate.pharmacy.application.orders.PayoutService;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.security.SecretText;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** docs/admin-portal/12-payouts.md, with real transactions beside each other. */
class LaunchPaymentIT extends LaunchIT {

  private static final String PAYOUTS = "/api/v1/admin/payouts";
  private static final String PAYMENTS = PAYOUTS + "/payments";
  private static final String MINE = "/api/v1/pharmacy/payouts";
  private static final String FULL = "123456789012";
  private static final Map<String, Object> WHY = Map.of("reason", "Checked with the shop");
  private static final Map<String, Object> CODE =
      Map.of("reasonCode", "other", "note", "The bank sent it back");

  @Autowired private SecretText secrets;
  @Autowired private PharmacyRepository pharmacies;
  @Autowired private PayoutService payouts;

  private Login finance;
  private Login admin;

  @BeforeEach
  void signIn() throws Exception {
    finance = platformStaff("finance");
    admin = login("admin");
  }

  // ---- payments

  @Test
  void eachShopGetsAPaymentOfItsOwn() throws Exception { // 12 AC-1, AC-3, AC-4
    UUID one = paidShop();
    UUID two = paidShop();
    earned(one, "600.10");
    earned(one, "399.90");
    earned(two, "250");
    JsonNode made =
        data(
            call(
                "POST",
                PAYMENTS,
                Map.of("pharmacyIds", List.of(one, two, UUID.randomUUID())),
                finance.token()));
    Map<String, JsonNode> of = new HashMap<>();
    made.forEach(row -> of.put(row.path("pharmacyId").asText(), row));
    assertThat(made).hasSize(3);
    String first = of.get(one.toString()).path("paymentId").asText();
    String second = of.get(two.toString()).path("paymentId").asText();
    assertThat(of.get(one.toString()).path("total").asText()).isEqualTo("1000.00");
    assertThat(of.get(two.toString()).path("total").asText()).isEqualTo("250.00");
    // A problem with one shop does not stop the others.
    assertThat(made.findValuesAsText("problem")).containsOnlyOnce("Pharmacy was not found");
    ready(send(first));
    ready(send(second));

    Reply wrong = pay(first, "999", "UTR 77" + first, finance);
    assertThat(wrong.status()).isEqualTo(400);
    assertThat(wrong.body().path("message").asText())
        .contains("This payment is ₹1,000.00, and you typed ₹999.00.");
    ready(pay(first, "1000", "UTR 77" + first, finance));
    assertThat(refused(pay(second, "250", "utr77 " + first.toUpperCase(), finance)))
        .contains("used before, for a payment, a cash-out or a deposit of a rider");
    // The lost answer: the same entry once more is fine and changes nothing.
    ready(pay(first, "1000", "utr 77" + first, finance));
    assertThat(
            number(
                "select count(*) from staff_audit where action = 'payout.paid' and record_id = ?",
                first))
        .isEqualTo(1);
    assertThat(
            refused(
                post(
                    first + "/paid",
                    Map.of("amount", "1000", "reference", "UTR 77" + first, "paidOn", day(-1)),
                    finance)))
        .contains("marked this payment as paid");
    // 04 AC-7: the second person reads who was first, and when.
    assertThat(refused(pay(first, "1000", "UTR 78" + first, admin)))
        .startsWith("Launch marked this payment as paid on ")
        .endsWith("Do not make another transfer for it.");
    ready(pay(second, "250.00", "UTR 78" + first, finance));
    assertThat(status(second)).isEqualTo("paid");
  }

  @Test
  void aWrongEntryIsRefused() throws Exception {
    assertThat(call("POST", PAYMENTS, Map.of(), finance.token()).status()).isEqualTo(400);
    UUID shop = paidShop();
    earned(shop, "100");
    String payment = prepare(shop, finance).path("paymentId").asText();
    ready(send(payment));
    for (Map<String, String> body :
        List.of(
            Map.of("amount", "1,00", "reference", "UTR 1"),
            Map.of("amount", "100", "reference", " "),
            Map.of("amount", "100", "reference", "UTR 1", "paidOn", "yesterday"),
            Map.of("amount", "100", "reference", "UTR 1", "paidOn", "2020-01-01"),
            Map.of("amount", "100", "reference", "UTR 1", "paidOn", "2099-01-01"))) {
      assertThat(post(payment + "/paid", body, finance).status()).as("%s", body).isEqualTo(400);
    }
    assertThat(post(UUID.randomUUID() + "/sent", null, finance).status()).isEqualTo(404);
    assertThat(call("GET", PAYMENTS + "/" + UUID.randomUUID(), null, finance.token()).status())
        .isEqualTo(404);
    for (String wrong :
        List.of("/payments?status=due", "?show=all", "/orders?from=1", "/payments?page=0")) {
      assertThat(call("GET", PAYOUTS + wrong, null, finance.token()).status())
          .as(wrong)
          .isEqualTo(400);
    }
  }

  @Test
  void nothingIsPaidWithoutConfirmedBankDetails() throws Exception { // 12 AC-5
    UUID shop = pharmacy(login("pharmacy").id());
    UUID name = name(shop);
    earned(shop, "700");
    assertThat(due(name).path("bank").asText()).isEqualTo("missing");
    assertThat(due(name).path("parts").path("amount").asText()).isEqualTo("700.00");
    assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Bank details missing.");
    ready(record(shop, FULL, finance));
    assertThat(due(name).path("bank").asText()).isEqualTo("waiting");
    assertThat(prepare(shop, finance).path("problem").asText())
        .isEqualTo("New bank details wait for confirmation.");
    confirm(shop);
    assertThat(due(name).path("bank").asText()).isEqualTo("ready");
    assertThat(read(PAYOUTS + "?show=ready&q=" + name, finance).path("total").asInt()).isEqualTo(1);
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("700.00");
  }

  @Test
  void thePersonWhoPreparedCannotApprove() throws Exception { // 12 AC-6
    UUID shop = paidShop();
    earned(shop, "9000");
    JsonNode made = prepare(shop, admin);
    String request = made.path("approval").path("id").asText();
    assertThat(approve(request, admin).status()).isEqualTo(403);
    assertThat(approve(request, finance).status()).isEqualTo(403);
    ready(
        call(
            "POST", "/api/v1/admin/approvals/" + request + "/reject", WHY, login("admin").token()));
    String payment = made.path("paymentId").asText();
    assertThat(read(PAYMENTS + "/" + payment, finance).path("payment").path("approval").asText())
        .isEqualTo("missing");
    // A rejection does not make one person enough.
    assertThat(refused(send(payment))).contains("A second person must approve");
    String next = data(post(payment + "/approval", WHY, admin)).path("id").asText();
    ready(approve(next, login("admin")));
    ready(send(payment));
    assertThat(refused(post(payment + "/approval", WHY, admin))).contains("as sent on");
    UUID small = paidShop();
    earned(small, "10");
    String alone = prepare(small, admin).path("paymentId").asText();
    assertThat(refused(post(alone + "/approval", WHY, admin))).contains("needs no approval");
  }

  @Test
  void aPaymentThatCameBackMakesItsOrdersDueAgain() throws Exception { // 12 AC-7
    UUID shop = paidShop();
    earned(shop, "1000");
    String payment = paid(shop, "1000", finance);
    assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Nothing is due now.");
    JsonNode request = data(post(payment + "/failed", CODE, finance));
    assertThat(status(payment)).isEqualTo("paid");
    JsonNode sheet = read("/api/v1/admin/approvals/" + request.path("id").asText(), admin);
    assertThat(sheet.path("sheet").toString()).contains("1000.00", "UTR ", "can be paid again");
    ready(approve(request.path("id").asText(), admin));

    JsonNode detail = read(PAYMENTS + "/" + payment, finance);
    assertThat(detail.path("history").findValuesAsText("step"))
        .containsExactly("prepared", "sent", "paid", "failed");
    assertThat(detail.path("history").get(3).path("note").asText())
        .isEqualTo("Other. The bank sent it back");
    // The payment still shows what it was made of.
    assertThat(detail.path("entries")).hasSize(1);
    JsonNode second = prepare(shop, finance);
    assertThat(second.path("total").asText()).isEqualTo("1000.00");
    assertThat(second.path("paymentId").asText()).isNotEqualTo(payment);
    JsonNode statement = read(PAYOUTS + "/shops/" + shop + "/statement", finance);
    assertThat(statement.path("movements").findValuesAsText("kind"))
        .contains("payment", "payment_failed");
    assertThat(statement.path("closing").asText()).isEqualTo("1000.00");
    assertThat(refused(post(payment + "/failed", CODE, finance))).contains("as failed on");
  }

  @Test
  void aTransferThatNeverLeftNeedsNoSecondPerson() throws Exception { // PAY-5
    UUID shop = paidShop();
    earned(shop, "100");
    String payment = prepare(shop, finance).path("paymentId").asText();
    assertThat(refused(post(payment + "/failed", CODE, finance))).contains("You can send it");
    ready(send(payment));
    assertThat(post(payment + "/failed", Map.of("reasonCode", "no"), finance).status())
        .isEqualTo(400);
    assertThat(data(post(payment + "/failed", CODE, finance)).path("id").isMissingNode()).isTrue();
    assertThat(status(payment)).isEqualTo("failed");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("100.00");
    assertThat(refused(post(payment + "/withdraw", WHY, finance))).contains("as failed on");
  }

  /** One person alone cannot undo what two people decided. */
  @Test
  void aLargeTransferFailsOnlyWithASecondPerson() throws Exception { // PAY-5
    UUID shop = paidShop();
    earned(shop, "9000");
    JsonNode made = prepare(shop, finance);
    String payment = made.path("paymentId").asText();
    ready(approve(made.path("approval").path("id").asText(), admin));
    ready(send(payment));
    assertThat(read(PAYMENTS + "/" + payment, finance).path("secondToFail").asText())
        .isEqualTo("approved");
    String request = data(post(payment + "/failed", CODE, finance)).path("id").asText();
    assertThat(request).isNotBlank();
    assertThat(status(payment)).isEqualTo("sent");
    JsonNode sheet = read("/api/v1/admin/approvals/" + request, admin).path("sheet");
    assertThat(sheet.path("facts").findValuesAsText("label"))
        .contains("Marked as sent")
        .doesNotContain("Marked as paid");
    assertThat(sheet.path("changes").get(0).path("before").asText()).isEqualTo("Sent");
    assertThat(approve(request, finance).status()).isEqualTo(403);
    ready(approve(request, admin));
    assertThat(status(payment)).isEqualTo("failed");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("9000.00");

    // What V58 carried over as sent. Here the transfer is found in the bank before the decision.
    UUID other = paidShop();
    UUID order = earned(other, "300");
    String old = imported(other, order, "sent", oldRequest(other, order));
    request = data(post(old + "/failed", CODE, finance)).path("id").asText();
    assertThat(request).isNotBlank();
    ready(pay(old, "300", "UTR " + old, finance));
    JsonNode detail = read(PAYMENTS + "/" + old, finance);
    assertThat(detail.path("failRequest").isNull()).isTrue();
    assertThat(approve(request, admin).status()).isEqualTo(409);
    assertThat(detail.path("secondToFail").asText()).isEqualTo("paid");
    request = data(post(old + "/failed", CODE, finance)).path("id").asText();
    // The admin agrees to what the request says, and that was "paid".
    byHand(
        "update pharmacy_payment set status = 'sent', paid_at = null, paid_by = null,"
            + " paid_on = null, reference = null where id = ?",
        UUID.fromString(old));
    assertThat(refused(approve(request, admin))).isEqualTo("This changed. Prepare it again.");
    assertThat(status(old)).isEqualTo("sent");
  }

  /** Otherwise one person could send the same money again and again with "failed" in between. */
  @Test
  void aFailedTransferStillCountsForTheDay() throws Exception { // 03 rule 9
    UUID shop = paidShop();
    earned(shop, "3000");
    String first = prepare(shop, finance).path("paymentId").asText();
    ready(send(first));
    ready(post(first + "/failed", CODE, finance));
    JsonNode again = prepare(shop, finance);
    assertThat(again.path("total").asText()).isEqualTo("3000.00");
    String request = again.path("approval").path("id").asText();
    JsonNode why = read("/api/v1/admin/approvals/" + request, admin).path("why");
    assertThat(why.path("reason").asText()).isEqualTo("total");
    assertThat(why.path("total").asText()).isEqualTo("3000.00");
    assertThat(why.path("counted").get(0).path("state").asText()).isEqualTo("failed");
    assertThat(Instant.parse(why.path("counted").get(0).path("at").asText()))
        .isEqualTo(
            jdbc.queryForObject(
                    "select sent_at from pharmacy_payment where id = ?::uuid",
                    Timestamp.class,
                    first)
                .toInstant());
    assertThat(refused(send(again.path("paymentId").asText()))).contains("second person");

    // From the time it was sent, not from the time it came back.
    UUID old = paidShop();
    earned(old, "3000");
    first = prepare(old, finance).path("paymentId").asText();
    ready(send(first));
    ready(post(first + "/failed", CODE, finance));
    jdbc.execute(
        "set session_replication_role = replica; update pharmacy_payment set sent_at ="
            + " now() - interval '25 hours' where id = '"
            + first
            + "'; reset session_replication_role");
    assertThat(prepare(old, finance).path("approval").isNull()).isTrue();
  }

  @Test
  void aPaymentOnItsWayCountsForTheNextOne() throws Exception { // 03 rule 9
    UUID shop = paidShop();
    earned(shop, "3000");
    ready(send(prepare(shop, finance).path("paymentId").asText()));
    earned(shop, "2000.01");
    JsonNode next = prepare(shop, finance);
    assertThat(next.path("total").asText()).isEqualTo("2000.01");
    assertThat(refused(send(next.path("paymentId").asText()))).contains("second person");
  }

  /** The first answer was lost, so the same person presses again. */
  @Test
  void whoMarkedItAsSentReadsThatItWasThem() throws Exception { // PAY-12
    UUID shop = paidShop();
    earned(shop, "100");
    String payment = prepare(shop, finance).path("paymentId").asText();
    ready(send(payment));
    assertThat(refused(send(payment)))
        .startsWith("You marked this payment as sent already, on ")
        .endsWith("Look at the bank before you transfer.");
    assertThat(refused(post(payment + "/sent", null, admin)))
        .startsWith("Launch marked this payment as sent on ")
        .endsWith("Do not make another transfer for it.");
  }

  @Test
  void onlyTheAmountThatThePersonSawIsPrepared() throws Exception { // PAY-2
    UUID shop = paidShop();
    earned(shop, "100");
    assertThat(prepare(shop, "90.00").path("problem").asText())
        .isEqualTo("The amount is ₹100.00 now and not ₹90.00. Look at it and prepare it again.");
    assertThat(prepare(shop, "a lot").path("problem").asText()).contains("in rupees");
    assertThat(prepare(shop, "100.00").path("total").asText()).isEqualTo("100.00");
  }

  @Test
  void aWithdrawnPaymentGivesItsOrdersBack() throws Exception {
    UUID shop = paidShop();
    earned(shop, "100");
    String payment = prepare(shop, finance).path("paymentId").asText();
    assertThat(post(payment + "/withdraw", Map.of("reason", " "), finance).status()).isEqualTo(400);
    ready(post(payment + "/withdraw", WHY, finance));
    assertThat(refused(send(payment))).startsWith("Launch withdrew this payment on ");
    assertThat(read(PAYMENTS + "/" + payment, finance).path("history").toString())
        .contains("Checked with the shop");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("100.00");

    // A withdrawal ends the request itself. If it ever does not, the approval still finds out.
    UUID large = paidShop();
    earned(large, "9000");
    JsonNode made = prepare(large, finance);
    byHand(
        "update pharmacy_payment set status = 'withdrawn', withdrawn_at = now() where id = ?",
        UUID.fromString(made.path("paymentId").asText()));
    assertThat(refused(approve(made.path("approval").path("id").asText(), admin)))
        .isEqualTo("This changed. Prepare it again.");
  }

  /** AC-9: one page answers why it is this amount, to the paisa. */
  @Test
  void thePaymentShowsWhereEachPaisaComesFrom() throws Exception { // 12 AC-9
    UUID shop = paidShop();
    UUID wrong = priced(shop, "500.55", "50.50", "20.20", "5");
    UUID back = priced(shop, "100.00", "0", "0", "5");
    correct(shop, wrong, null, "-12.34");
    jdbc.update(
        "insert into payout_correction (id, pharmacy_id, payout_id, kind, amount, returned,"
            + " created_at) values (?, ?, ?, 'return', -38, 40, now())",
        UUID.randomUUID(),
        shop,
        back);
    JsonNode detail =
        read(PAYMENTS + "/" + prepare(shop, finance).path("paymentId").asText(), finance);
    JsonNode sum = detail.path("sum");
    // Goods 600.55, the shop bears 30.30 of the discount, 40.00 came back.
    assertThat(sum.path("goods").asText()).isEqualTo("600.55");
    assertThat(sum.path("discount").asText()).isEqualTo("30.30");
    assertThat(sum.path("returned").asText()).isEqualTo("40.00");
    assertThat(sum.path("commission").asText()).isEqualTo("26.51");
    assertThat(sum.path("correction").asText()).isEqualTo("-12.34");
    assertThat(sum.path("amount").asText()).isEqualTo("491.40");
    assertThat(detail.path("payment").path("total").asText()).isEqualTo("491.40");
    BigDecimal added = BigDecimal.ZERO;
    for (JsonNode entry : detail.path("entries")) {
      JsonNode parts = entry.path("parts");
      assertThat(
              money(parts, "goods")
                  .subtract(money(parts, "discount"))
                  .subtract(money(parts, "returned"))
                  .subtract(money(parts, "commission"))
                  .add(money(parts, "correction")))
          .isEqualByComparingTo(money(parts, "amount"));
      added = added.add(money(parts, "amount"));
    }
    assertThat(added).isEqualByComparingTo("491.40");
    assertThat(detail.path("entries").findValuesAsText("medmateDiscount")).contains("20.20");
    assertThat(detail.path("account").path("number").asText()).isEqualTo("•••• 9012");
    assertThat(detail.toString()).doesNotContain(FULL);
  }

  // ---- holds, bank details, balance

  @Test
  void anOrderOnHoldStaysOut() throws Exception { // 12 AC-10
    UUID shop = paidShop();
    UUID disputed = earned(shop, "300");
    earned(shop, "500");
    correct(shop, disputed, null, "-10");
    String before = prepare(shop, finance).path("paymentId").asText();
    ready(hold(shop, disputed, finance));
    JsonNode held = read(PAYOUTS + "/orders?pharmacyId=" + shop, finance).path("rows");
    assertThat(held.findValuesAsText("state")).containsExactlyInAnyOrder("held", "due");
    // It was in a payment that had not left, so that one is gone.
    assertThat(status(before)).isEqualTo("withdrawn");
    assertThat(refused(hold(shop, disputed, finance))).isEqualTo("This is on hold already.");
    JsonNode made = prepare(shop, finance);
    assertThat(made.path("total").asText()).isEqualTo("500.00");
    JsonNode detail = read(PAYOUTS + "/shops/" + shop, finance);
    assertThat(detail.path("due").path("held").asText()).isEqualTo("290.00");
    String hold = detail.path("holds").get(0).path("id").asText();
    ready(call("POST", PAYOUTS + "/holds/" + hold + "/release", WHY, finance.token()));
    assertThat(refused(call("POST", PAYOUTS + "/holds/" + hold + "/release", WHY, finance.token())))
        .contains("released already");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("290.00");

    // After sent there is only a correction.
    ready(send(made.path("paymentId").asText()));
    String other =
        text(
            "select id::text from pharmacy_payout where payment_id = ?::uuid",
            made.path("paymentId").asText());
    assertThat(refused(hold(shop, UUID.fromString(other), finance)))
        .contains("Add a correction instead");
    assertThat(hold(shop, UUID.randomUUID(), finance).status()).isEqualTo(404);
    assertThat(
            call("POST", PAYOUTS + "/holds/" + UUID.randomUUID() + "/release", WHY, finance.token())
                .status())
        .isEqualTo(404);
  }

  @Test
  void aLockedPharmacyIsPaidOnlyAfterARelease() throws Exception { // 12 rule 10
    UUID shop = paidShop();
    earned(shop, "300");
    String payment = prepare(shop, finance).path("paymentId").asText();
    Map<String, Object> locked = Map.of("reasonCode", "fraud", "note", "Invoices look wrong");
    ready(call("POST", "/pharmacy-owners/" + shop + "/block", locked, admin.token()));
    assertThat(status(payment)).isEqualTo("withdrawn");
    assertThat(prepare(shop, finance).path("problem").asText())
        .isEqualTo("This pharmacy is on hold.");
    String hold =
        read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0).path("id").asText();
    String release = PAYOUTS + "/holds/" + hold + "/release";
    assertThat(refused(call("POST", release, WHY, finance.token()))).contains("Unlock it first");
    ready(call("POST", "/pharmacy-owners/" + shop + "/unblock", WHY, admin.token()));
    // Unlocking is no decision about the money.
    assertThat(prepare(shop, finance).path("problem").asText())
        .isEqualTo("This pharmacy is on hold.");
    String request = data(call("POST", release, WHY, finance.token())).path("id").asText();
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("The whole pharmacy", "The pharmacy was locked");
    ready(approve(request, admin));
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("300.00");
  }

  /** The request is older than the second lock, so it must not open the way to the money. */
  @Test
  void aPharmacyThatWasLockedAgainIsNotReleased() throws Exception { // 12 rule 10
    UUID shop = paidShop();
    earned(shop, "300");
    Map<String, Object> locked = Map.of("reasonCode", "fraud", "note", "Invoices look wrong");
    String block = "/pharmacy-owners/" + shop;
    ready(call("POST", block + "/block", locked, admin.token()));
    assertThat(read(PAYOUTS + "/shops/" + shop, finance).path("locked").asBoolean()).isTrue();
    ready(call("POST", block + "/unblock", WHY, admin.token()));
    JsonNode page = read(PAYOUTS + "/shops/" + shop, finance);
    assertThat(page.path("locked").asBoolean()).isFalse();
    String request =
        data(release(page.path("holds").get(0).path("id").asText(), finance)).path("id").asText();
    ready(call("POST", block + "/block", locked, admin.token()));
    assertThat(refused(approve(request, admin))).isEqualTo("This changed. Prepare it again.");
    ready(call("POST", block + "/unblock", WHY, admin.token()));
    assertThat(prepare(shop, finance).path("problem").asText())
        .isEqualTo("This pharmacy is on hold.");

    // The same at one moment.
    String hold =
        read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0).path("id").asText();
    String again = data(release(hold, finance)).path("id").asText();
    List<Reply> replies =
        queued(
            shop,
            () -> call("POST", block + "/block", locked, admin.token()),
            () -> approve(again, admin));
    ready(replies.get(0));
    assertThat(refused(replies.get(1))).isEqualTo("This changed. Prepare it again.");

    // Nobody can release the hold while a request waits, so this changes it by hand.
    ready(call("POST", block + "/unblock", WHY, admin.token()));
    String third = data(release(hold, finance)).path("id").asText();
    byHand(
        "update payout_hold set released_at = now(), released_by = ?, release_approval_id = ?"
            + " where id = ?",
        admin.id(),
        UUID.fromString(third),
        UUID.fromString(hold));
    assertThat(refused(approve(third, admin))).isEqualTo("This changed. Prepare it again.");
  }

  /** A hold by finance ends with one person, so it must not stand in the way of a stricter one. */
  @Test
  void aStrictHoldReplacesAWeakOne() throws Exception { // PAY-6, PAY-7
    for (boolean whole : new boolean[] {true, false}) {
      UUID shop = paidShop();
      UUID order = whole ? null : earned(shop, "300");
      ready(hold(shop, order, finance));
      String weak =
          read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0).path("id").asText();
      if (!whole) {
        assertThat(orderPage(shop, order).path("hold").path("strict").asBoolean()).isFalse();
      }
      ready(hold(shop, order, admin));
      if (!whole) {
        assertThat(orderPage(shop, order).path("hold").path("strict").asBoolean()).isTrue();
      }
      assertThat(refused(hold(shop, order, admin))).isEqualTo("This is on hold already.");
      assertThat(refused(hold(shop, order, finance))).isEqualTo("This is on hold already.");
      assertThat(refused(release(weak, finance))).contains("a stricter one replaced it");

      // Both are in the history, and in the log.
      JsonNode holds = read(PAYOUTS + "/shops/" + shop, finance).path("holds");
      assertThat(holds).hasSize(2);
      assertThat(holds.get(0).path("strict").asBoolean()).isTrue();
      assertThat(holds.get(0).path("releasedAt").isNull()).isTrue();
      assertThat(holds.get(1).path("id").asText()).isEqualTo(weak);
      assertThat(holds.get(1).path("releaseReason").asText())
          .isEqualTo("A hold that needs a second person replaced it.");
      assertThat(
              jdbc.queryForList(
                  "select action from staff_audit where record_id = ? order by at",
                  String.class,
                  (whole ? shop : order).toString()))
          .containsExactly("payout.hold", "payout.release", "payout.hold");

      String request = data(release(holds.get(0).path("id").asText(), finance)).path("id").asText();
      assertThat(prepare(shop, finance).path("paymentId").isNull()).isTrue();
      ready(approve(request, admin));
      assertThat(
              number(
                  "select count(*) from payout_hold where pharmacy_id = ? and released_at is null",
                  shop))
          .isZero();
    }
  }

  @Test
  void aStrictHoldBesideTheReleaseOfAWeakOne() throws Exception { // PAY-7
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      UUID order = earned(shop, "100");
      ready(hold(shop, order, finance));
      String weak =
          read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0).path("id").asText();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2,
              () ->
                  turn.getAndIncrement() == 0 ? release(weak, finance) : hold(shop, order, admin));
      // Whoever was first, the hold of the admin stands.
      assertThat(count(replies, 200) + count(replies, 409)).isEqualTo(2);
      assertThat(
              jdbc.queryForList(
                  "select strict from payout_hold where pharmacy_id = ? and released_at is null",
                  Boolean.class,
                  shop))
          .containsExactly(true);
      assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Nothing is due now.");
    }
  }

  /** The release has read the hold before it waits, and must not trust that copy. */
  @Test
  void aReleaseThatWaitedDoesNotEndTwice() throws Exception { // PAY-7
    UUID shop = paidShop();
    UUID order = earned(shop, "100");
    ready(hold(shop, order, finance));
    String weak =
        read(PAYOUTS + "/shops/" + shop, finance).path("holds").findValuesAsText("id").get(0);
    List<Reply> replies =
        queued(shop, () -> hold(shop, order, admin), () -> release(weak, finance));
    ready(replies.get(0));
    assertThat(refused(replies.get(1))).contains("a stricter one replaced it");
    assertThat(
            jdbc.queryForList(
                "select strict from payout_hold where pharmacy_id = ? and released_at is null",
                Boolean.class,
                shop))
        .containsExactly(true);
    UUID other = paidShop();
    ready(hold(other, null, finance));
    String once =
        read(PAYOUTS + "/shops/" + other, finance).path("holds").findValuesAsText("id").get(0);
    replies = queued(other, () -> release(once, finance), () -> release(once, admin));
    ready(replies.get(0));
    assertThat(refused(replies.get(1))).contains("was released already");
    assertThat(
            number(
                "select count(*) from staff_audit where action = 'payout.release' and record_id = ?",
                other.toString()))
        .isEqualTo(1);
  }

  /** A return of the order can be in another payment than the order itself. */
  @Test
  void aHoldStopsEveryPaymentWithAnEntryOfTheOrder() throws Exception { // 12 AC-10
    UUID shop = paidShop();
    UUID disputed = earned(shop, "300");
    String first = prepare(shop, finance).path("paymentId").asText();
    ready(send(first));
    assertThat(orderPage(shop, disputed).path("order").path("paymentStatus").asText())
        .isEqualTo("sent");
    assertThat(orderPage(shop, disputed).path("hold").isNull()).isTrue();
    returned(shop, disputed, "100");
    earned(shop, "500");
    JsonNode second = prepare(shop, finance);
    assertThat(second.path("total").asText()).isEqualTo("400.00");
    assertThat(refused(hold(shop, disputed, finance))).contains("Add a correction instead");
    ready(post(first + "/failed", CODE, finance));
    ready(hold(shop, disputed, finance));
    assertThat(status(second.path("paymentId").asText())).isEqualTo("withdrawn");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("500.00");
  }

  /** What a shop owes is more than its payable orders when it is on hold or orders still wait. */
  @Test
  void theDebtOfAShopOnHoldIsStillShown() throws Exception { // 12 rule 5
    UUID shop = paidShop();
    UUID name = name(shop);
    UUID first = earned(shop, "200");
    paid(shop, "200", finance);
    correct(shop, first, null, "-200");
    earned(shop, "50", "1 day");
    assertThat(due(name).path("toPay").asText()).isEqualTo("-200.00");
    assertThat(due(name).path("owes").asText()).isEqualTo("150.00");
    ready(hold(shop, null, finance));
    JsonNode row = read(PAYOUTS + "?show=owes&q=" + name, finance).path("rows").get(0);
    assertThat(row.path("toPay").asText()).isEqualTo("0.00");
    assertThat(row.path("owes").asText()).isEqualTo("150.00");
    assertThat(row.path("owesSince").asText()).isNotBlank();
    JsonNode page = read(PAYOUTS + "/shops/" + shop, finance);
    assertThat(page.path("due").path("owes").asText()).isEqualTo("150.00");
    assertThat(page.path("balance").asText()).isEqualTo("-150.00");
    // An order that waits is worth more than the debt: the next payments cover it.
    earned(shop, "150.01", "1 day");
    assertThat(due(name).path("owes").isNull()).isTrue();
    assertThat(read(PAYOUTS + "?show=owes&q=" + name, finance).path("total").asInt()).isZero();
  }

  @Test
  void theSumOfAllShopsDoesNotFollowTheSearch() throws Exception {
    UUID shop = paidShop();
    UUID name = name(shop);
    earned(shop, "20");
    BigDecimal all = money(read(PAYOUTS, finance), "toPay");
    assertThat(all).isGreaterThanOrEqualTo(new BigDecimal("20"));
    assertThat(money(read(PAYOUTS + "?q=" + name, finance), "toPay")).isEqualByComparingTo(all);
    assertThat(money(read(PAYOUTS + "?show=owes&q=" + name, finance), "toPay"))
        .isEqualByComparingTo(all);
  }

  @Test
  void aHoldByAnAdminNeedsASecondPersonToEnd() throws Exception { // PAY-7
    UUID shop = paidShop();
    UUID order = earned(shop, "300");
    ready(hold(shop, order, admin));
    String hold =
        read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0).path("id").asText();
    String request =
        data(call("POST", PAYOUTS + "/holds/" + hold + "/release", WHY, finance.token()))
            .path("id")
            .asText();
    JsonNode open = read(PAYOUTS + "/shops/" + shop, finance).path("holds").get(0);
    assertThat(open.path("request").asText()).isEqualTo(request);
    assertThat(open.path("strict").asBoolean()).isTrue();
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("One order", "300.00");
    ready(approve(request, admin));
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("300.00");
  }

  @Test
  void newBankDetailsNeverPayTwice() throws Exception { // 12 AC-11
    UUID shop = paidShop();
    earned(shop, "400");
    String gone = prepare(shop, finance).path("paymentId").asText();
    ready(send(gone));
    earned(shop, "150");
    String waits = prepare(shop, finance).path("paymentId").asText();
    ready(record(shop, "998877665544", finance));
    // The one on its way stays, the one that had not left is withdrawn.
    assertThat(status(gone)).isEqualTo("sent");
    assertThat(status(waits)).isEqualTo("withdrawn");
    // Whoever is about to make the transfer reads that the account is an old one.
    JsonNode warned = onItsWay(shop);
    assertThat(warned.path("madeFor").asText()).isEqualTo("•••• 9012");
    assertThat(warned.path("state").asText()).isEqualTo("waiting");
    assertThat(warned.path("recordedAt").asText()).isNotBlank();
    ready(refuse(shop, newest(shop)));
    assertThat(onItsWay(shop).isNull()).isTrue();
    ready(record(shop, "998877665544", finance));
    confirm(shop);
    assertThat(onItsWay(shop).path("state").asText()).isEqualTo("confirmed");
    assertThat(
            read(PAYMENTS + "/" + gone, finance)
                .path("payment")
                .path("newBank")
                .path("madeFor")
                .asText())
        .isEqualTo("•••• 9012");
    JsonNode next = prepare(shop, finance);
    assertThat(next.path("total").asText()).isEqualTo("150.00");
    ready(send(next.path("paymentId").asText()));
    assertThat(onItsWay(shop, next.path("paymentId").asText()).isNull()).isTrue();
    assertThat(
            read(PAYMENTS + "/" + next.path("paymentId").asText(), finance)
                .path("account")
                .path("number")
                .asText())
        .isEqualTo("•••• 5544");
    assertThat(read(PAYMENTS + "/" + gone, finance).path("account").path("number").asText())
        .isEqualTo("•••• 9012");
    assertThat(
            read(PAYMENTS + "/" + next.path("paymentId").asText(), finance)
                .path("payment")
                .path("newBank")
                .isNull())
        .isTrue();
    // Before the money leaves, a young account is a warning.
    earned(shop, "30");
    assertThat(
            read(PAYMENTS + "/" + prepare(shop, finance).path("paymentId").asText(), finance)
                .path("warnings")
                .toString())
        .contains("New bank details were recorded for this pharmacy.");
  }

  private JsonNode onItsWay(UUID shop) {
    return onItsWay(shop, null);
  }

  /** What the list of payments says about newer bank details, for this or the only sent payment. */
  private JsonNode onItsWay(UUID shop, String payment) {
    for (JsonNode row : read(PAYMENTS + "?status=sent&pharmacyId=" + shop, finance).path("rows")) {
      if (payment == null || payment.equals(row.path("id").asText())) {
        return row.path("newBank");
      }
    }
    throw new AssertionError("no payment is on its way");
  }

  private Reply refuse(UUID shop, String change) {
    return call(
        "POST", PAYOUTS + "/shops/" + shop + "/bank/" + change + "/refuse", WHY, finance.token());
  }

  /** Finance called the shop. The answer is the request to the second person. */
  private String askToConfirm(UUID shop, String change) {
    return data(confirmation(shop, change)).path("id").asText();
  }

  private Reply confirmation(UUID shop, String change) {
    return call(
        "POST", PAYOUTS + "/shops/" + shop + "/bank/" + change + "/confirm", WHY, finance.token());
  }

  /** Whoever typed the number must not be the one who checks it. */
  @Test
  void whoRecordedTheBankDetailsCannotConfirmThem() throws Exception { // PAY-1, APR-6
    UUID shop = pharmacy(login("pharmacy").id());
    ready(record(shop, FULL, admin));
    JsonNode change = read(PAYOUTS + "/shops/" + shop, finance).path("bank").get(0);
    String request =
        data(call(
                "POST",
                PAYOUTS
                    + "/shops/"
                    + shop
                    + "/bank/"
                    + change.path("account").path("id").asText()
                    + "/confirm",
                WHY,
                finance.token()))
            .path("id")
            .asText();
    Login other = login("admin");
    JsonNode mine = read("/api/v1/admin/approvals/" + request, admin);
    assertThat(mine.path("held").path("why").asText())
        .startsWith("You recorded these bank details, so another admin must confirm them.");
    assertThat(mine.path("held").path("until").isNull()).isTrue();
    assertThat(refused(approve(request, admin))).startsWith("You recorded these bank details");
    JsonNode theirs = read("/api/v1/admin/approvals/" + request, other);
    assertThat(theirs.path("held").isNull()).isTrue();
    assertThat(theirs.path("sheet").path("facts").findValuesAsText("label"))
        .contains("Recorded by");
    ready(approve(request, other));
    earned(shop, "10");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("10.00");
  }

  /** The owner says "this is not my account" while an admin presses "Approve". */
  @Test
  void anApprovalBesideARefusalOfBankDetails() throws Exception { // APR-6, APR-7
    UUID shop = paidShop();
    earned(shop, "100");
    ready(record(shop, "998877665544", finance));
    String change = newest(shop);
    String request = askToConfirm(shop, change);
    List<Reply> replies = queued(shop, () -> refuse(shop, change), () -> approve(request, admin));
    ready(replies.get(0));
    assertThat(replies.get(1).status()).as("%s", replies.get(1).body()).isEqualTo(409);
    assertThat(bankState(change)).isEqualTo("refused");
    assertThat(goesTo(prepare(shop, finance))).isEqualTo("•••• 9012");

    // Finance reads that it is too late, and nobody is asked to confirm refused details.
    ready(record(shop, "998877665544", finance));
    String late = newest(shop);
    replies = queued(shop, () -> refuse(shop, late), () -> confirmation(shop, late));
    ready(replies.get(0));
    assertThat(refused(replies.get(1))).contains("not on hold any more");

    // The other way round the approval stands, and the refusal reads that it is too late.
    UUID other = paidShop();
    earned(other, "100");
    ready(record(other, "998877665544", finance));
    String kept = newest(other);
    String wanted = askToConfirm(other, kept);
    replies = queued(other, () -> approve(wanted, admin), () -> refuse(other, kept));
    ready(replies.get(0));
    assertThat(refused(replies.get(1))).contains("not on hold any more");
    assertThat(bankState(kept)).isEqualTo("confirmed");
    assertThat(goesTo(prepare(other, finance))).isEqualTo("•••• 5544");
  }

  @Test
  void anApprovalBesideNewerBankDetails() throws Exception { // PAY-1, APR-6
    UUID shop = paidShop();
    earned(shop, "100");
    ready(record(shop, "998877665544", finance));
    String change = newest(shop);
    String request = askToConfirm(shop, change);
    List<Reply> replies =
        queued(shop, () -> record(shop, "111122223333", finance), () -> approve(request, admin));
    ready(replies.get(0));
    assertThat(replies.get(1).status()).as("%s", replies.get(1).body()).isEqualTo(409);
    assertThat(bankState(change)).isEqualTo("replaced");
    assertThat(prepare(shop, finance).path("problem").asText())
        .isEqualTo("New bank details wait for confirmation.");
    // Without the newer ones, the shop is back at the account that was in use before both.
    ready(refuse(shop, newest(shop)));
    assertThat(goesTo(prepare(shop, finance))).isEqualTo("•••• 9012");
  }

  /** The same without any help: whoever is first, exactly one of the two counts. */
  @Test
  void bankDetailsAreNeverRefusedAndConfirmed() throws Exception { // APR-6, APR-7
    for (int round = 0; round < 10; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      ready(record(shop, "998877665544", finance));
      String change = newest(shop);
      String request = askToConfirm(shop, change);
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2,
              () -> turn.getAndIncrement() == 0 ? refuse(shop, change) : approve(request, admin));
      assertThat(count(replies, 200)).as("%s", replies).isEqualTo(1);
      assertThat(count(replies, 409)).as("%s", replies).isEqualTo(1);
      assertThat(goesTo(prepare(shop, finance)))
          .isEqualTo("confirmed".equals(bankState(change)) ? "•••• 5544" : "•••• 9012");
    }
  }

  private String newest(UUID shop) {
    return read(PAYOUTS + "/shops/" + shop, finance)
        .path("bank")
        .get(0)
        .path("account")
        .path("id")
        .asText();
  }

  private String bankState(String change) {
    return text("select state from pharmacy_bank_change where id = ?::uuid", change);
  }

  /** The account of a payment as the page shows it. */
  private String goesTo(JsonNode made) {
    return read(PAYMENTS + "/" + made.path("paymentId").asText(), finance)
        .path("account")
        .path("number")
        .asText();
  }

  @Test
  void aShopBelowZeroGetsNothingAndTheRestMovesOn() throws Exception { // 12 rule 5
    UUID shop = paidShop();
    UUID name = name(shop);
    UUID first = earned(shop, "200");
    paid(shop, "200", finance);
    correct(shop, first, null, "-200");
    JsonNode row = due(name);
    assertThat(row.path("toPay").asText()).isEqualTo("-200.00");
    assertThat(row.path("owesSince").asText()).isNotBlank();
    assertThat(read(PAYOUTS + "?show=owes&q=" + name, finance).path("total").asInt()).isEqualTo(1);
    assertThat(read(PAYOUTS + "?show=ready&q=" + name, finance).path("total").asInt()).isZero();
    assertThat(prepare(shop, finance).path("problem").asText())
        .contains("owes MedMate ₹200.00")
        .contains("New orders must cover it");
    earned(shop, "250");
    assertThat(due(name).path("owesSince").isNull()).isTrue();
    assertThat(read(PAYOUTS + "?show=owes&q=" + name, finance).path("total").asInt()).isZero();
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("50.00");
  }

  /** The seven days are over to the second. */
  @Test
  void anOrderWaitsForSevenDays() throws Exception { // 12 rule 4
    UUID shop = paidShop();
    UUID name = name(shop);
    earned(shop, "10", "6 days 23 hours 59 minutes");
    earned(shop, "20", "7 days 1 second");
    assertThat(due(name).path("waiting").asText()).isEqualTo("10.00");
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("20.00");
    JsonNode orders = read(PAYOUTS + "/orders?pharmacyId=" + shop, finance).path("rows");
    assertThat(orders.findValuesAsText("state")).containsExactly("waiting", "in_payment");
    assertThat(read(PAYOUTS + "/orders?status=paid&pharmacyId=" + shop, finance).path("rows"))
        .isEmpty();
  }

  @Test
  void whoFundsTheDiscountDecidesWhatTheShopGets() throws Exception { // 12 rules 7 and 8
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 20);
    assertThat(discounted(shop, product, coupon(null))).isEqualTo("35.00 10.00 30.00 10.00");
    assertThat(discounted(shop, product, coupon(shop))).isEqualTo("35.00 10.00 30.00 0.00");
  }

  /** The customer gets back what he paid. MedMate gets back its part of the discount too. */
  @Test
  void aReturnTakesBackThePartOfMedmateToo() throws Exception { // 12 rules 3 and 8
    // Goods 30, discount 10: of MedMate, half of each, of the shop.
    Map<String, String> left = Map.of("10", "15.00", "5", "12.50", "0", "10.00");
    for (Map.Entry<String, String> part : left.entrySet()) {
      Login owner = login("pharmacy");
      UUID shop = pharmacy(owner.id());
      String bill = delivered(shop, owner, "10", part.getKey());
      BigDecimal all = new BigDecimal(read(MINE, owner).path("due").asText());
      assertThat(all)
          .isEqualByComparingTo(new BigDecimal(part.getKey()).add(BigDecimal.valueOf(20)));
      ready(giveBack(bill, owner));
      assertThat(read(MINE, owner).path("due").asText()).isEqualTo(part.getValue());
      ready(giveBack(bill, owner));
      assertThat(read(MINE, owner).path("due").asText()).isEqualTo("0.00");
    }
  }

  @Test
  void aReturnTakesAtMostWhatIsLeftOfTheOrder() throws Exception { // 12 rule 3
    UUID shop = paidShop();
    UUID order = priced(shop, "100", "0", "0", "0");
    giveBack(shop, order, new BigDecimal("30"));
    giveBack(shop, order, new BigDecimal("80"));
    assertThat(worth(order)).isEqualByComparingTo("0");
    giveBack(shop, order, new BigDecimal("10"));
    assertThat(worth(order)).isEqualByComparingTo("0");
  }

  @Test
  void aReturnOfFreeGoodsChangesNothing() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    ready(giveBack(delivered(shop, owner, "30", "0"), owner));
    assertThat(read(MINE, owner).path("due").asText()).isEqualTo("0.00");
    assertThat(number("select count(*) from payout_correction where pharmacy_id = ?", shop))
        .isZero();
  }

  /** Whoever may lock a pharmacy may set a hold that only a second person ends. */
  @Test
  void aHoldByComplianceNeedsASecondPersonToEnd() throws Exception {
    UUID shop = paidShop();
    ready(hold(shop, null, platformStaff("finance", "compliance")));
    assertThat(
            read(PAYOUTS + "/shops/" + shop, finance)
                .path("holds")
                .get(0)
                .path("strict")
                .asBoolean())
        .isTrue();
  }

  // ---- corrections

  @Test
  void aCorrectionIsAnEntryOfItsOwn() throws Exception { // PAY-8, 03 AC-6
    UUID shop = paidShop();
    UUID order = earned(shop, "500");
    paid(shop, "500", finance);
    String request = data(ask(shop, order, null, "-120.50")).path("id").asText();
    assertThat(read(PAYOUTS + "/shops/" + shop + "/orders/" + order, finance).path("request"))
        .hasToString("\"" + request + "\"");
    assertThat(refused(ask(shop, order, null, "-1"))).contains("already waits");
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("−₹120.50", "\"before\":\"500.00\"", "\"after\":\"379.50\"");
    assertThat(approve(request, finance).status()).isEqualTo(403);
    ready(approve(request, admin));
    JsonNode detail = read(PAYOUTS + "/shops/" + shop + "/orders/" + order, finance);
    assertThat(detail.path("sum").path("amount").asText()).isEqualTo("379.50");
    assertThat(detail.path("order").path("later").asText()).isEqualTo("-120.50");
    String wrong = detail.path("entries").get(1).path("id").asText();

    // Not more than the entry, in one step or in many.
    assertThat(ask(shop, order, null, "-379.51").status()).isEqualTo(400);
    assertThat(ask(shop, order, null, "0").status()).isEqualTo(400);
    // A correction of the correction: only the other way, and at most all of it.
    assertThat(ask(shop, order, wrong, "-1").status()).isEqualTo(400);
    assertThat(ask(shop, order, wrong, "120.51").status()).isEqualTo(400);
    assertThat(ask(shop, order, UUID.randomUUID().toString(), "1").status()).isEqualTo(404);
    // Neither one of another order, nor a return.
    assertThat(ask(shop, earned(shop, "9", "1 day"), wrong, "1").status()).isEqualTo(404);
    UUID other = earned(shop, "9", "1 day");
    returned(shop, other, "2");
    String back = text("select id::text from payout_correction where payout_id = ?", other);
    assertThat(ask(shop, other, back, "1").status()).isEqualTo(404);
    correct(shop, order, wrong, "100.50");
    assertThat(ask(shop, order, wrong, "20.01").status()).isEqualTo(400);
    correct(shop, order, wrong, "20");
    assertThat(
            read(PAYOUTS + "/shops/" + shop + "/orders/" + order, finance)
                .path("sum")
                .path("amount")
                .asText())
        .isEqualTo("500.00");
    assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Nothing is due now.");
    correct(shop, order, null, "500");
    assertThat(ask(shop, order, null, "0.01").status()).isEqualTo(400);
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("500.00");
    assertThat(ask(shop, UUID.randomUUID(), null, "1").status()).isEqualTo(404);
  }

  @Test
  void aReturnBesideAnOpenCorrectionStopsIt() throws Exception { // 03 AC-4
    UUID shop = paidShop();
    UUID order = earned(shop, "500");
    String request = data(ask(shop, order, null, "-400")).path("id").asText();
    returned(shop, order, "200");
    assertThat(refused(approve(request, admin))).isEqualTo("This changed. Prepare it again.");
    // All of it came back, so there is nothing left to take.
    assertThat(ask(shop, order, null, "-400").status()).isEqualTo(400);
  }

  /** Two corrections that cancel out leave the worth as it was, but not what can be taken back. */
  @Test
  void aCorrectionIsCheckedAgainWhenItIsApproved() throws Exception { // PAY-8
    UUID shop = paidShop();
    UUID order = earned(shop, "500");
    correct(shop, order, null, "-100");
    String wrong = orderPage(shop, order).path("entries").get(1).path("id").asText();
    String request = data(ask(shop, order, wrong, "100")).path("id").asText();
    for (String amount : List.of("60", "-60")) {
      byHand(
          "insert into payout_correction (id, pharmacy_id, payout_id, corrects_id, kind, amount,"
              + " reason_code, created_by, created_at, approval_id) select ?, pharmacy_id,"
              + " payout_id, case when ?::numeric > 0 then id end, kind, ?::numeric, reason_code,"
              + " created_by, now(), approval_id from payout_correction where id = ?",
          UUID.randomUUID(),
          amount,
          amount,
          UUID.fromString(wrong));
    }
    assertThat(refused(approve(request, admin))).contains("at most what is left");
    assertThat(worth(order)).isEqualByComparingTo("400");
  }

  /** The goods come back at the counter while finance or an admin works on a correction. */
  @Test
  void aReturnBesideACorrection() throws Exception { // PAY-8, 03 AC-4
    UUID shop = paidShop();
    UUID first = priced(shop, "100", "0", "0", "0");
    List<Reply> replies =
        queued(shop, () -> returnedNow(shop, first, "60"), () -> ask(shop, first, null, "-60"));
    assertThat(replies.get(1).status()).as("%s", replies.get(1).body()).isEqualTo(400);

    UUID second = priced(shop, "100", "0", "0", "0");
    String request = data(ask(shop, second, null, "-60")).path("id").asText();
    replies = queued(shop, () -> returnedNow(shop, second, "60"), () -> approve(request, admin));
    assertThat(refused(replies.get(1))).isEqualTo("This changed. Prepare it again.");
    assertThat(worth(second)).isEqualByComparingTo("40");
  }

  private Reply returnedNow(UUID shop, UUID order, String amount) {
    giveBack(shop, order, new BigDecimal(amount));
    return new Reply(200, null);
  }

  // ---- bank details

  @Test
  void bankDetailsNeedAProofACallAndASecondPerson() throws Exception { // PAY-1, APR-6, APR-7
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String phone = text("select phone from account where id = ?", owner.id());
    String bank = PAYOUTS + "/shops/" + shop + "/bank/";
    assertThat(record(shop, "12", finance).status()).isEqualTo(400);
    assertThat(bankForm(shop, "bank", FULL, null, finance).status()).isEqualTo(400);
    assertThat(bankForm(shop, "bank", FULL, "no file", finance).status()).isEqualTo(400);
    assertThat(record(UUID.randomUUID(), FULL, finance).status()).isEqualTo(404);
    assertThat(record(shop, FULL, platformStaff("compliance")).status()).isEqualTo(403);
    ready(record(shop, FULL, finance));
    JsonNode page = read(PAYOUTS + "/shops/" + shop, platformStaff("compliance"));
    JsonNode change = page.path("bank").get(0);
    String id = change.path("account").path("id").asText();
    assertThat(change.path("phone").asText()).isEqualTo(phone);
    assertThat(change.path("account").path("number").asText()).isEqualTo("•••• 9012");
    assertThat(change.path("before").isNull()).isTrue();

    // A thief changes the phone and then the details again: finance still calls the first number.
    jdbc.update("update account set phone = ? where id = ?", "+91" + phone(), owner.id());
    ready(record(shop, "998877665544", finance));
    change = read(PAYOUTS + "/shops/" + shop, finance).path("bank").get(0);
    assertThat(change.path("phone").asText()).isEqualTo(phone);
    assertThat(refused(call("POST", bank + id + "/confirm", WHY, finance.token())))
        .contains("not on hold any more");
    id = change.path("account").path("id").asText();
    ready(call("POST", bank + id + "/refuse", WHY, finance.token()));
    assertThat(refused(call("POST", bank + id + "/refuse", WHY, finance.token())))
        .contains("not on hold any more");

    ready(record(shop, FULL, finance));
    String request = confirm(shop);
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("•••• 9012", "HDFC0001234", "first bank details")
        .doesNotContain(FULL);
    assertThat(refused(record(shop, FULL, finance))).contains("in use already");
    // An open request ends when the details are replaced.
    ready(record(shop, "998877665544", finance));
    change = read(PAYOUTS + "/shops/" + shop, finance).path("bank").get(0);
    String late =
        data(call(
                "POST",
                bank + change.path("account").path("id").asText() + "/confirm",
                WHY,
                finance.token()))
            .path("id")
            .asText();
    ready(record(shop, "554433221100", finance));
    assertThat(refused(approve(late, admin))).contains("closed: failed");

    // The number and the proof: on request, and in the log of sensitive views.
    change = read(PAYOUTS + "/shops/" + shop, finance).path("bank").get(0);
    id = change.path("account").path("id").asText();
    assertThat(call("POST", bank + id + "/number", Map.of(), finance.token()).status())
        .isEqualTo(400);
    assertThat(
            data(call("POST", bank + id + "/number", WHY, finance.token())).path("value").asText())
        .isEqualTo("554433221100");
    assertThat(raw(bank + id + "/proof", finance.token())).isEqualTo(200);
    assertThat(raw(bank + id + "/proof", platformStaff("support").token())).isEqualTo(403);
    assertThat(raw(bank + UUID.randomUUID() + "/proof", finance.token())).isEqualTo(404);
    assertThat(
            jdbc.queryForList(
                "select detail from health_access_log where record_id = ? and not refused",
                String.class,
                shop.toString()))
        .contains("accountNumber", "bank-proof");
    // The proof is gone from the store: the page says so.
    jdbc.update("update pharmacy_bank_change set proof_key = 'gone' where id = ?::uuid", id);
    assertThat(raw(bank + id + "/proof", finance.token())).isEqualTo(404);

    // The full numbers are in no log, no message and not readable in the database.
    for (String full : List.of(FULL, "998877665544", "554433221100")) {
      for (String table :
          List.of(
              "staff_audit",
              "approval_request",
              "pharmacy_notification",
              "send_log",
              "pharmacy_bank_change")) {
        assertThat(
                number(
                    "select count(*) from " + table + " t where t::text like ? and t::text like ?",
                    "%" + full + "%",
                    "%" + shop + "%"))
            .as(table)
            .isZero();
      }
    }
    // The owner hears about each change.
    assertThat(
            jdbc.queryForList(
                "select title from pharmacy_notification where pharmacy_id = ?"
                    + " and type = 'payout_bank' order by created_at",
                String.class,
                shop))
        .hasSizeGreaterThanOrEqualTo(6);
    JsonNode mine = read(MINE, owner).path("bank");
    assertThat(mine.path("state").asText()).isEqualTo("waiting");
    assertThat(mine.path("changing").asBoolean()).isTrue();
    assertThat(mine.path("account").path("number").asText()).isEqualTo("•••• 9012");
    assertThat(read(MINE, owner).toString()).doesNotContain(FULL);
  }

  @Test
  void aShopCanBePaidToAUpiId() throws Exception { // PAY-1
    UUID shop = pharmacy(login("pharmacy").id());
    ready(record(shop, "upi", "launch.shop@okaxis", finance));
    String request = confirm(shop);
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("@okaxis")
        .doesNotContain("launch.shop@okaxis");
    String id =
        read(PAYOUTS + "/shops/" + shop, finance)
            .path("bank")
            .get(0)
            .path("account")
            .path("id")
            .asText();
    assertThat(
            data(call(
                    "POST",
                    PAYOUTS + "/shops/" + shop + "/bank/" + id + "/number",
                    WHY,
                    finance.token()))
                .path("value")
                .asText())
        .isEqualTo("launch.shop@okaxis");
    // Above the limit of one person, so an admin reads where the money goes.
    earned(shop, "60000");
    String large = prepare(shop, finance).path("approval").path("id").asText();
    assertThat(read("/api/v1/admin/approvals/" + large, admin).path("sheet").toString())
        .contains("UPI id", "@okaxis")
        .doesNotContain("launch.shop@okaxis");
  }

  /** What an admin and finance read before they ask. */
  @Test
  void whatPaysNobodyAlwaysNeedsASecondPerson() throws Exception {
    for (String type :
        List.of("payout.failed", "payout.release", "payout.correct", "pharmacy.bank")) {
      assertThat(read("/api/v1/admin/approvals/why?type=" + type, finance).path("reason").asText())
          .as(type)
          .isEqualTo("always");
    }
  }

  // ---- what people read

  @Test
  void theShopAndFinanceReadTheSameStatement() throws Exception { // 12 rule 9 and the statement
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    bank(shop);
    UUID old = earned(shop, "800", "40 days");
    earned(shop, "300.50");
    correct(shop, old, null, "-50.25");
    paid(shop, "1050.25", finance);
    returned(shop, old, "20");
    String days = "?from=" + day(20) + "&to=" + day(0);
    String path = PAYOUTS + "/shops/" + shop + "/statement";
    JsonNode staff = read(path + days, finance);
    assertThat(staff.path("opening").asText()).isEqualTo("800.00");
    assertThat(staff.path("closing").asText()).isEqualTo("-20.00");
    assertThat(staff.path("movements").findValuesAsText("kind"))
        .containsExactly("order", "manual", "payment", "return");
    assertThat(staff.path("movements").findValuesAsText("balance"))
        .containsExactly("1100.50", "1050.25", "0.00", "-20.00");
    assertThat(staff.path("taxes").findValuesAsText("amount"))
        .containsExactly("null", "null", "null");

    ObjectNode mine = (ObjectNode) read(MINE + "/statement" + days, owner);
    // The same numbers. The reason of a correction is for staff.
    assertThat(staff.toString()).contains("\"reason\":\"Other\"");
    assertThat(mine.toString()).doesNotContain("\"reason\":\"Other\"");
    mine.path("movements").forEach(row -> ((ObjectNode) row).remove("reason"));
    staff.path("movements").forEach(row -> ((ObjectNode) row).remove("reason"));
    assertThat(mine).isEqualTo(staff);
    assertThat(read(MINE, owner).path("due").asText()).isEqualTo("-20.00");
    assertThat(read(PAYOUTS + "/shops/" + shop, finance).path("balance").asText())
        .isEqualTo("-20.00");

    String delivered = india("select delivered_at from pharmacy_payout where id = ?", old);
    assertThat(file(path + "/export?from=" + day(45), finance))
        .contains("\n" + delivered + ",Order delivered,");
    String file = file(path + "/export" + days, finance);
    assertThat(file(MINE + "/statement/export" + days, owner)).isEqualTo(file);
    assertThat(file)
        .contains("Opening balance", "Order delivered", "Goods returned", "Paid to you")
        .contains("Closing balance", "GST TCS")
        .doesNotContain("Other");
    // Another shop reads nothing of it, and a wrong period is said.
    for (String wrong : List.of("%2B999999999-12-31", "1999-12-31", "-999999999-01-01")) {
      for (String list : List.of(PAYOUTS + "/orders", PAYMENTS, path)) {
        Reply reply = call("GET", list + "?to=" + wrong, null, finance.token());
        assertThat(reply.status()).as(list + wrong).isEqualTo(400);
        assertThat(reply.body().path("message").asText()).startsWith("Enter a date from 2000");
      }
      for (String list : List.of(MINE, MINE + "/statement")) {
        assertThat(call("GET", list + "?from=" + wrong, null, owner.token()).status())
            .as(list + wrong)
            .isEqualTo(400);
      }
    }
    assertThat(call("GET", path, null, owner.token()).status()).isEqualTo(403);
    assertThat(call("GET", path + "?from=2026-02-01&to=2026-01-01", null, finance.token()).status())
        .isEqualTo(400);
    assertThat(
            call(
                    "GET",
                    PAYOUTS + "/shops/" + UUID.randomUUID() + "/statement",
                    null,
                    finance.token())
                .status())
        .isEqualTo(404);
  }

  @Test
  void aStatementThatIsTooLongIsRefused() throws Exception {
    UUID shop = paidShop();
    UUID order = earned(shop, "100");
    jdbc.update(
        "insert into payout_correction (id, pharmacy_id, payout_id, kind, amount, returned,"
            + " created_at) select gen_random_uuid(), ?, ?, 'return', -0.01, 0.01, now()"
            + " from generate_series(1, 5000)",
        shop,
        order);
    Reply reply = call("GET", PAYOUTS + "/shops/" + shop + "/statement", null, finance.token());
    assertThat(reply.status()).isEqualTo(400);
    assertThat(reply.body().path("message").asText()).contains("Choose fewer days");
  }

  /** What V57 made of orders from before it: nobody knows their account. */
  @Test
  void paymentsFromBeforeCanBeReadAndClosed() throws Exception {
    UUID shop = paidShop();
    UUID order = earned(shop, "300");
    UUID request = oldRequest(shop, order);
    String payment = imported(shop, order, "sent", request);
    JsonNode detail = read(PAYMENTS + "/" + payment, finance);
    assertThat(detail.path("account").isNull()).isTrue();
    assertThat(detail.path("warnings").toString()).contains("Its account is not known here.");
    assertThat(detail.path("history").toString())
        .contains("Carried over from before payments were stored");
    assertThat(detail.path("history").findValuesAsText("by")).contains("Launch");
    // The request still shows its order. One that no longer exists is left out.
    JsonNode sheet = read("/api/v1/admin/approvals/" + request, admin).path("sheet");
    assertThat(sheet.path("items").findValuesAsText("amount")).containsExactly("300.00");
    ready(pay(payment, "300", "UTR " + payment, finance));
    assertThat(status(payment)).isEqualTo("paid");

    // Paid long ago, without a reference. The bank sends it back now.
    String old = imported(shop, earned(shop, "40"), "paid", null);
    Map<String, String> failed = Map.of("reasonCode", "transfer_failed", "note", "");
    String late = data(post(old + "/failed", failed, finance)).path("id").asText();
    JsonNode asked = read("/api/v1/admin/approvals/" + late, admin);
    assertThat(asked.path("sheet").toString()).contains("40.00").doesNotContain("Reference");
    assertThat(asked.path("request").path("reason").asText()).isEqualTo("The transfer failed");
    ready(approve(late, admin));
    assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("40.00");
  }

  @Test
  void theFilesListWhatThePagesList() throws Exception {
    UUID shop = paidShop();
    earned(shop, "77.70");
    String payment = paid(shop, "77.70", finance);
    UUID order = earned(shop, "5");
    assertThat(file(PAYOUTS + "/export?pharmacyId=" + shop, finance).lines())
        .hasSize(3)
        .anySatisfy(line -> assertThat(line).startsWith("Paid,").contains("77.70", payment, "UTR "))
        .anySatisfy(
            line ->
                assertThat(line)
                    .startsWith("Can be paid,")
                    .contains(
                        ",Confirmed,"
                            + india("select delivered_at from pharmacy_payout where id = ?", order)
                            + ",5.00,"));
    String reference = text("select reference from pharmacy_payment where id = ?::uuid", payment);
    String found = "?reference=" + reference.substring(4) + "&status=paid&pharmacyId=" + shop;
    assertThat(file(PAYMENTS + "/export" + found, finance).lines())
        .hasSize(2)
        .anySatisfy(
            line ->
                assertThat(line)
                    .contains(payment, "77.70", "Launch")
                    .endsWith(
                        ","
                            + india(
                                "select paid_at from pharmacy_payment where id = ?::uuid",
                                payment)));
    assertThat(read(PAYMENTS + found, finance).path("rows").get(0).path("preparedBy").asText())
        .isEqualTo("Launch");
    assertThat(read(PAYMENTS + "?reference=%25", finance).path("total").asInt()).isZero();
    assertThat(read(PAYMENTS + "?reference=&pharmacyId=" + shop, finance).path("total").asInt())
        .isEqualTo(1);
  }

  /** Somebody could make transfers from this file, so it has only what can be paid or waits. */
  @Test
  void dueLeavesOutWhatIsInAPaymentOrOnHold() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    bank(shop);
    earned(shop, "11");
    ready(send(prepare(shop, finance).path("paymentId").asText()));
    earned(shop, "12");
    prepare(shop, finance);
    ready(hold(shop, earned(shop, "13"), finance));
    earned(shop, "14", "1 day");
    earned(shop, "15");
    String of = "?pharmacyId=" + shop + "&status=";
    assertThat(states(PAYOUTS + "/orders" + of + "due"))
        .containsExactlyInAnyOrder("waiting", "due");
    assertThat(states(PAYOUTS + "/orders" + of + "unpaid"))
        .containsExactlyInAnyOrder("waiting", "due", "held", "in_payment", "in_payment");
    assertThat(file(PAYOUTS + "/export" + of + "due", finance).lines())
        .hasSize(3)
        .allSatisfy(
            line ->
                assertThat(line).matches("(state|Can be paid|Waits 7 days after the delivery),.*"));
    assertThat(toPay(of + "due")).isEqualByComparingTo(due(name(shop)).path("toPay").asText());
    // The first release of the console asks for everything that is not paid with this word.
    JsonNode mine = read(MINE + "?status=due", owner).path("payouts");
    assertThat(mine.findValuesAsText("state"))
        .containsExactlyInAnyOrder("waiting", "due", "held", "in_payment", "in_payment");
  }

  /** The next payment contains them, so somebody who transfers by this file needs them too. */
  @Test
  void theFileHasWhatCameAfterThePayment() throws Exception { // 12 rule 3, PAY-8
    UUID shop = paidShop();
    UUID name = name(shop);
    UUID first = earned(shop, "100");
    paid(shop, "100", finance);
    returned(shop, first, "30");
    correct(shop, first, null, "5");
    earned(shop, "50");
    earned(shop, "20", "1 day");
    ready(hold(shop, earned(shop, "10"), finance));
    assertThat(due(name).path("toPay").asText()).isEqualTo("25.00");
    String of = "?pharmacyId=" + shop + "&status=";
    for (String status : List.of("due", "unpaid", "")) {
      assertThat(toPay(of + status)).as(status).isEqualByComparingTo("25");
    }
    assertThat(file(PAYOUTS + "/export" + of + "due", finance).lines())
        .hasSize(5)
        .anySatisfy(line -> assertThat(line).startsWith("Can be paid,-30.00,Later return," + first))
        .anySatisfy(
            line -> assertThat(line).startsWith("Can be paid,5.00,Later correction," + first))
        .anySatisfy(line -> assertThat(line).startsWith("Can be paid,50.00,Order,"))
        .anySatisfy(line -> assertThat(line).startsWith("Waits 7 days after the delivery,0.00,"));
    // What is paid is paid. The return is not a part of it.
    assertThat(file(PAYOUTS + "/export" + of + "paid", finance).lines())
        .hasSize(2)
        .last()
        .asString()
        .startsWith("Paid,0.00,Order," + first);
    assertThat(prepare(shop, "25.00").path("total").asText()).isEqualTo("25.00");
    assertThat(toPay(of + "due")).isZero();

    UUID held = paidShop();
    UUID old = earned(held, "100");
    paid(held, "100", finance);
    returned(held, old, "30");
    ready(hold(held, null, finance));
    assertThat(file(PAYOUTS + "/export?status=due&pharmacyId=" + held, finance).lines()).hasSize(1);
    assertThat(file(PAYOUTS + "/export?status=unpaid&pharmacyId=" + held, finance).lines())
        .hasSize(2)
        .last()
        .asString()
        .startsWith("On hold,0.00,Later return,");
  }

  /** Somebody could transfer the amounts of a file, so a shop that cannot be paid has none. */
  @Test
  void theFileOfAllShopsHasTheSumOfThePage() throws Exception { // 12 rule 5, AC-5
    // Other tests leave shops behind, so each amount is compared with the one before.
    BigDecimal page = allToPay();
    BigDecimal sum = toPay("?status=due");
    assertThat(sum).isEqualByComparingTo(page);
    UUID ready = paidShop();
    earned(ready, "93");
    UUID owes = paidShop();
    UUID old = earned(owes, "100");
    paid(owes, "100", finance);
    returned(owes, old, "90");
    earned(owes, "50");
    UUID missing = pharmacy(login("pharmacy").id());
    earned(missing, "11");
    UUID changing = paidShop();
    earned(changing, "12");
    ready(record(changing, "998877665544", finance));
    assertThat(allToPay().subtract(page)).isEqualByComparingTo("93");
    assertThat(toPay("?status=due").subtract(sum)).isEqualByComparingTo("93");
    assertThat(line(ready)).startsWith("Can be paid,93.00,");
    assertThat(line(missing)).startsWith("Bank details missing,0.00,");
    assertThat(line(changing)).startsWith("Bank details wait for confirmation,0.00,");
    assertThat(file(PAYOUTS + "/export?status=due&pharmacyId=" + owes, finance).lines().skip(1))
        .hasSize(2)
        .allSatisfy(line -> assertThat(line).startsWith("Covers what the pharmacy owes,0.00,"));
  }

  private BigDecimal allToPay() {
    return new BigDecimal(read(PAYOUTS, finance).path("toPay").asText());
  }

  /** The only line of a shop in the file of what can be paid or waits. */
  private String line(UUID shop) throws Exception {
    List<String> lines =
        file(PAYOUTS + "/export?status=due", finance)
            .lines()
            .filter(line -> line.contains(shop.toString()))
            .toList();
    assertThat(lines).hasSize(1);
    return lines.get(0);
  }

  /** The sum of the column that says what can be transferred now. */
  private BigDecimal toPay(String filter) throws Exception {
    List<String> lines = file(PAYOUTS + "/export" + filter, finance).lines().toList();
    assertThat(lines.get(0)).startsWith("state,to_pay_now,line,");
    return lines.stream()
        .skip(1)
        .map(line -> new BigDecimal(line.split(",")[1]))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** A file that ends early would hide money, so there is none. */
  @Test
  void aFileThatIsTooLongIsRefused() throws Exception {
    UUID shop = paidShop();
    UUID order = earned(shop, "600");
    UUID payment = UUID.fromString(paid(shop, "600", finance));
    try {
      byHand(
          "insert into payout_correction (id, pharmacy_id, payout_id, kind, amount, returned,"
              + " created_at) select gen_random_uuid(), ?, ?, 'return', -0.01, 0.01, now()"
              + " from generate_series(1, 50000)",
          shop,
          order);
      byHand(
          "insert into pharmacy_payment (id, pharmacy_id, status, total, imported, prepared_by,"
              + " prepared_at, second_person, sent_at) select gen_random_uuid(), pharmacy_id,"
              + " 'sent', 0.01, true, prepared_by, now(), false, now() from pharmacy_payment,"
              + " generate_series(1, 50000) where id = ?",
          payment);
      for (String path : List.of("/export", "/payments/export")) {
        Reply reply = call("GET", PAYOUTS + path + "?pharmacyId=" + shop, null, finance.token());
        assertThat(reply.status()).as(path).isEqualTo(400);
        assertThat(reply.body().path("message").asText())
            .as(path)
            .contains("more than 50,000 lines", "fewer days");
      }
      // Exactly the limit is a whole file.
      assertThat(file(PAYMENTS + "/export?status=sent&pharmacyId=" + shop, finance).lines())
          .hasSize(50_001);
    } finally {
      // The other tests would have to read through all of it.
      byHand("delete from payout_correction where payout_id = ?", order);
      byHand("delete from pharmacy_payment where pharmacy_id = ? and id <> ?", shop, payment);
    }
  }

  private List<String> states(String path) {
    return read(path, finance).path("rows").findValuesAsText("state");
  }

  @Test
  void theShopReadsItsDiscountAsAPartOfItsOwn() throws Exception { // 12, the pharmacy reads
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    priced(shop, "500", "50", "20", "10");
    JsonNode row = read(MINE, owner).path("payouts").get(0);
    assertThat(row.path("goods").asText()).isEqualTo("500.00");
    assertThat(row.path("discount").asText()).isEqualTo("30.00");
    assertThat(row.path("medmateDiscount").asText()).isEqualTo("20.00");
    // The console of the first release reads this one as before.
    assertThat(row.path("gross").asText()).isEqualTo("470.00");
    assertThat(row.path("commission").asText()).isEqualTo("47.00");
    assertThat(row.path("net").asText()).isEqualTo("423.00");
  }

  // ---- the database

  @Test
  void theDatabaseKeepsEveryAmount() throws Exception { // decision: never edited or deleted
    UUID shop = paidShop();
    UUID order = earned(shop, "100");
    String payment = paid(shop, "100", finance);
    earned(shop, "50");
    String open = prepare(shop, finance).path("paymentId").asText();
    String of = " where id = '" + payment + "'";
    Map<String, String> wrong = new HashMap<>();
    wrong.put("update pharmacy_payout set net = 99 where id = '" + order + "'", "never changes");
    wrong.put("delete from pharmacy_payout where id = '" + order + "'", "never changes");
    wrong.put(
        "update pharmacy_payout set payment_id = null where id = '" + order + "'", "cannot move");
    wrong.put("update pharmacy_payment set total = 99" + of, "facts of a payment");
    wrong.put("update pharmacy_payment set reference = 'X'" + of, "facts of a payment");
    wrong.put("update pharmacy_payment set status = 'sent'" + of, "cannot go from paid to sent");
    wrong.put("delete from pharmacy_payment" + of, "never deleted");
    wrong.put(
        "delete from pharmacy_payment_item where payment_id = '" + payment + "'",
        "can only be added");
    wrong.put(
        "update pharmacy_payment_item set amount = 99 where payment_id = '" + payment + "'",
        "can only be added");
    wrong.put("delete from used_reference", "can only be added");
    wrong.put(
        "update pharmacy_payment set status = 'withdrawn', withdrawn_at = now() where id = '"
            + open
            + "'",
        "does not match its entries");
    wrong.put(
        "insert into pharmacy_payment (id, pharmacy_id, status, total, imported, prepared_at)"
            + " values (gen_random_uuid(), '"
            + shop
            + "', 'prepared', 5, true, now())",
        "does not match its entries");
    wrong.forEach(
        (sql, message) ->
            assertThatThrownBy(() -> jdbc.update(sql))
                .as(sql)
                .rootCause()
                .hasMessageContaining(message));
    assertThat(status(payment)).isEqualTo("paid");
  }

  // ---- at the same moment

  @Test
  void twoPeoplePrepareTheSameShop() throws Exception { // PAY-2
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      earned(shop, "200");
      List<Reply> replies =
          together(
              6, () -> call("POST", PAYMENTS, Map.of("pharmacyIds", List.of(shop)), admin.token()));
      assertThat(count(replies, 200)).isEqualTo(6);
      assertThat(replies.stream().filter(reply -> made(reply).path("problem").isNull())).hasSize(1);
      assertThat(number("select count(*) from pharmacy_payment where pharmacy_id = ?", shop))
          .isEqualTo(1);
    }
  }

  @Test
  void aReturnBesideAPreparation() throws Exception { // 12 AC-2
    for (int round = 0; round < 8; round++) {
      Login owner = login("pharmacy");
      UUID shop = pharmacy(owner.id());
      bank(shop);
      String bill = delivered(shop, owner);
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2,
              () ->
                  turn.getAndIncrement() == 0
                      ? giveBack(bill, owner)
                      : call(
                          "POST", PAYMENTS, Map.of("pharmacyIds", List.of(shop)), finance.token()));
      assertThat(count(replies, 200) + count(replies, 201)).isEqualTo(2);
      String total = text("select total::text from pharmacy_payment where pharmacy_id = ?", shop);
      assertThat(total).isIn("30.00", "15.00");
      // Paid or not yet, the shop gets 15 in the end.
      assertThat(read(MINE, owner).path("due").asText()).isEqualTo("15.00");
    }
  }

  @Test
  void newBankDetailsBesideAPreparation() throws Exception { // 12 failure cases
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      AtomicInteger turn = new AtomicInteger();
      together(
          2,
          () ->
              turn.getAndIncrement() == 0
                  ? record(shop, "998877665544", finance)
                  : call("POST", PAYMENTS, Map.of("pharmacyIds", List.of(shop)), admin.token()));
      // Either it was never made, or it was withdrawn. Nothing can go to the old account.
      assertThat(
              number(
                  "select count(*) from pharmacy_payment where pharmacy_id = ?"
                      + " and status <> 'withdrawn'",
                  shop))
          .isZero();
      assertThat(
              number(
                  "select count(*) from pharmacy_payout where pharmacy_id = ? and payment_id is null",
                  shop))
          .isEqualTo(1);
    }
  }

  @Test
  void aWithdrawalBesideSent() throws Exception { // PAY-12
    for (int round = 0; round < 10; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      String payment = prepare(shop, finance).path("paymentId").asText();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              4,
              () ->
                  turn.getAndIncrement() % 2 == 0
                      ? send(payment)
                      : post(payment + "/withdraw", WHY, finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(3);
      boolean sent = "sent".equals(status(payment));
      assertThat(prepare(shop, finance).path("paymentId").isNull()).isEqualTo(sent);
    }
  }

  @Test
  void anApprovalBesideAWithdrawal() throws Exception { // PAY-3
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      earned(shop, "9000");
      JsonNode made = prepare(shop, finance);
      String payment = made.path("paymentId").asText();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2,
              () ->
                  turn.getAndIncrement() == 0
                      ? approve(made.path("approval").path("id").asText(), admin)
                      : post(payment + "/withdraw", WHY, finance));
      // The withdrawal always works: an approved payment has not left either.
      assertThat(status(payment)).isEqualTo("withdrawn");
      assertThat(count(replies, 500)).isZero();
      assertThat(prepare(shop, finance).path("total").asText()).isEqualTo("9000.00");
    }
  }

  @Test
  void paidTwiceAtTheSameMoment() throws Exception { // PAY-4
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      String payment = prepare(shop, finance).path("paymentId").asText();
      ready(send(payment));
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              4, () -> pay(payment, "100", "UTR " + turn.getAndIncrement() + payment, finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(3);
      assertThat(number("select count(*) from used_reference where used_id = ?::uuid", payment))
          .isEqualTo(1);
      assertThat(read(PAYOUTS + "/shops/" + shop, finance).path("balance").asText())
          .isEqualTo("0.00");
    }
  }

  @Test
  void oneReferenceForTwoShopsAtTheSameMoment() throws Exception { // 12 AC-4
    for (int round = 0; round < 8; round++) {
      List<String> payments = new ArrayList<>();
      for (int at = 0; at < 2; at++) {
        UUID shop = paidShop();
        earned(shop, "100");
        payments.add(prepare(shop, finance).path("paymentId").asText());
        ready(send(payments.get(at)));
      }
      String reference = "UTR " + UUID.randomUUID();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(2, () -> pay(payments.get(turn.getAndIncrement()), "100", reference, finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(1);
    }
  }

  @Test
  void failedBesideANewPayment() throws Exception { // PAY-5
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      earned(shop, "100");
      String payment = prepare(shop, finance).path("paymentId").asText();
      ready(send(payment));
      AtomicInteger turn = new AtomicInteger();
      together(
          4,
          () ->
              switch (turn.getAndIncrement()) {
                case 0 -> post(payment + "/failed", CODE, finance);
                case 1 -> pay(payment, "100", "UTR " + payment, finance);
                default ->
                    call("POST", PAYMENTS, Map.of("pharmacyIds", List.of(shop)), admin.token());
              });
      // The order is in one living payment, or in none.
      int living =
          number(
              "select count(*) from pharmacy_payment where pharmacy_id = ?"
                  + " and status not in ('failed', 'withdrawn')",
              shop);
      assertThat(living).isLessThanOrEqualTo(1);
      if ("paid".equals(status(payment))) {
        assertThat(living).isEqualTo(1);
      }
    }
  }

  @Test
  void aHoldBesideSent() throws Exception { // PAY-6
    for (int round = 0; round < 8; round++) {
      UUID shop = paidShop();
      UUID order = earned(shop, "100");
      String payment = prepare(shop, finance).path("paymentId").asText();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2, () -> turn.getAndIncrement() == 0 ? send(payment) : hold(shop, order, finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(1);
      assertThat(status(payment)).isIn("sent", "withdrawn");
    }
  }

  // ---- nothing is paid twice and nothing is lost

  /**
   * Random orders, corrections, returns, holds with their release, payments, failures and
   * withdrawals. After each step all sums agree, and nothing on hold is in a payment that can
   * leave.
   */
  @Test
  void noPaisaIsPaidTwiceOrLost() throws Exception { // 12 AC-9
    long seed = System.nanoTime();
    Random random = new Random(seed);
    List<UUID> shops = List.of(paidShop(), paidShop());
    Map<UUID, BigDecimal> earned = new HashMap<>();
    Map<UUID, BigDecimal> transferred = new HashMap<>();
    Map<String, Integer> done = new HashMap<>();
    List<UUID> orders = new ArrayList<>();
    for (int step = 0; step < 200; step++) {
      UUID shop = shops.get(random.nextInt(2));
      String amount = BigDecimal.valueOf(random.nextInt(1, 90_000), 2).toPlainString();
      UUID order = orders.isEmpty() ? null : orders.get(random.nextInt(orders.size()));
      // An order, unless there is one to work with.
      int turn = order == null ? 0 : random.nextInt(12);
      if (turn > 2 && turn < 6) {
        shop = shopOf(order);
      }
      switch (turn) {
        case 0, 1, 2 -> {
          String percent = List.of("0", "3.33", "12.5").get(random.nextInt(3));
          UUID next = priced(shop, amount, "0", "0", percent);
          orders.add(next);
          earned.merge(shop, net(next), BigDecimal::add);
        }
        case 3 -> {
          BigDecimal before = worth(order);
          Reply asked = ask(shop, order, null, random.nextBoolean() ? amount : "-" + amount);
          if (asked.status() == 200) {
            ready(approve(data(asked).path("id").asText(), admin));
            done.merge("correction", 1, Integer::sum);
          }
          earned.merge(shop, worth(order).subtract(before), BigDecimal::add);
        }
        case 4 -> {
          // The same call as a return at the counter. It takes at most what is left of the goods.
          BigDecimal before = worth(order);
          giveBack(shop, order, new BigDecimal(amount));
          BigDecimal less = worth(order).subtract(before);
          earned.merge(shop, less, BigDecimal::add);
          done.merge("return", less.signum() < 0 ? 1 : 0, Integer::sum);
        }
        case 5 -> {
          Reply held =
              hold(
                  shop,
                  random.nextInt(3) == 0 ? null : order,
                  random.nextBoolean() ? finance : admin);
          done.merge("hold", held.status() == 200 ? 1 : 0, Integer::sum);
        }
        case 6, 7 -> {
          List<String> open =
              jdbc.queryForList(
                  "select id::text from payout_hold where pharmacy_id = ? and released_at is null",
                  String.class,
                  shop);
          if (!open.isEmpty()) {
            release(open.get(random.nextInt(open.size())));
            done.merge("release", 1, Integer::sum);
          }
        }
        case 8, 9 -> {
          JsonNode made = prepare(shop, finance);
          if (!made.path("approval").isNull()) {
            ready(approve(made.path("approval").path("id").asText(), admin));
          }
          done.merge("prepare", made.path("paymentId").isNull() ? 0 : 1, Integer::sum);
        }
        default -> {
          for (JsonNode live : read(PAYOUTS + "/shops/" + shop, finance).path("live")) {
            String id = live.path("id").asText();
            BigDecimal total = new BigDecimal(live.path("total").asText());
            if (random.nextInt(4) == 0) {
              post(id + "/withdraw", WHY, finance);
              continue;
            }
            send(id);
            if (random.nextInt(4) == 0) {
              JsonNode second = data(post(id + "/failed", CODE, finance));
              if (second.hasNonNull("id")) {
                ready(approve(second.path("id").asText(), admin));
              }
              continue;
            }
            ready(pay(id, total.toPlainString(), "UTR " + UUID.randomUUID(), finance));
            transferred.merge(shop, total, BigDecimal::add);
            done.merge("paid", 1, Integer::sum);
            if (random.nextInt(4) == 0) {
              String request = data(post(id + "/failed", CODE, finance)).path("id").asText();
              ready(approve(request, admin));
              transferred.merge(shop, total.negate(), BigDecimal::add);
            }
          }
        }
      }
      sums(shops, earned, transferred, "seed " + seed + " step " + step + " turn " + turn);
    }
    assertThat(done)
        .as("seed %d", seed)
        .containsOnlyKeys("correction", "return", "hold", "release", "prepare", "paid")
        .allSatisfy((name, times) -> assertThat(times).as(name).isPositive());
  }

  private void sums(
      List<UUID> shops,
      Map<UUID, BigDecimal> earned,
      Map<UUID, BigDecimal> transferred,
      String when)
      throws Exception {
    for (UUID shop : shops) {
      BigDecimal owed =
          earned
              .getOrDefault(shop, BigDecimal.ZERO)
              .subtract(transferred.getOrDefault(shop, BigDecimal.ZERO));
      JsonNode page = read(PAYOUTS + "/shops/" + shop, finance);
      assertThat(page.path("balance").asText())
          .as(when)
          .isEqualTo(owed.setScale(2).toPlainString());
      assertThat(read(PAYOUTS + "/shops/" + shop + "/statement", finance).path("closing").asText())
          .as(when)
          .isEqualTo(owed.setScale(2).toPlainString());
      // What is owed is on hold, waits, can be paid, or is in a payment on its way.
      BigDecimal parts = BigDecimal.ZERO;
      for (JsonNode live : page.path("live")) {
        parts = parts.add(money(live, "total"));
      }
      if (!page.path("due").isNull()) {
        for (String part : List.of("held", "waiting", "toPay")) {
          parts = parts.add(money(page.path("due"), part));
        }
      }
      assertThat(toPay("?status=due&pharmacyId=" + shop))
          .as(when)
          // A shop that owes gets nothing. The page says "Must be covered first" beside its amount.
          .isEqualByComparingTo(
              new BigDecimal(page.path("due").path("toPay").asText("0")).max(BigDecimal.ZERO));
      assertThat(parts).as(when).isEqualByComparingTo(owed);
      assertThat(
              number(
                  """
                  select count(*) from pharmacy_payment p where p.pharmacy_id = ?
                    and p.total <> (select sum(i.amount) from pharmacy_payment_item i
                      where i.payment_id = p.id)
                  """,
                  shop))
          .as(when)
          .isZero();
      assertThat(
              number(
                  """
                  select count(*) from payout_entry e join pharmacy_payment p on p.id = e.payment_id
                  where e.pharmacy_id = ? and e.held and p.status in ('prepared', 'approved')
                  """,
                  shop))
          .as("on hold and in a payment, " + when)
          .isZero();
      assertThat(
              number(
                  """
                  select count(*) from (
                    select 1 from pharmacy_payment_item i
                    join pharmacy_payment p on p.id = i.payment_id
                    where p.pharmacy_id = ? and p.status not in ('failed', 'withdrawn')
                    group by coalesce(i.payout_id, i.correction_id) having count(*) > 1) twice
                  """,
                  shop))
          .as("in two payments, " + when)
          .isZero();
    }
  }

  // ---- helpers

  /**
   * Two calls that come to the money of a shop at the same moment, the first one a little earlier.
   * Both have to wait for the lock of the shop. One that does not wait makes the test fail.
   */
  private List<Reply> queued(UUID shop, Callable<Reply> first, Callable<Reply> second)
      throws Exception {
    return queued(() -> pharmacies.lockById(shop).orElseThrow(), first, second);
  }

  private JsonNode data(Reply reply) {
    ready(reply);
    return reply.body().path("data");
  }

  private JsonNode read(String path, Login person) {
    return data(call("GET", path, null, person.token()));
  }

  private String file(String path, Login person) throws Exception {
    HttpResponse<String> reply =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .header("Authorization", "Bearer " + person.token())
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    assertThat(reply.statusCode()).isEqualTo(200);
    return reply.body();
  }

  private static JsonNode made(Reply reply) {
    return reply.body().path("data").get(0);
  }

  private static String refused(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(409);
    return reply.body().path("message").asText();
  }

  private static BigDecimal money(JsonNode parts, String field) {
    return new BigDecimal(parts.path(field).asText());
  }

  private Reply post(String path, Object body, Login person) {
    return call("POST", PAYMENTS + "/" + path, body, person.token());
  }

  private Reply send(String payment) {
    return post(payment + "/sent", null, finance);
  }

  private Reply approve(String request, Login person) {
    return call("POST", "/api/v1/admin/approvals/" + request + "/approve", null, person.token());
  }

  private String status(String payment) {
    return text("select status from pharmacy_payment where id = ?::uuid", payment);
  }

  private Reply hold(UUID shop, UUID order, Login person) {
    Map<String, Object> body =
        new HashMap<>(Map.of("reasonCode", "other", "note", "Call them first"));
    body.put("payoutId", order);
    return call("POST", PAYOUTS + "/shops/" + shop + "/holds", body, person.token());
  }

  private Reply ask(UUID shop, UUID order, String corrects, String amount) {
    Map<String, Object> body = new HashMap<>(CODE);
    body.put("payoutId", order);
    body.put("correctsId", corrects);
    body.put("amount", amount);
    return call("POST", PAYOUTS + "/shops/" + shop + "/corrections", body, finance.token());
  }

  private Reply release(String hold, Login person) {
    return call("POST", PAYOUTS + "/holds/" + hold + "/release", WHY, person.token());
  }

  private JsonNode orderPage(UUID shop, UUID order) {
    return read(PAYOUTS + "/shops/" + shop + "/orders/" + order, finance);
  }

  /** With the second person when the hold needs one. */
  private void release(String hold) {
    JsonNode request = data(release(hold, finance)).path("id");
    if (!request.isMissingNode()) {
      ready(approve(request.asText(), admin));
    }
  }

  private JsonNode prepare(UUID shop, String seen) {
    return made(
        call(
            "POST",
            PAYMENTS,
            Map.of("pharmacyIds", List.of(shop), "amounts", Map.of(shop, seen)),
            finance.token()));
  }

  /** A time as the files write it. */
  private String india(String sql, Object id) {
    return jdbc.queryForObject(sql, Timestamp.class, id)
        .toInstant()
        .atZone(ZoneId.of("Asia/Kolkata"))
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
  }

  private UUID shopOf(UUID order) {
    return UUID.fromString(
        text("select pharmacy_id::text from pharmacy_payout where id = ?", order));
  }

  /** The same work as a return at the counter, without its bill. */
  private void giveBack(UUID shop, UUID order, BigDecimal amount) {
    UUID of =
        UUID.fromString(text("select order_id::text from pharmacy_payout where id = ?", order));
    transactions.executeWithoutResult(
        now -> {
          pharmacies.lockById(shop).orElseThrow();
          payouts.giveBack(of, shop, amount, amount);
        });
  }

  private void correct(UUID shop, UUID order, String corrects, String amount) {
    ready(approve(data(ask(shop, order, corrects, amount)).path("id").asText(), admin));
  }

  /** What a return books, without a bill. */
  private void returned(UUID shop, UUID order, String amount) {
    jdbc.update(
        "insert into payout_correction (id, pharmacy_id, payout_id, kind, amount, returned,"
            + " created_at) values (?, ?, ?, 'return', -?::numeric, ?::numeric, ?)",
        UUID.randomUUID(),
        shop,
        order,
        amount,
        amount,
        // The clock of the server, because the database can be some milliseconds behind it.
        Timestamp.from(Instant.now()));
  }

  private Reply giveBack(String bill, Login owner) {
    return call(
        "POST",
        "/pharmacy/bills/" + bill + "/returns",
        Map.of("lines", List.of(Map.of("position", 0, "qty", 1))),
        owner.token());
  }

  /** Gives the shop a name that no other test has, to find it in the list of all shops. */
  private UUID name(UUID shop) {
    UUID name = UUID.randomUUID();
    jdbc.update("update pharmacy set name = ? where id = ?", name.toString(), shop);
    return name;
  }

  private JsonNode due(UUID name) {
    return read(PAYOUTS + "?q=" + name, finance).path("rows").get(0);
  }

  private String day(int ago) {
    return text(
        "select ((now() at time zone 'Asia/Kolkata')::date - ?::int)::text", String.valueOf(ago));
  }

  private BigDecimal net(UUID order) {
    return new BigDecimal(text("select net::text from pharmacy_payout where id = ?", order));
  }

  private BigDecimal worth(UUID order) {
    return new BigDecimal(
        text("select sum(amount)::text from payout_entry where payout_id = ?", order));
  }

  private UUID priced(UUID shop, String goods, String discount, String ofMedmate, String percent)
      throws Exception {
    UUID id = UUID.randomUUID();
    UUID order = order(login("customer").id(), null, "DELIVERED", goods);
    jdbc.update(
        "insert into customer_order_pharmacy (id, order_id, pharmacy_id, name, latitude,"
            + " longitude, merchandise, discount, medmate_discount, platform_fee, extra_fee,"
            + " wallet_spent, payable) values (?, ?, ?, 'Launch Pharmacy', 12.9, 77.5, ?::numeric,"
            + " ?::numeric, ?::numeric, 0, 0, 0, ?::numeric)",
        UUID.randomUUID(),
        order,
        shop,
        goods,
        discount,
        ofMedmate,
        goods);
    BigDecimal gross =
        new BigDecimal(goods).subtract(new BigDecimal(discount)).add(new BigDecimal(ofMedmate));
    jdbc.update(
        "insert into pharmacy_payout (id, order_id, pharmacy_id, gross, commission_percent,"
            + " commission, net, delivered_at) select ?, ?, ?, g, r, round(g * r / 100, 2),"
            + " g - round(g * r / 100, 2), now() - interval '8 days'"
            + " from (select ?::numeric as g, ?::numeric as r) x",
        id,
        order,
        shop,
        gross.toPlainString(),
        percent);
    return id;
  }

  private Reply record(UUID shop, String number, Login person) throws Exception {
    return record(shop, "bank", number, person);
  }

  private Reply record(UUID shop, String kind, String number, Login person) throws Exception {
    return bankForm(shop, kind, number, "\u0089PNG\r\n\u001a\n", person);
  }

  private Reply bankForm(UUID shop, String kind, String number, String proof, Login person)
      throws Exception {
    StringBuilder parts = new StringBuilder();
    Map.of("kind", kind, "holder", "Launch Pharmacy", "number", number, "ifsc", "HDFC0001234")
        .forEach(
            (name, value) ->
                parts
                    .append("--cut\r\nContent-Disposition: form-data; name=\"")
                    .append(name)
                    .append("\"\r\n\r\n")
                    .append(value)
                    .append("\r\n"));
    if (proof != null) {
      parts
          .append("--cut\r\nContent-Disposition: form-data; name=\"proof\"; filename=\"c.png\"")
          .append("\r\nContent-Type: image/png\r\n\r\n")
          .append(proof)
          .append("\r\n");
    }
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(
                        URI.create(
                            "http://127.0.0.1:" + port + PAYOUTS + "/shops/" + shop + "/bank"))
                    .header("Content-Type", "multipart/form-data; boundary=cut")
                    .header("Authorization", "Bearer " + person.token())
                    .POST(
                        HttpRequest.BodyPublishers.ofString(
                            parts + "--cut--\r\n", StandardCharsets.ISO_8859_1))
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    return new Reply(response.statusCode(), json.readTree(response.body()));
  }

  /** A request as it was saved before V57. The only admin waited, so nobody else decided. */
  private UUID oldRequest(UUID shop, UUID order) {
    UUID request = UUID.randomUUID();
    jdbc.update(
        "insert into approval_request (id, type, state, target_type, target_id, amount,"
            + " receiver_type, receiver_id, saved, reason, asked_by, asked_at, single_admin,"
            + " decided_at) values (?, 'payout.pay', 'approved', 'payout', ?, 301, 'pharmacy', ?,"
            + " ?, 'Test', ?, now() - interval '2 days', true, now() - interval '1 day')",
        request,
        order.toString(),
        shop,
        secrets.convertToDatabaseColumn(
            """
            {"values": {}, "state": {"payouts": [{"id": "%s", "net": "300.00"},
              {"id": "%s", "net": "1.00"}]},
             "why": {"reason": "amount", "onePerson": {"amount": "50000", "hours": 24},
              "onlyAdminWaits": 24, "total": "0", "counted": []}}
            """
                .formatted(order, UUID.randomUUID())),
        admin.id());
    return request;
  }

  private String imported(UUID shop, UUID order, String status, UUID request) {
    UUID id = UUID.randomUUID();
    transactions.executeWithoutResult(
        now -> {
          jdbc.execute("set local session_replication_role = replica");
          jdbc.update(
              "insert into pharmacy_payment (id, pharmacy_id, status, total, imported,"
                  + " prepared_by, prepared_at, second_person, approval_id, approved_at, sent_at,"
                  + " paid_at) select ?, pharmacy_id, ?, net, true, ?, now(), ?, ?,"
                  + " case when ? then now() end, now(), case when ? = 'paid' then now() end"
                  + " from pharmacy_payout where id = ?",
              id,
              status,
              admin.id(),
              request != null,
              request,
              request != null,
              status,
              order);
          jdbc.update("update pharmacy_payout set payment_id = ? where id = ?", id, order);
          jdbc.update(
              "insert into pharmacy_payment_item (payment_id, payout_id, amount)"
                  + " select ?, id, net from pharmacy_payout where id = ?",
              id,
              order);
        });
    return id.toString();
  }

  /** Finance called the shop, and an admin agrees. */
  private String confirm(UUID shop) {
    String request = askToConfirm(shop, newest(shop));
    assertThat(
            read(PAYOUTS + "/shops/" + shop, finance).path("bank").get(0).path("request").asText())
        .isEqualTo(request);
    ready(approve(request, admin));
    return request;
  }

  /** A coupon of 10 rupees, of MedMate or of this shop. */
  private String coupon(UUID owner) {
    String code = code();
    jdbc.update(
        "insert into coupon (id, code, title, discount_type, discount_value, pharmacy_scope,"
            + " active, banner_key, banner_content_type, owner_pharmacy_id, created_at, updated_at)"
            + " values (?, ?, 'Ten', 'flat', 10, 'all', true, 'b', 'image/png', ?, now(), now())",
        UUID.randomUUID(),
        code,
        owner);
    return code;
  }

  /**
   * Orders with the coupon: what the customer pays, the discount, the goods, and MedMate's part.
   */
  private String discounted(UUID shop, String product, String coupon) throws Exception {
    Login customer = shopper(shop, product, 2);
    ready(call("PUT", "/api/v1/customer/cart/coupon", Map.of("code", coupon), customer.token()));
    ready(checkout(customer, "coupon-" + coupon));
    return text(
        "select concat_ws(' ', p.payable, p.discount, p.merchandise, p.medmate_discount)"
            + " from customer_order_pharmacy p join customer_order o on o.id = p.order_id"
            + " where o.account_id = ?",
        customer.id());
  }

  /** An order of 30 rupees that was delivered 8 days ago. The number of its bill. */
  private String delivered(UUID shop, Login owner) throws Exception {
    return delivered(shop, owner, "0", "0");
  }

  private String delivered(UUID shop, Login owner, String discount, String ofMedmate)
      throws Exception {
    UUID order =
        placed(
            login("customer").id(), null, shop, "CONFIRMATION_PENDING", stock(shop, 10), 2, "15");
    jdbc.update(
        "update customer_order_pharmacy set discount = ?::numeric, medmate_discount = ?::numeric,"
            + " payable = merchandise - ?::numeric where order_id = ?",
        discount,
        ofMedmate,
        discount,
        order);
    jdbc.update("update customer_order set discount = ?::numeric where id = ?", discount, order);
    ready(
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token()));
    Login rider = rider();
    jdbc.update(
        "update customer_order set rider_account_id = ?, status = 'RIDER_ARRIVED_CUSTOMER',"
            + " payment_status = 'PAID', delivery_otp_matched = true where id = ?",
        rider.id(),
        order);
    ready(call("POST", "/api/v1/rider/orders/" + order + "/deliver", null, rider.token()));
    jdbc.execute(
        "set session_replication_role = replica; update pharmacy_payout set delivered_at ="
            + " delivered_at - interval '8 days' where order_id = '"
            + order
            + "'; reset session_replication_role");
    return text("select number from bill where order_id = ?", order);
  }
}
