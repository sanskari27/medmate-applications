package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.riders.CashoutTotals;
import in.medmate.pharmacy.application.riders.RiderForm;
import in.medmate.pharmacy.application.riders.RiderIdleSweep;
import in.medmate.pharmacy.application.riders.RiderProfileService;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Receiver;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.persistence.approvals.ReceiverSum;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** docs/admin-portal/03-approvals-and-corrections.md, with real transactions beside each other. */
class LaunchApprovalIT extends LaunchIT {

  private static final String APPROVALS = "/api/v1/admin/approvals";
  private static final String CASHOUTS = "/api/v1/admin/rider-cashouts";
  private static final String PAYOUTS = "/api/v1/admin/payouts";
  private static final String RATES = "/api/v1/admin/rider-work-rates";
  private static final int ROUNDS = 40;
  private static final Map<String, Object> PAID = Map.of("decision", "paid");
  private static final Map<String, Object> REJECTED =
      Map.of("decision", "rejected", "reasonCode", "check");
  private static final Map<String, Object> WHY = Map.of("reason", "Pay day");

  @Autowired private Approvals approvals;
  @Autowired private AccountDirectory directory;
  @Autowired private CashoutTotals totals;
  @Autowired private RiderProfileService profiles;
  @Autowired private RiderIdleSweep sweep;

  private final List<UUID> away = new ArrayList<>();
  private Login finance;
  private Login admin;

  @BeforeEach
  void signIn() throws Exception {
    finance = platformStaff("finance");
    admin = login("admin");
  }

  @AfterEach
  void bringTheAdminsBack() {
    away.forEach(id -> jdbc.update("update account set disabled = false where id = ?", id));
    jdbc.update(
        "update approval_request set state = 'expired', decided_at = now(), decided_by = null"
            + " where state = 'waiting'");
    jdbc.update("delete from rider_daily_bonus_stage");
    jdbc.update("delete from rider_work_rates");
  }

  // ---- the limit

  @Test
  void aLargePaymentWaitsForASecondPerson() throws Exception { // 03 AC-1
    UUID shop = paidShop();
    earned(shop, "3500");
    earned(shop, "2500");
    JsonNode made = prepare(shop, finance);
    String payment = made.path("paymentId").asText();
    JsonNode receipt = made.path("approval");
    String id = receipt.path("id").asText();
    assertThat(made.path("total").asText()).isEqualTo("6000.00");
    assertThat(receipt.path("title").asText()).isEqualTo("Pay a pharmacy");
    assertThat(receipt.path("expiresAt").asText()).isNotBlank();
    assertThat(receipt.path("runsAt").isNull()).isTrue();
    // It cannot leave, and the orders are in no second payment. Not even the small one of them.
    assertThat(refused(sent(payment)))
        .contains("A second person must approve")
        .contains("Do not make the transfer yet");
    assertThat(refused(pay(payment, "6000", "NEFT 1", finance))).contains("as sent first");
    assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Nothing is due now.");
    assertThat(paymentRow(payment).path("approval").asText()).isEqualTo("waiting");
    assertThat(refused(again(payment))).isEqualTo("This already waits for approval.");

    // The approver sees the orders, and that nothing was paid before.
    JsonNode detail = read(APPROVALS + "/" + id, admin);
    assertThat(detail.path("request").path("amount").asText()).isEqualTo("6000.00");
    assertThat(detail.path("request").path("receiver").asText()).isEqualTo("Launch Pharmacy");
    assertThat(detail.path("request").path("reason").asText())
        .isEqualTo("Payment to Launch Pharmacy for delivered orders");
    assertThat(detail.path("sheet").path("items")).hasSize(2);
    assertThat(detail.path("sheet").path("facts").toString())
        .contains("•••• 9012")
        .doesNotContain("123456789012");
    assertThat(detail.path("sheet").path("warnings").get(0).path("text").asText())
        .isEqualTo("This is the first payment to this receiver.");

    JsonNode approved = data(approve(id, admin));
    assertThat(approved.path("request").path("state").asText()).isEqualTo("approved");
    assertThat(approved.path("request").path("decidedBy").asText()).isEqualTo("Launch");
    // Approved is not paid. Finance marks it as sent, makes the transfer and writes down the
    // reference.
    assertThat(paymentRow(payment).path("approval").asText()).isEqualTo("approved");
    assertThat(paymentRow(payment).path("status").asText()).isEqualTo("approved");
    assertThat(refused(again(payment))).contains("approved already");
    ready(sent(payment));
    ready(pay(payment, "6000", "NEFT " + payment, finance));
    assertThat(
            jdbc.queryForList(
                "select action from staff_audit where approval_id = ?::uuid order by at, action",
                String.class,
                id))
        .containsExactlyInAnyOrder(
            "approval.request", "approval.approve", "payout.approve", "payout.sent", "payout.paid");
    // The money of the last 24 hours counts, so not one more rupee goes without a second person.
    earned(shop, "1");
    assertThat(prepare(shop, finance).path("approval").path("id").asText()).isNotBlank();
    // Another pharmacy has its own total.
    UUID other = paidShop();
    earned(other, "5000");
    assertThat(prepare(other, finance).path("approval").isNull()).isTrue();
  }

  /** After everything came back nothing is owed, so there is nothing to pay and to approve. */
  @Test
  void aShopThatIsOwedNothingGetsNoPayment() throws Exception { // fix round 1, M8
    UUID shop = paidShop();
    earned(shop, "0");
    assertThat(prepare(shop, finance).path("problem").asText()).isEqualTo("Nothing is due now.");
    earned(shop, "5000");
    assertThat(prepare(shop, finance).path("approval").isNull()).isTrue();
  }

  @Test
  void theOwnerOfTheShopReadsNothingAboutTheApproval() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    bank(shop);
    earned(shop, "6000");
    String id = prepare(shop, finance).path("approval").path("id").asText();
    JsonNode page = read("/api/v1/pharmacy/payouts", owner);
    assertThat(page.path("payouts").get(0).path("status").asText()).isEqualTo("due");
    assertThat(page.path("payouts").get(0).path("state").asText()).isEqualTo("in_payment");
    assertThat(page.toString()).doesNotContain(id, "pproval", "onePerson");
    assertThat(read("/api/v1/pharmacy/payouts/statement", owner).toString())
        .doesNotContain(id, "pproval");
  }

  // ---- why a second person is needed

  @Test
  void aLargeAmountIsTheReason() throws Exception { // fix round 1, I2
    UUID shop = paidShop();
    JsonNode before = why("payout.pay", shop, "6000.00", finance);
    assertThat(before.path("reason").asText()).isEqualTo("amount");
    assertThat(before.path("onePerson").path("amount").asText()).isEqualTo("5000.00");
    assertThat(before.path("onePerson").path("hours").asInt()).isEqualTo(24);
    assertThat(before.path("onlyAdminWaits").asInt()).isEqualTo(24);
    assertThat(before.path("counted")).isEmpty();
    // The approver reads the same as the person who asked.
    earned(shop, "6000");
    String id = prepare(shop, finance).path("approval").path("id").asText();
    assertThat(read(APPROVALS + "/" + id, admin).path("why")).isEqualTo(before);
    assertThat(why("payout.pay", shop, "0", finance).path("reason").asText()).isEqualTo("none");
    // An action without money always needs somebody.
    assertThat(why("rider.rates", null, null, admin).path("reason").asText()).isEqualTo("always");
  }

  @Test
  void theTotalListsEveryPaymentThatCounts() throws Exception { // fix round 1, I2
    Login rider = rider();
    ready(decide(cashout(rider, 1500), PAID));
    UUID old = cashout(rider, 700);
    ready(decide(old, PAID));
    byHand("update rider_cashout set decided_at = now() - interval '25 hours' where id = ?", old);
    String approved = data(ask(cashout(rider, 2000), finance)).path("id").asText();
    ready(approve(approved, admin));
    String waits = data(ask(cashout(rider, 1000), finance)).path("id").asText();
    jdbc.update("update account set display_name = 'Farah' where id = ?", finance.id());

    UUID cashout = cashout(rider, 800);
    assertThat(refused(decide(cashout, PAID))).contains("more than ₹5,000 within 24 hours");
    JsonNode why = why("cashout.pay", rider.id(), "800.00", finance);
    assertThat(why.path("reason").asText()).isEqualTo("total");
    assertThat(why.path("total").asText()).isEqualTo("4500.00");
    List<String> lines = new ArrayList<>();
    for (JsonNode row : why.path("counted")) {
      assertThat(row.path("at").asText()).isNotBlank();
      lines.add(
          String.join(
              " ",
              row.path("state").asText(),
              row.path("amount").asText(),
              row.path("by").asText(),
              row.path("approvalId").asText()));
    }
    // The newest first. Approved ones name the person who approved them.
    assertThat(lines)
        .containsExactly(
            "waiting 1000.00 Farah " + waits,
            "approved 2000.00 Launch " + approved,
            "paid 1500.00 Farah null");
    // It stays what it was when the request was made.
    String id = data(ask(cashout, finance)).path("id").asText();
    data(call("POST", APPROVALS + "/" + waits + "/withdraw", null, finance.token()));
    assertThat(read(APPROVALS + "/" + id, admin).path("why")).isEqualTo(why);
  }

  @Test
  void ordersThatWerePaidTogetherAreOneLine() throws Exception { // fix round 1, I2
    UUID shop = paidShop();
    earned(shop, "1000");
    earned(shop, "1500");
    String payment = prepare(shop, finance).path("paymentId").asText();
    JsonNode counted = why("payout.pay", shop, "3000", finance).path("counted");
    assertThat(counted.findValuesAsText("state")).containsExactly("prepared");
    ready(sent(payment));
    ready(pay(payment, "2500", "NEFT " + payment, finance));
    counted = why("payout.pay", shop, "3000", finance).path("counted");
    assertThat(counted).hasSize(1);
    assertThat(counted.get(0).path("amount").asText()).isEqualTo("2500.00");
    assertThat(counted.get(0).path("state").asText()).isEqualTo("paid");
  }

  /** Nobody approves in the name of the only admin, so the line names who asked. */
  @Test
  void theTotalNamesTheOnlyAdminWhoWaited() throws Exception { // fix round 1, I2
    alone(admin);
    confirmed(admin);
    jdbc.update("update account set display_name = 'Asha' where id = ?", admin.id());
    Login rider = rider();
    String id = data(ask(cashout(rider, 6000), admin)).path("id").asText();
    older(id, "25 hours");
    approvals.tick();
    assertThat(state(id)).isEqualTo("approved");
    JsonNode line = why("cashout.pay", rider.id(), "100", admin).path("counted").get(0);
    assertThat(line.path("state").asText()).isEqualTo("approved");
    assertThat(line.path("by").asText()).isEqualTo("Asha");
  }

  @Test
  void theReasonIsOnlyForPeopleWhoCanAsk() throws Exception { // fix round 1, I2
    String path = APPROVALS + "/why?type=cashout.pay&receiverId=" + UUID.randomUUID();
    for (String amount : List.of("", "&amount=1E999999999", "&amount=-1", "&amount=1.001")) {
      assertThat(call("GET", path + amount, null, finance.token()).status()).isEqualTo(400);
    }
    assertThat(call("GET", APPROVALS + "/why?type=no.action", null, finance.token()).status())
        .isEqualTo(400);
    for (String role : List.of("support", "pharmacist")) {
      assertThat(call("GET", path + "&amount=1", null, platformStaff(role).token()).status())
          .isEqualTo(403);
    }
    // fix round 2, N1: the values must fit the action.
    String rates = APPROVALS + "/why?type=rider.rates";
    ready(call("GET", rates, null, finance.token()));
    for (String wrong :
        List.of(
            rates + "&receiverId=" + UUID.randomUUID() + "&amount=1",
            rates + "&amount=1",
            APPROVALS + "/why?type=cashout.pay",
            APPROVALS + "/why?type=payout.pay&amount=1")) {
      assertThat(call("GET", wrong, null, finance.token()).status()).as(wrong).isEqualTo(400);
    }
  }

  /** Every other request answers 404 to this person, so its number is of no use and stays away. */
  @Test
  void theReasonNamesOnlyRequestsThatThePersonCanOpen() throws Exception { // fix round 2, N4
    Login rider = rider();
    Login other = platformStaff("finance");
    String theirs = data(ask(cashout(rider, 6000), other)).path("id").asText();
    ready(approve(theirs, admin));
    String waits = data(ask(cashout(rider, 5500), other)).path("id").asText();
    String own = data(ask(cashout(rider, 7000), finance)).path("id").asText();

    JsonNode seen = why("cashout.pay", rider.id(), "100", finance).path("counted");
    assertThat(seen.findValuesAsText("state")).containsExactly("waiting", "waiting", "approved");
    assertThat(seen.findValuesAsText("approvalId")).containsExactly(own, "null", "null");
    assertThat(seen.findValuesAsText("by")).doesNotContain("null");
    // The saved list of the request of this person too.
    JsonNode saved = read(APPROVALS + "/" + own, finance).path("why").path("counted");
    assertThat(saved.findValuesAsText("approvalId")).containsExactly("null", "null");
    for (JsonNode all :
        List.of(
            why("cashout.pay", rider.id(), "100", admin).path("counted"),
            read(APPROVALS + "/" + own, admin).path("why").path("counted"))) {
      assertThat(all.findValuesAsText("approvalId")).contains(theirs, waits);
    }
  }

  @Test
  void theApproverSeesThatThePersonWhoAskedIsGone() throws Exception { // fix round 1, M7
    String id = data(ask(cashout(rider(), 6000), finance)).path("id").asText();
    assertThat(read(APPROVALS + "/" + id, admin).toString()).doesNotContain("no longer active");
    jdbc.update("update account set disabled = true where id = ?", finance.id());
    assertThat(
            read(APPROVALS + "/" + id, admin)
                .path("sheet")
                .path("warnings")
                .findValuesAsText("text"))
        .contains("The person who asked is no longer active at MedMate.");
    ready(approve(id, admin));
    assertThat(read(APPROVALS + "/" + id, admin).toString()).doesNotContain("no longer active");
  }

  @Test
  void thePersonWhoAskedFindsTheRequestInTheLists() throws Exception { // fix round 1, Minor 12
    UUID cashout = cashout(rider(), 6000);
    UUID shop = paidShop();
    earned(shop, "6000");
    assertThat(cashoutRow(cashout).path("mine").asBoolean()).isFalse();
    data(ask(cashout, finance));
    String payment = prepare(shop, finance).path("paymentId").asText();
    assertThat(cashoutRow(cashout).path("mine").asBoolean()).isTrue();
    assertThat(
            read(PAYOUTS + "/payments/" + payment, finance)
                .path("request")
                .path("askedById")
                .asText())
        .isEqualTo(finance.id().toString());
    data(call("POST", RATES + "/approval", rates("43"), admin.token()));
    assertThat(read(RATES, admin).path("mine").asBoolean()).isTrue();
    assertThat(read(RATES, login("admin")).path("mine").asBoolean()).isFalse();
    finance = platformStaff("finance");
    assertThat(cashoutRow(cashout).path("mine").asBoolean()).isFalse();
    // The limit comes with both lists, so no screen writes it by itself.
    for (String path : List.of(CASHOUTS, PAYOUTS)) {
      assertThat(read(path, finance).path("onePerson").path("amount").asText())
          .isEqualTo("5000.00");
    }
    assertThat(read(APPROVALS, admin).path("expiresAfter").asInt()).isEqualTo(72);
  }

  @Test
  void thePersonWhoAskedCannotApprove() throws Exception { // 03 AC-2
    UUID cashout = cashout(rider(), 6000);
    String id = data(ask(cashout, admin)).path("id").asText();
    assertThat(approve(id, admin).status()).isEqualTo(403);
    assertThat(call("POST", APPROVALS + "/" + id + "/reject", WHY, admin.token()).status())
        .isEqualTo(403);
    assertThat(approve(id, finance).status()).isEqualTo(403);
    // The database has the same rule, for the day when somebody changes the code.
    for (String state : List.of("approved", "rejected")) {
      for (String person : List.of("asked_by", "null")) {
        assertThatThrownBy(
                () ->
                    jdbc.update(
                        "update approval_request set state = ?, decided_at = now(), decided_by = "
                            + person
                            + " where id = ?::uuid",
                        state,
                        id))
            .rootCause()
            .hasMessageContaining("approval_request_second_person");
      }
    }
    assertThat(state(id)).isEqualTo("waiting");
    ready(approve(id, login("admin")));
    assertThat(state(id)).isEqualTo("approved");
  }

  @Test
  void manySmallPaymentsToOneRiderAreOneLargeOne() throws Exception { // 03 AC-3
    Login rider = rider();
    ready(decide(cashout(rider, 2000), PAID));
    ready(decide(cashout(rider, 2000), PAID));
    UUID third = cashout(rider, 2000);
    assertThat(cashoutRow(third).path("alone").asBoolean()).isFalse();
    assertThat(refused(decide(third, PAID))).contains("second person");
    // Exactly the limit is still fine, and somebody else does not help.
    UUID rest = cashout(rider, 1000);
    assertThat(cashoutRow(rest).path("alone").asBoolean()).isTrue();
    ready(decide(rest, PAID));
    assertThat(payCashout(third, platformStaff("finance").token()).status()).isEqualTo(409);
    // After 24 hours the total starts again.
    byHand(
        "update rider_cashout set decided_at = decided_at - interval '24 hours'"
            + " where account_id = ? and status = 'paid'",
        rider.id());
    ready(decide(third, PAID));
  }

  @Test
  void whatWaitsAndWhatIsApprovedCountsInTheTotal() throws Exception { // 03 AC-3
    Login rider = rider();
    UUID large = cashout(rider, 4000);
    UUID small = cashout(rider, 1500);
    String id = data(ask(large, finance)).path("id").asText();
    assertThat(refused(decide(small, PAID))).contains("second person");
    assertThat(cashoutRow(large).path("approval").asText()).isEqualTo("waiting");
    ready(approve(id, admin));
    assertThat(cashoutRow(large).path("approval").asText()).isEqualTo("approved");
    assertThat(refused(ask(large, finance))).contains("approved already");
    assertThat(refused(decide(small, PAID))).contains("second person");
    // An approved one that is rejected later gives its part of the total back.
    ready(decide(large, REJECTED));
    ready(decide(small, PAID));
  }

  @Test
  void aCashoutThatWasRejectedMeanwhileIsNotPaid() throws Exception { // 03 AC-4
    Login rider = rider();
    UUID cashout = cashout(rider, 8000);
    String id = data(ask(cashout, finance)).path("id").asText();
    assertThat(refused(decide(cashout, PAID))).contains("waits for approval");
    ready(decide(cashout, REJECTED));
    assertThat(refused(approve(id, admin))).isEqualTo("This changed. Prepare it again.");
    assertThat(state(id)).isEqualTo("failed");
    assertThat(read(APPROVALS + "/" + id, finance).path("request").path("note").asText())
        .isEqualTo("This changed. Prepare it again.");
    assertThat(text("select status from rider_cashout where id = ?", cashout))
        .isEqualTo("rejected");
    assertThat(number("select balance from rider_wallet where account_id = ?", rider.id()))
        .isEqualTo(8000);
    // The failure is kept although the approval was undone.
    assertThat(
            jdbc.queryForList(
                "select action || ' ' || coalesce(mark, '-') from staff_audit"
                    + " where approval_id = ?::uuid order by at",
                String.class,
                id))
        .containsExactly("approval.request -", "approval.fail -");
    // The log names the admin who pressed Approve.
    assertThat(
            text(
                "select actor_account_id::text from staff_audit where approval_id = ?::uuid"
                    + " and action = 'approval.fail'",
                id))
        .isEqualTo(admin.id().toString());
    assertThat(refused(approve(id, admin))).contains("closed: failed");
  }

  @Test
  void aWithdrawnPaymentEndsItsRequest() throws Exception {
    UUID shop = paidShop();
    earned(shop, "6000");
    JsonNode made = prepare(shop, finance);
    String id = made.path("approval").path("id").asText();
    ready(
        call(
            "POST",
            PAYOUTS + "/payments/" + made.path("paymentId").asText() + "/withdraw",
            WHY,
            finance.token()));
    assertThat(refused(approve(id, admin))).contains("closed: failed");
    assertThat(read(APPROVALS + "/" + id, finance).path("request").path("note").asText())
        .isEqualTo("The payment was withdrawn: Pay day");
    // The orders are due again, and the next request names the first one.
    String next = prepare(shop, finance).path("approval").path("id").asText();
    JsonNode detail = read(APPROVALS + "/" + next, admin);
    assertThat(detail.path("earlier").get(0).path("id").asText()).isEqualTo(id);
    ready(approve(next, admin));
  }

  @Test
  void anActionThatBreaksIsUndoneAndTheRequestFails() throws Exception {
    UUID shop = paidShop();
    earned(shop, "6000");
    JsonNode made = prepare(shop, finance);
    String id = made.path("approval").path("id").asText();
    jdbc.update("update approval_request set saved = 'broken' where id = ?::uuid", id);
    assertThat(refused(approve(id, admin))).contains("could not be completed");
    assertThat(state(id)).isEqualTo("failed");
    JsonNode row = paymentRow(made.path("paymentId").asText());
    assertThat(row.path("status").asText()).isEqualTo("prepared");
    assertThat(row.path("approval").asText()).isEqualTo("missing");
  }

  // ---- at the same moment

  @Test
  void twoAdminsDecideAtTheSameMoment() throws Exception {
    for (int round = 0; round < 5; round++) {
      UUID cashout = cashout(rider(), 6000);
      String id = data(ask(cashout, finance)).path("id").asText();
      List<Login> admins = List.of(admin, login("admin"));
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              6,
              () -> {
                int at = turn.getAndIncrement();
                return call(
                    "POST",
                    APPROVALS + "/" + id + (at % 3 == 0 ? "/reject" : "/approve"),
                    WHY,
                    admins.get(at % 2).token());
              });
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(5);
      String state = state(id);
      for (Reply reply : replies) {
        if (reply.status() == 409) {
          assertThat(reply.body().path("message").asText())
              .isEqualTo("This request is closed: " + state + " by Launch.");
        }
      }
      assertThat(
              number(
                  "select count(*) from rider_cashout where id = ? and approved_at is not null",
                  cashout))
          .isEqualTo("approved".equals(state) ? 1 : 0);
      assertThat(
              number(
                  "select count(*) from staff_audit where approval_id = ?::uuid and action in"
                      + " ('approval.approve', 'approval.reject')",
                  id))
          .isEqualTo(1);
    }
  }

  @Test
  void paymentsAtTheSameMomentStayBelowTheLimit() throws Exception { // 03 AC-3
    for (int round = 0; round < 5; round++) {
      Login rider = rider();
      List<UUID> cashouts = new ArrayList<>();
      for (int at = 0; at < 6; at++) {
        cashouts.add(cashout(rider, 2000));
      }
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies = together(6, () -> decide(cashouts.get(turn.getAndIncrement()), PAID));
      assertThat(count(replies, 200)).isEqualTo(2);
      assertThat(count(replies, 409)).isEqualTo(4);
    }
  }

  @Test
  void anApprovalAndAPaymentAtTheSameMomentAreBothCounted() throws Exception { // 03 AC-3
    for (int round = 0; round < 8; round++) {
      Login rider = rider();
      UUID large = cashout(rider, 4000);
      UUID small = cashout(rider, 2000);
      String id = data(ask(large, finance)).path("id").asText();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(4, () -> turn.getAndIncrement() == 0 ? approve(id, admin) : decide(small, PAID));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(state(id)).isEqualTo("approved");
      assertThat(text("select status from rider_cashout where id = ?", small))
          .isEqualTo("requested");
    }
  }

  /** The moment between the two sums, made certain: the approval arrives after the first one. */
  @Test
  void anApprovalBetweenTheTwoSumsIsNotLost() throws Exception { // 03 AC-3
    Login rider = rider();
    String id = data(ask(cashout(rider, 4000), finance)).path("id").asText();
    Boolean alone =
        transactions.execute(
            state ->
                approvals.alone(
                    "rider",
                    rider.id(),
                    new BigDecimal("2000"),
                    (ids, since) -> {
                      List<ReceiverSum> paid = totals.committed(ids, since);
                      ready(approve(id, admin));
                      return paid;
                    }));
    assertThat(alone).isFalse();
  }

  @Test
  void aRejectionAndAnApprovalAtTheSameMomentNeverPay() throws Exception { // 03 AC-4
    for (int round = 0; round < 8; round++) {
      UUID cashout = cashout(rider(), 8000);
      String id = data(ask(cashout, finance)).path("id").asText();
      AtomicInteger turn = new AtomicInteger();
      together(
          2, () -> turn.getAndIncrement() == 0 ? approve(id, admin) : decide(cashout, REJECTED));
      assertThat(text("select status from rider_cashout where id = ?", cashout))
          .isEqualTo("rejected");
      assertThat(state(id)).isIn("approved", "failed");
      assertThat(decide(cashout, PAID).status()).isEqualTo(409);
    }
  }

  @Test
  void theSameThingIsAskedForOnce() throws Exception {
    UUID cashout = cashout(rider(), 6000);
    List<Reply> replies = together(6, () -> ask(cashout, finance));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(count(replies, 409)).isEqualTo(5);
    // Rates have no row to lock before the first save, so only the index of the table decides.
    replies = together(6, () -> call("POST", RATES + "/approval", rates("41"), finance.token()));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(count(replies, 409)).isEqualTo(5);
  }

  // ---- the life of a request

  @Test
  void aRequestEndsAfter72Hours() throws Exception { // 03 AC-8
    UUID cashout = cashout(rider(), 6000);
    String old = data(ask(cashout, finance)).path("id").asText();
    String young = data(ask(cashout(rider(), 6000), finance)).path("id").asText();
    older(old, "72 hours");
    older(young, "71 hours 50 minutes");
    // Too late, also when the job has not looked yet.
    assertThat(refused(approve(old, admin))).containsAnyOf("72 hours", "expired");
    approvals.tick();
    assertThat(state(old)).isEqualTo("expired");
    assertThat(state(young)).isEqualTo("waiting");
    assertThat(refused(approve(old, admin))).isEqualTo("This request is closed: expired.");
    assertThat(text("select status from rider_cashout where id = ?", cashout))
        .isEqualTo("requested");
    assertThat(
            jdbc.queryForList(
                "select action || ' ' || mark || ' ' || coalesce(actor_account_id::text, 'system')"
                    + " from staff_audit where approval_id = ?::uuid and action ="
                    + " 'approval.expire'",
                String.class,
                old))
        .containsExactly("approval.expire system system");
    // It can be asked for again.
    data(ask(cashout, finance));
  }

  @Test
  void onlyThePersonWhoAskedCanWithdraw() throws Exception {
    UUID cashout = cashout(rider(), 6000);
    String id = data(ask(cashout, finance)).path("id").asText();
    String path = APPROVALS + "/" + id + "/withdraw";
    assertThat(call("POST", path, null, admin.token()).status()).isEqualTo(403);
    assertThat(call("POST", path, null, platformStaff("pharmacist").token()).status())
        .isEqualTo(403);
    assertThat(data(call("POST", path, null, finance.token())).path("state"))
        .hasToString("\"withdrawn\"");
    assertThat(cashoutRow(cashout).path("approval").isNull()).isTrue();
    assertThat(refused(approve(id, admin))).contains("closed: withdrawn by Launch");
    String again = data(ask(cashout, finance)).path("id").asText();
    // It also answers when the person lost the role since, without naming the receiver.
    jdbc.update("update staff_subtype set subtype = 'support' where account_id = ?", finance.id());
    JsonNode row = data(call("POST", APPROVALS + "/" + again + "/withdraw", null, finance.token()));
    assertThat(row.path("state").asText()).isEqualTo("withdrawn");
    assertThat(row.path("receiver").isNull()).isTrue();
  }

  @Test
  void aRejectionTellsThePersonWhoAskedWhy() throws Exception {
    String id = data(ask(cashout(rider(), 6000), finance)).path("id").asText();
    String path = APPROVALS + "/" + id + "/reject";
    assertThat(call("POST", path, Map.of("reason", " "), admin.token()).status()).isEqualTo(400);
    ready(
        call(
            "POST",
            path,
            Map.of("reason", "Call 9812345678 first, account 123456789012"),
            admin.token()));
    JsonNode mine = read(APPROVALS + "/mine?state=rejected", finance);
    assertThat(mine.path("total").asInt()).isEqualTo(1);
    // A number that somebody types is stored with its last characters only.
    assertThat(mine.path("rows").get(0).path("note").asText())
        .isEqualTo("Call •••• 5678 first, account •••• 9012");
  }

  @Test
  void eachPersonReadsOnlyWhatTheRoleMayRead() throws Exception {
    Login rider = rider();
    String id = data(ask(cashout(rider, 6000), finance)).path("id").asText();
    Login colleague = platformStaff("finance", "support");
    assertThat(call("GET", APPROVALS + "/" + id, null, colleague.token()).status()).isEqualTo(404);
    assertThat(call("GET", APPROVALS, null, finance.token()).status()).isEqualTo(403);
    assertThat(read(APPROVALS + "/mine", colleague).path("total").asInt()).isZero();
    assertThat(call("GET", APPROVALS + "?state=open", null, admin.token()).status()).isEqualTo(400);
    assertThat(call("GET", APPROVALS + "?page=0", null, admin.token()).status()).isEqualTo(400);
    JsonNode waiting = read(APPROVALS + "?state=waiting", admin);
    assertThat(waiting.path("rows").findValuesAsText("id")).contains(id);

    // The number is masked here, and it is not readable in the database either.
    JsonNode detail = read(APPROVALS + "/" + id, admin);
    assertThat(detail.path("sheet").path("facts").toString())
        .contains("la•••@upi")
        .doesNotContain(receiver(rider));
    assertThat(text("select saved from approval_request where id = ?::uuid", id))
        .isNotBlank()
        .doesNotContain(receiver(rider), "values");
    assertThat(detail.path("request").path("receiver").asText()).isEqualTo("Launch Rider");

    // Finance lost the role: the request is still there, but not whom it is about.
    jdbc.update("update staff_subtype set subtype = 'support' where account_id = ?", finance.id());
    JsonNode row = read(APPROVALS + "/mine", finance).path("rows").get(0);
    assertThat(row.path("receiver").isNull()).isTrue();
    assertThat(call("GET", APPROVALS + "/" + id, null, finance.token()).status()).isEqualTo(403);
  }

  @Test
  void theApproverReadsFactsWithDates() throws Exception {
    Login rider = rider();
    ready(decide(cashout(rider, 1000), PAID));
    jdbc.update(
        "update rider_profile set payout_kind = 'bank', account_number = '554433229012',"
            + " ifsc = 'HDFC0001234' where account_id = ?",
        rider.id());
    UUID cashout = cashout(rider, 6000);
    byHand(
        "update rider_cashout set payout_kind = 'bank', account_holder = 'Asha Rao',"
            + " account_number = '554433229012', ifsc = 'HDFC0001234', upi_id = null where id = ?",
        cashout);
    jdbc.update(
        "insert into rider_bank_change (id, account_id, state, new_kind, phone, changed_at,"
            + " decided_at) values (?, ?, 'confirmed', 'bank', '+91', now() - interval '2 days',"
            + " now())",
        UUID.randomUUID(),
        rider.id());
    String id = data(ask(cashout, finance)).path("id").asText();
    JsonNode sheet = read(APPROVALS + "/" + id, admin).path("sheet");
    assertThat(sheet.path("facts").toString())
        .contains("Asha Rao", "•••• 9012", "HDFC0001234", "Cash that the rider still holds")
        .doesNotContain("554433229012");
    assertThat(sheet.path("warnings").findValuesAsText("text"))
        .hasSize(2)
        .anySatisfy(line -> assertThat(line).contains("changed the bank details"))
        .anySatisfy(line -> assertThat(line).contains("which was ₹1,000.00"));
    assertThat(sheet.path("warnings").findValuesAsText("at")).doesNotContain("null");
    // A payment of the usual size has no such line.
    byHand(
        "update rider_cashout set amount = 5000 where status = 'paid' and account_id = ?",
        rider.id());
    assertThat(read(APPROVALS + "/" + id, admin).path("sheet").path("warnings")).hasSize(1);
  }

  // ---- rates

  @Test
  void riderRatesChangeOnlyWithASecondPerson() throws Exception {
    // The old way is gone. The rates below are still empty after it.
    assertThat(call("PUT", RATES, rates("30"), admin.token()).status()).isBetween(400, 499);
    String id =
        data(call("POST", RATES + "/approval", rates("30"), finance.token())).path("id").asText();
    assertThat(read(RATES, finance).path("perOrderRupees").isNull()).isTrue();
    assertThat(read(RATES, finance).path("approvalId").asText()).isEqualTo(id);
    JsonNode changes = read(APPROVALS + "/" + id, admin).path("sheet").path("changes");
    assertThat(changes.get(0).toString())
        .contains("For each order", "\"before\":null", "\"after\":\"30.00\"");
    assertThat(changes.get(2).path("before").asText()).isEqualTo("None");
    assertThat(changes.get(2).path("after").asText()).isEqualTo("5 orders: ₹50.00");
    ready(approve(id, admin));
    assertThat(read(RATES, finance).path("perOrderRupees").asText()).isEqualTo("30.00");
    assertThat(read(RATES, finance).path("approvalId").isNull()).isTrue();

    // Two decisions about the same rates: the second one was made for other rates.
    String next =
        data(call("POST", RATES + "/approval", rates("35"), finance.token())).path("id").asText();
    jdbc.update("update rider_work_rates set per_km_rupees = 9");
    assertThat(refused(approve(next, admin))).isEqualTo("This changed. Prepare it again.");
    assertThat(read(RATES, finance).path("perOrderRupees").asText()).isEqualTo("30.00");
    // An entry that stays the same is not listed.
    String third =
        data(call("POST", RATES + "/approval", rates("35"), finance.token())).path("id").asText();
    assertThat(read(APPROVALS + "/" + third, admin).path("sheet").path("changes")).hasSize(2);
    assertThat(read(APPROVALS + "/" + third, admin).path("earlier").size())
        .isGreaterThanOrEqualTo(2);
  }

  // ---- one admin only

  @Test
  void theOnlyAdminWaitsAndTheJobRunsTheAction() throws Exception { // 01, one admin only
    UUID cashout = cashout(rider(), 6000);
    alone(admin);
    // Without an address nobody would hear about it.
    assertThat(refused(ask(cashout, admin))).contains("Your account");
    assertThat(
            number("select count(*) from approval_request where target_id = ?", cashout.toString()))
        .isZero();
    String address = confirmed(admin);
    JsonNode receipt = data(ask(cashout, admin));
    String id = receipt.path("id").asText();
    assertThat(receipt.path("runsAt").asText()).isNotBlank();
    assertThat(text("select mark from staff_audit where approval_id = ?::uuid", id))
        .isEqualTo("single_admin");
    // The alert leaves with the request, not after the wait.
    assertThat(
            number(
                "select count(*) from send_log where email = ? and type = 'approval_only_admin'"
                    + " and record_id = ?",
                address,
                id))
        .isEqualTo(1);
    assertThat(approve(id, admin).status()).isEqualTo(403);

    older(id, "23 hours 50 minutes");
    approvals.tick();
    assertThat(state(id)).isEqualTo("waiting");
    older(id, "10 minutes");
    approvals.tick();
    assertThat(state(id)).isEqualTo("approved");
    assertThat(
            jdbc.queryForList(
                "select action || ' ' || mark || ' ' || coalesce(actor_account_id::text, 'system')"
                    + " from staff_audit where approval_id = ?::uuid and action <>"
                    + " 'approval.request' order by action",
                String.class,
                id))
        .containsExactly(
            "approval.approve single_admin system", "cashout.approve single_admin system");
    ready(payCashout(cashout, admin.token()));
  }

  @Test
  void theOnlyAdminCanCancelDuringTheWait() throws Exception { // 01, one admin only
    alone(admin);
    confirmed(admin);
    UUID cashout = cashout(rider(), 6000);
    String id = data(ask(cashout, admin)).path("id").asText();
    ready(call("POST", APPROVALS + "/" + id + "/withdraw", null, admin.token()));
    older(id, "25 hours");
    approvals.tick();
    assertThat(state(id)).isEqualTo("withdrawn");
    assertThat(refused(payCashout(cashout, admin.token()))).contains("second person");
  }

  @Test
  void aSecondAdminEndsTheException() throws Exception { // 01, one admin only
    alone(admin);
    confirmed(admin);
    String id = data(ask(cashout(rider(), 6000), admin)).path("id").asText();
    Login second = login("admin");
    older(id, "25 hours");
    approvals.tick();
    assertThat(state(id)).isEqualTo("waiting");
    assertThat(read(APPROVALS + "/" + id, second).path("request").path("runsAt").isNull()).isTrue();
    // It does not come back when the second admin leaves again.
    jdbc.update("update account set disabled = true where id = ?", second.id());
    approvals.tick();
    assertThat(state(id)).isEqualTo("waiting");
    jdbc.update("update account set disabled = false where id = ?", second.id());
    ready(approve(id, second));
    assertThat(
            text(
                "select single_admin::text from approval_request where id = ?::uuid and"
                    + " decided_by is not null",
                id))
        .isEqualTo("false");
  }

  @Test
  void theOnlyAdminDecidesForFinance() throws Exception { // 01, one admin only
    alone(admin);
    String id = data(ask(cashout(rider(), 6000), finance)).path("id").asText();
    assertThat(read(APPROVALS + "/" + id, admin).path("request").path("singleAdmin").asBoolean())
        .isFalse();
    ready(approve(id, admin));
  }

  @Test
  void theDatabaseLetsNobodyShortenTheWait() throws Exception { // 01, one admin only
    alone(admin);
    confirmed(admin);
    String id = data(ask(cashout(rider(), 6000), admin)).path("id").asText();
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "update approval_request set state = 'approved', decided_at = now()"
                        + " where id = ?::uuid",
                    id))
        .rootCause()
        .hasMessageContaining("approval_request_second_person");
  }

  @Test
  void aBrokenRequestDoesNotStopTheOthers() throws Exception { // 01, one admin only
    alone(admin);
    confirmed(admin);
    UUID gone = cashout(rider(), 6000);
    String broken = data(ask(gone, admin)).path("id").asText();
    String good = data(ask(cashout(rider(), 6000), admin)).path("id").asText();
    // The real job runs too, so the fault must be there before the wait is over.
    byHand("update rider_cashout set amount = 7000 where id = ?", gone);
    older(broken, "26 hours");
    older(good, "25 hours");
    approvals.tick();
    assertThat(state(broken)).isEqualTo("failed");
    assertThat(
            text(
                "select mark from staff_audit where approval_id = ?::uuid"
                    + " and action = 'approval.fail'",
                broken))
        .isEqualTo("system");
    assertThat(state(good)).isEqualTo("approved");
  }

  @Test
  void theAlertAlsoWorksForAnActionWithoutMoney() throws Exception { // 01, one admin only
    alone(admin);
    String address = confirmed(admin);
    data(call("POST", RATES + "/approval", rates("44"), admin.token()));
    assertThat(
            number(
                "select count(*) from send_log where email = ? and type = 'approval_only_admin'",
                address))
        .isEqualTo(1);
  }

  /** A later task that forgets its own check, or its action, finds out here. */
  @Test
  void theSharedPartChecksEveryRequest() throws Exception {
    Login rider = rider();
    UUID cashout = cashout(rider, 6000);
    Ask good = asked("cashout.pay", rider, cashout, Map.of("id", cashout));
    assertThatThrownBy(() -> as(platformStaff("support"), good))
        .hasMessage("This action is not allowed.");
    assertThatThrownBy(() -> as(finance, asked("no.action", rider, cashout, Map.of())))
        .hasMessage("No approval action has the type no.action");
    assertThatThrownBy(
            () -> as(finance, asked("cashout.pay", rider, cashout, Map.of("id", new Object()))))
        .hasMessage("The values of a request could not be saved");
  }

  private static Ask asked(String type, Login rider, UUID cashout, Object values) {
    return new Ask(
        type,
        new Target("cashout", cashout.toString()),
        new Receiver("rider", rider.id(), new BigDecimal("6000.00")),
        values,
        "Pay day");
  }

  private void as(Login person, Ask ask) {
    CurrentPrincipal.set(directory.load(person.id()));
    try {
      transactions.executeWithoutResult(state -> approvals.ask(ask));
    } finally {
      CurrentPrincipal.clear();
    }
  }

  // ---- bank details of a rider

  @Test
  void aNewUpiIdWaitsForACall() throws Exception { // 03 AC-7
    Login rider = rider();
    String address = "rider-" + UUID.randomUUID() + "@medmate.example";
    jdbc.update("update rider_profile set email = ? where account_id = ?", address, rider.id());
    String phone = text("select phone from account where id = ?", rider.id());
    jdbc.update("insert into rider_wallet values (?, 900, now())", rider.id());
    String early = requestCashout(rider, 100);

    // The thief changes the mail address in the same step.
    save(rider, Map.of("payoutKind", "upi", "upiId", "thief@upi", "email", "thief@x.example"));
    assertThat(
            jdbc.queryForMap(
                "select email, phone, state from send_log where record_id = ? and type ="
                    + " 'rider_bank_change' and channel = 'email'",
                rider.id().toString()))
        .containsEntry("email", address)
        .containsEntry("phone", phone);

    String late = requestCashout(rider, 200);
    assertThat(refused(decide(UUID.fromString(late), PAID))).contains("changed the bank details");
    assertThat(refused(ask(UUID.fromString(late), finance))).contains("changed the bank details");
    assertThat(cashoutRow(UUID.fromString(late)).path("bankHold").asText()).isEqualTo("waiting");
    // The one from before the change goes to the details it was asked with.
    ready(decide(UUID.fromString(early), PAID));
    // The rider sees what the app always showed.
    assertThat(read("/api/v1/rider/profile", rider).path("upiId").asText()).isEqualTo("thief@upi");

    JsonNode record = read("/api/v1/admin/riders/" + rider.id(), finance);
    assertThat(record.path("upiId").asText()).isEqualTo("la•••@upi");
    JsonNode change = record.path("bankChange");
    assertThat(change.path("phone").asText()).isEqualTo(phone);
    assertThat(change.path("first").asBoolean()).isFalse();
    assertThat(change.path("upiId").asText()).isEqualTo("th•••@upi");
    assertThat(change.path("sameLook").asBoolean()).isFalse();
    assertThat(numberOf(rider, "upiId")).isEqualTo("launch@upi");
    assertThat(numberOf(rider, "newUpiId")).isEqualTo("thief@upi");
    assertThat(
            read("/api/v1/admin/riders?status=bank_hold&size=100", finance)
                .path("riders")
                .findValuesAsText("accountId"))
        .contains(rider.id().toString());

    String path = bank(rider, change);
    Login compliance = platformStaff("compliance");
    assertThat(call("POST", path + "/confirm", WHY, compliance.token()).status()).isEqualTo(403);
    assertThat(call("POST", path + "/confirm", Map.of(), finance.token()).status()).isEqualTo(400);
    JsonNode confirmed =
        data(call("POST", path + "/confirm", Map.of("reason", "Rider said yes"), finance.token()));
    assertThat(confirmed.path("bankChange").isNull()).isTrue();
    ready(decide(UUID.fromString(late), PAID));
    assertThat(call("POST", path + "/refuse", WHY, finance.token()).status()).isEqualTo(409);
    assertThat(
            text(
                "select before_values::text || after_values::text from staff_audit"
                    + " where action = 'bank.confirm' and record_id = ?",
                rider.id().toString()))
        .contains("la•••@upi", "th•••@upi")
        .doesNotContain("launch@upi", "thief@upi");
  }

  /** The mail address goes first, the bank details a day later. */
  @Test
  void theReplacedAddressHearsOfTheNewDetails() throws Exception { // fix round 1, M5
    Login rider = rider();
    String first = "first-" + UUID.randomUUID() + "@medmate.example";
    String second = "second-" + UUID.randomUUID() + "@medmate.example";
    save(rider, Map.of("email", first));
    assertThat(told(rider, "rider_email_changed")).isEmpty();
    save(rider, Map.of("email", first.toUpperCase()));
    assertThat(told(rider, "rider_email_changed")).isEmpty();
    save(rider, Map.of("email", second));
    assertThat(told(rider, "rider_email_changed")).containsExactly(first);

    save(rider, Map.of("payoutKind", "upi", "upiId", "thief@upi"));
    assertThat(told(rider, "rider_bank_change")).containsExactlyInAnyOrder(first, second);
    JsonNode change = read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
    ready(call("POST", bank(rider, change) + "/refuse", WHY, finance.token()));
    assertThat(told(rider, "rider_bank_change")).hasSize(4);

    // After 7 days only the address in use gets the message.
    jdbc.update(
        "update send_log set at = at - interval '8 days' where record_id = ?",
        rider.id().toString());
    save(rider, Map.of("payoutKind", "upi", "upiId", "other@upi"));
    assertThat(
            jdbc.queryForList(
                "select email from send_log where record_id = ? and at > now() - interval '1 day'"
                    + " and channel = 'email'",
                String.class,
                rider.id().toString()))
        .containsExactly(second);
  }

  /** Otherwise a new account could make MedMate write to any address in the world. */
  @Test
  void aNewAccountCannotWriteToStrangers() throws Exception { // fix round 2, N2
    Login rider = login("rider");
    for (int at = 0; at < 3; at++) {
      save(rider, Map.of("email", "stranger-" + at + "@x.example"));
      save(rider, Map.of("payoutKind", "upi", "upiId", "mine" + at + "@upi"));
    }
    for (String status : List.of("pending", "rejected")) {
      jdbc.update(
          "update rider_profile set verification_status = ? where account_id = ?",
          status,
          rider.id());
      save(rider, Map.of("email", status + "@x.example"));
      save(rider, Map.of("payoutKind", "upi", "upiId", status + "@upi"));
    }
    assertThat(told(rider, "rider_email_changed")).isEmpty();
    assertThat(told(rider, "rider_bank_change")).isEmpty();
  }

  /**
   * Five in 15 minutes, as for the codes. The first owner of the account hears of it in any case.
   */
  @Test
  void anApprovedRiderSendsAFewMessagesOnly() throws Exception { // fix round 2, N2
    Login rider = rider();
    jdbc.update(
        "update rider_profile set email = 'first@x.example' where account_id = ?", rider.id());
    for (int at = 0; at < 8; at++) {
      save(rider, Map.of("email", "next-" + at + "@x.example"));
    }
    assertThat(told(rider, "rider_email_changed"))
        .hasSize(5)
        .contains("first@x.example", "next-3@x.example");
    assertThat(text("select email from rider_profile where account_id = ?", rider.id()))
        .isEqualTo("next-7@x.example");
    for (int at = 0; at < 8; at++) {
      save(rider, Map.of("payoutKind", "upi", "upiId", "other" + at + "@upi"));
    }
    // Each of the five messages goes to the address of now and to the five from before.
    assertThat(told(rider, "rider_bank_change")).hasSize(5 * 6);
    assertThat(number("select count(*) from rider_bank_change where account_id = ?", rider.id()))
        .isEqualTo(8);
  }

  private List<String> told(Login rider, String type) {
    return jdbc.queryForList(
        "select lower(email) from send_log where record_id = ? and type = ? and channel = 'email'",
        String.class,
        rider.id().toString(),
        type);
  }

  @Test
  void twoNumbersThatLookTheSameAreMarked() throws Exception { // fix round 1, I1
    Login rider = rider();
    save(rider, Map.of("payoutKind", "upi", "upiId", "lakshmi@upi"));
    JsonNode record = read("/api/v1/admin/riders/" + rider.id(), finance);
    assertThat(record.path("bankChange").path("upiId").asText()).isEqualTo("la•••@upi");
    assertThat(record.path("upiId").asText()).isEqualTo("la•••@upi");
    assertThat(record.path("bankChange").path("sameLook").asBoolean()).isTrue();
    // Only the name of the holder changed: the number is the same, so it is not marked.
    for (String holder : List.of("Asha Rao", "Asha R")) {
      save(
          rider,
          Map.of(
              "payoutKind", "bank",
              "accountHolder", holder,
              "accountNumber", "123456789012",
              "ifsc", "HDFC0001234"));
      JsonNode change = read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
      assertThat(change.path("sameLook").asBoolean()).isFalse();
      ready(call("POST", bank(rider, change) + "/confirm", WHY, finance.token()));
    }
  }

  @Test
  void theListOfBankChangesSaysSinceWhen() throws Exception { // fix round 1, Minor 11
    Login late = rider();
    Login early = rider();
    save(late, Map.of("payoutKind", "upi", "upiId", "new@upi"));
    save(early, Map.of("payoutKind", "upi", "upiId", "new@upi"));
    jdbc.update(
        "update rider_bank_change set changed_at = '2020-01-01T00:00:00Z' where account_id = ?",
        early.id());
    JsonNode rows = read("/api/v1/admin/riders?status=bank_hold&size=100", finance).path("riders");
    assertThat(rows.get(0).path("accountId").asText()).isEqualTo(early.id().toString());
    assertThat(rows.get(0).path("bankChangedAt").asText()).startsWith("2020-01-01T");
    assertThat(rows.findValuesAsText("bankChangedAt")).doesNotContain("null");
    jdbc.update("delete from rider_bank_change where account_id = ?", early.id());
  }

  // ---- an old value never comes back (fix round 1, C1)

  /** A refused account in the profile without a hold would be paid. */
  @Test
  void refusedDetailsStayAwayBesideARiderWhoGoesOffline() throws Exception { // 03 APR-7
    for (int round = 0; round < ROUNDS; round++) {
      Login rider = rider();
      save(rider, Map.of("payoutKind", "upi", "upiId", "thief@upi"));
      JsonNode change = read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
      beside(
          () -> ready(call("POST", bank(rider, change) + "/refuse", WHY, finance.token())),
          () -> offline(rider));
      assertThat(upi(rider)).isEqualTo("launch@upi");
    }
  }

  @Test
  void replacedDetailsStayAwayBesideARiderWhoGoesOffline() throws Exception { // 03 AC-7
    for (int round = 0; round < ROUNDS; round++) {
      Login rider = rider();
      save(rider, Map.of("payoutKind", "upi", "upiId", "thief@upi"));
      beside(
          () -> save(rider, Map.of("payoutKind", "upi", "upiId", "launch@upi")),
          () -> offline(rider));
      assertThat(upi(rider)).isEqualTo("launch@upi");
    }
  }

  @Test
  void confirmedDetailsStayBesideTheIdleSweep() throws Exception { // 03 AC-7
    for (int round = 0; round < ROUNDS; round++) {
      Login rider = rider();
      jdbc.update(
          "update shedlock set lock_until = now() - interval '1 minute' where name ="
              + " 'riderIdleSweep'");
      beside(
          () -> {
            save(rider, Map.of("payoutKind", "upi", "upiId", "new@upi"));
            JsonNode change =
                read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
            ready(call("POST", bank(rider, change) + "/confirm", WHY, finance.token()));
          },
          sweep::sweep);
      assertThat(upi(rider)).isEqualTo("new@upi");
      assertThat(
              number(
                  "select count(*) from rider_bank_change where account_id = ? and state ="
                      + " 'waiting'",
                  rider.id()))
          .isZero();
    }
  }

  private void offline(Login rider) {
    ready(call("POST", "/api/v1/rider/presence", Map.of("online", false), rider.token()));
  }

  private String upi(Login rider) {
    return text("select upi_id from rider_profile where account_id = ?", rider.id());
  }

  private void beside(Runnable one, Runnable other) throws Exception {
    AtomicInteger turn = new AtomicInteger();
    together(
        2,
        () -> {
          (turn.getAndIncrement() == 0 ? one : other).run();
          return new Reply(200, null);
        });
  }

  @Test
  void refusedDetailsAreTakenBack() throws Exception { // 03 APR-7
    Login rider = rider();
    jdbc.update("insert into rider_wallet values (?, 900, now())", rider.id());
    save(
        rider,
        Map.of(
            "payoutKind", "bank",
            "accountHolder", "Asha Rao",
            "accountNumber", "123456789012",
            "ifsc", "HDFC0001234"));
    // Both new numbers are encrypted in the database.
    assertThat(
            text(
                "select new_account_number from rider_bank_change where account_id = ?",
                rider.id()))
        .doesNotContain("123456789012");
    String late = requestCashout(rider, 200);
    JsonNode change = read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
    assertThat(change.path("accountNumber").asText()).isEqualTo("•••• 9012");
    assertThat(numberOf(rider, "newAccountNumber")).isEqualTo("123456789012");
    ready(call("POST", bank(rider, change) + "/refuse", WHY, finance.token()));
    JsonNode profile = read("/api/v1/rider/profile", rider);
    assertThat(profile.path("payoutKind").asText()).isEqualTo("upi");
    assertThat(profile.path("upiId").asText()).isEqualTo("launch@upi");
    assertThat(profile.path("accountNumber").isNull()).isTrue();
    // The cash-out would still go to the refused account, so it can only be rejected.
    assertThat(cashoutRow(UUID.fromString(late)).path("bankHold").asText()).isEqualTo("refused");
    assertThat(refused(decide(UUID.fromString(late), PAID))).contains("not confirmed");
    ready(decide(UUID.fromString(late), REJECTED));
    ready(decide(UUID.fromString(requestCashout(rider, 200)), PAID));
    assertThat(
            number(
                "select count(*) from send_log where record_id = ? and type = 'rider_bank_change'"
                    + " and channel = 'email'",
                rider.id().toString()))
        .isEqualTo(2);
    assertThat(call("POST", bank(rider, change) + "/confirm", WHY, finance.token()).status())
        .isEqualTo(409);
  }

  @Test
  void theFirstDetailsWaitToo() throws Exception { // 03 AC-7
    Login rider = rider();
    jdbc.update(
        "update rider_profile set payout_kind = null, upi_id = null, account_holder = null"
            + " where account_id = ?",
        rider.id());
    jdbc.update("insert into rider_wallet values (?, 900, now())", rider.id());
    save(rider, Map.of("name", "Asha Rao"));
    assertThat(read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange").isNull())
        .isTrue();
    save(rider, Map.of("payoutKind", "upi", "upiId", "first@upi", "payoutAccepted", "true"));
    UUID cashout = UUID.fromString(requestCashout(rider, 200));
    assertThat(refused(decide(cashout, PAID))).contains("changed the bank details");
    JsonNode change = read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange");
    assertThat(change.path("first").asBoolean()).isTrue();
    ready(call("POST", bank(rider, change) + "/refuse", WHY, finance.token()));
    assertThat(read("/api/v1/rider/profile", rider).path("payoutKind").isNull()).isTrue();
    assertThat(
            call("POST", "/api/v1/rider/wallet/cashout", Map.of("amount", 10), rider.token())
                .status())
        .isEqualTo(400);
    assertThat(
            call(
                    "POST",
                    "/api/v1/admin/riders/"
                        + rider.id()
                        + "/bank-change/"
                        + UUID.randomUUID()
                        + "/confirm",
                    WHY,
                    finance.token())
                .status())
        .isEqualTo(404);
  }

  @Test
  void theConfirmedDetailsStayTheOldOnesThroughManyChanges() throws Exception {
    Login rider = rider();
    save(rider, Map.of("payoutKind", "upi", "upiId", "second@upi"));
    save(rider, Map.of("payoutKind", "upi", "upiId", "third@upi"));
    assertThat(numberOf(rider, "upiId")).isEqualTo("launch@upi");
    assertThat(numberOf(rider, "newUpiId")).isEqualTo("third@upi");
    assertThat(
            number(
                "select count(*) from rider_bank_change where account_id = ? and state = 'waiting'",
                rider.id()))
        .isEqualTo(1);
    // The same details again are no change.
    save(rider, Map.of("payoutKind", "upi", "upiId", "third@upi"));
    assertThat(number("select count(*) from rider_bank_change where account_id = ?", rider.id()))
        .isEqualTo(2);
    // The rider types the confirmed ones again, so there is nothing to call about.
    save(rider, Map.of("payoutKind", "upi", "upiId", "launch@upi"));
    assertThat(read("/api/v1/admin/riders/" + rider.id(), finance).path("bankChange").isNull())
        .isTrue();
  }

  @Test
  void aCashoutBesideAChangeKeepsDetailsAndHoldTogether() throws Exception { // 03 AC-7
    for (int round = 0; round < 8; round++) {
      Login rider = rider();
      jdbc.update("insert into rider_wallet values (?, 900, now())", rider.id());
      AtomicInteger turn = new AtomicInteger();
      together(
          2,
          () -> {
            if (turn.getAndIncrement() == 0) {
              save(rider, Map.of("payoutKind", "upi", "upiId", "thief@upi"));
              return new Reply(200, null);
            }
            return call(
                "POST", "/api/v1/rider/wallet/cashout", Map.of("amount", 100), rider.token());
          });
      Map<String, Object> row =
          jdbc.queryForMap(
              "select upi_id, bank_change_id from rider_cashout where account_id = ?", rider.id());
      assertThat(row.get("bank_change_id") != null)
          .isEqualTo("thief@upi".equals(row.get("upi_id")));
    }
  }

  // ---- reason codes

  @Test
  void theCustomerNeverReadsTheCodeOrTheNote() throws Exception { // 03 AC-9
    Login customer = login("customer");
    Login owner = login("pharmacy");
    Login rider = rider();
    UUID shop = pharmacy(owner.id());
    UUID order = placed(customer.id(), rider.id(), shop, "RIDER_ASSIGNED", stock(shop, 5), 1, "15");
    String path = "/api/v1/admin/orders/" + order + "/cancel";
    for (Map<String, Object> bad :
        List.<Map<String, Object>>of(
            Map.of("reason", "Fraud"),
            Map.of("reasonCode", "misuse"),
            Map.of("reasonCode", "other", "note", "too short"),
            Map.of("reasonCode", "other", "note", "  "),
            Map.of("reasonCode", "other"),
            Map.of("reasonCode", "shop_silent", "note", "x".repeat(501)))) {
      assertThat(call("POST", path, bad, admin.token()).status()).isEqualTo(400);
    }
    ready(
        call(
            "POST",
            path,
            Map.of("reasonCode", "suspected_fraud", "note", "Same card as Ravi"),
            admin.token()));
    for (Reply reply :
        List.of(
            call("GET", "/api/v1/customer/orders/" + order, null, customer.token()),
            call("GET", "/api/v1/customer/orders", null, customer.token()),
            call("GET", "/api/v1/pharmacy/online-orders", null, owner.token()),
            call("GET", "/api/v1/customer/notifications", null, customer.token()))) {
      assertThat(reply.body().toString()).doesNotContain("fraud", "Ravi", "reasonCode");
    }
    assertThat(
            call("GET", "/api/v1/customer/orders/" + order, null, customer.token())
                .body()
                .toString())
        .contains("We could not complete this order.");
    assertThat(
            jdbc.queryForMap(
                "select reason_code, reason from staff_audit where record_id = ?",
                order.toString()))
        .containsEntry("reason_code", "suspected_fraud")
        .containsEntry("reason", "Same card as Ravi");
  }

  @Test
  void aNewRiderSearchDoesNotShowOurReason() throws Exception { // 03 AC-9
    Login customer = login("customer");
    UUID shop = pharmacy(login("pharmacy").id());
    UUID order =
        placed(customer.id(), rider().id(), shop, "RIDER_ASSIGNED", stock(shop, 5), 1, "15");
    ready(
        call(
            "POST",
            "/api/v1/admin/orders/" + order + "/reassign",
            Map.of("reason", "Ravi was drunk"),
            admin.token()));
    assertThat(
            call("GET", "/api/v1/customer/orders/" + order, null, customer.token())
                .body()
                .toString())
        .contains("We are looking for another rider.")
        .doesNotContain("Ravi");
  }

  @Test
  void aStoppedRiderReadsAFixedSentence() throws Exception {
    Login rider = rider();
    String path = "/api/v1/admin/riders/" + rider.id() + "/review";
    assertThat(
            call(
                    "POST",
                    path,
                    Map.of("decision", "reject", "comment", "He is a thief"),
                    admin.token())
                .status())
        .isEqualTo(400);
    ready(
        call(
            "POST",
            path,
            Map.of("decision", "reject", "reasonCode", "fraud", "comment", "He is a thief"),
            admin.token()));
    assertThat(read("/api/v1/rider/profile", rider).path("reviewComment").asText())
        .isEqualTo("MedMate has stopped your account. Contact MedMate support.");
    assertThat(
            text(
                "select reason_code from staff_audit where record_id = ? and action ="
                    + " 'rider.reject'",
                rider.id().toString()))
        .isEqualTo("fraud");
  }

  @Test
  void theAppGetsTheListOfReasons() throws Exception {
    JsonNode areas = read("/api/v1/admin/reason-codes", platformStaff("pharmacist"));
    Map<String, List<String>> codes = new HashMap<>();
    areas.forEach(
        area -> codes.put(area.path("area").asText(), area.path("codes").findValuesAsText("code")));
    assertThat(codes.get("staff_removal"))
        .containsExactly("left", "role_changed", "lost_phone", "misuse", "other");
    // The dialog shows what the customer reads.
    assertThat(areas.get(0).path("codes").get(1).path("told").asText())
        .isEqualTo("The pharmacy could not confirm this order.");
    assertThat(areas.get(1).path("codes").get(0).path("told").isNull()).isTrue();
    assertThat(codes.values()).allSatisfy(list -> assertThat(list).endsWith("other"));
    assertThat(call("GET", "/api/v1/admin/reason-codes", null, login("customer").token()).status())
        .isEqualTo(403);
  }

  // ---- helpers

  private JsonNode data(Reply reply) {
    ready(reply);
    return reply.body().path("data");
  }

  private JsonNode why(String type, UUID receiver, String amount, Login person) {
    return read(
        APPROVALS
            + "/why?type="
            + type
            + (receiver == null ? "" : "&receiverId=" + receiver + "&amount=" + amount),
        person);
  }

  private JsonNode read(String path, Login person) {
    return data(call("GET", path, null, person.token()));
  }

  private static String refused(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(409);
    return reply.body().path("message").asText();
  }

  private String state(String id) {
    return text("select state from approval_request where id = ?::uuid", id);
  }

  private Reply approve(String id, Login person) {
    return call("POST", APPROVALS + "/" + id + "/approve", null, person.token());
  }

  private Reply ask(UUID cashout, Login person) {
    return call("POST", CASHOUTS + "/" + cashout + "/approval", WHY, person.token());
  }

  private Reply again(String payment) {
    return call("POST", PAYOUTS + "/payments/" + payment + "/approval", WHY, finance.token());
  }

  private Reply sent(String payment) {
    return call("POST", PAYOUTS + "/payments/" + payment + "/sent", null, finance.token());
  }

  private Reply decide(UUID cashout, Map<String, Object> decision) {
    return decision == PAID ? payCashout(cashout, finance.token()) : step(cashout, decision);
  }

  private Reply step(UUID cashout, Map<String, Object> decision) {
    return call("POST", CASHOUTS + "/" + cashout, decision, finance.token());
  }

  private void older(String id, String time) {
    jdbc.update(
        "update approval_request set asked_at = asked_at - ?::interval where id = ?::uuid",
        time,
        id);
  }

  /** All other admins of the shared database are away until the test ends. */
  private void alone(Login person) {
    away.addAll(
        jdbc.queryForList(
            "update account set disabled = true where account_type = 'admin' and disabled = false"
                + " and id <> ? returning id",
            UUID.class,
            person.id()));
  }

  private String confirmed(Login person) {
    String address = "admin-" + UUID.randomUUID() + "@medmate.example";
    jdbc.update("update account set email = ? where id = ?", address, person.id());
    return address;
  }

  private JsonNode paymentRow(String payment) {
    return read(PAYOUTS + "/payments/" + payment, finance).path("payment");
  }

  private JsonNode cashoutRow(UUID cashout) {
    return read(CASHOUTS + "/" + cashout, finance).path("cashout");
  }

  private static Map<String, Object> rates(String perOrder) {
    return Map.of(
        "perOrderRupees",
        perOrder,
        "perKmRupees",
        "4",
        "dailyBonuses",
        List.of(Map.of("orderCount", 5, "bonusRupees", 50)),
        "reason",
        "Fuel costs more");
  }

  private UUID cashout(Login rider, int rupees) {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into rider_wallet values (?, 0, now()) on conflict do nothing", rider.id());
    jdbc.update(
        "insert into rider_cashout (id, account_id, amount, status, payout_kind, upi_id,"
            + " created_at) values (?, ?, ?, 'requested', 'upi', ?, now())",
        id,
        rider.id(),
        rupees,
        receiver(rider));
    return id;
  }

  private String requestCashout(Login rider, int rupees) {
    return data(call(
            "POST", "/api/v1/rider/wallet/cashout", Map.of("amount", rupees), rider.token()))
        .path("id")
        .asText();
  }

  /** What the rider app sends. The route only turns the form into these fields. */
  private void save(Login rider, Map<String, String> fields) {
    CurrentPrincipal.set(new Principal(rider.id(), AccountKind.RIDER, null));
    try {
      profiles.save(new RiderForm(fields, null, null, null, null));
    } finally {
      CurrentPrincipal.clear();
    }
  }

  private static String bank(Login rider, JsonNode change) {
    return "/api/v1/admin/riders/" + rider.id() + "/bank-change/" + change.path("id").asText();
  }

  private String numberOf(Login rider, String field) {
    return data(call(
            "POST",
            "/api/v1/admin/riders/" + rider.id() + "/number",
            Map.of("field", field, "reason", "To call the rider"),
            finance.token()))
        .path("value")
        .asText();
  }
}
