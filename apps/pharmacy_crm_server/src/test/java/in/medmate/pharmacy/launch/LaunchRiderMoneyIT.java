package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** The cash that riders hold, what they owe, and their cash-outs (13-rider-cash.md). */
class LaunchRiderMoneyIT extends LaunchIT {

  private static final String RIDERS = "/api/v1/admin/riders/";
  private static final String CASHOUTS = "/api/v1/admin/rider-cashouts";
  private static final String PHOTO = "\u0089PNG\r\n\u001a\n";
  private static final Map<String, Object> SENT = Map.of("decision", "sent");
  private static final Map<String, Object> REJECT =
      Map.of("decision", "rejected", "reasonCode", "cash_first");
  private static final Map<String, Object> FAILED =
      Map.of("decision", "failed", "reasonCode", "transfer_failed");
  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  @MockitoSpyBean private Notices notices;
  @Autowired private RiderCash cash;

  private Login admin;
  private Login finance;

  @BeforeEach
  void people() throws Exception {
    admin = login("admin");
    finance = platformStaff("finance");
  }

  // ---- cash held

  @Test
  void aDepositSettlesTheCashAndTheRiderReadsTheReceipt() throws Exception { // 13 AC-1
    Login rider = rider();
    collected(rider, "3450");
    JsonNode deposit = data(deposit(rider, "3450", "k", finance.token()));
    assertThat(deposit.path("held").asText()).isEqualTo("0.00");
    JsonNode mine = read("/api/v1/rider/cash", rider);
    assertThat(mine.path("held").asText()).isEqualTo("0.00");
    JsonNode entry = mine.path("entries").get(0);
    assertThat(entry.path("receipt").asText()).isEqualTo(deposit.path("receipt").asText());
    assertThat(entry.path("text").asText())
        .contains("₹3,450", "in cash", deposit.path("receipt").asText(), "You now hold ₹0");
    // The fields that the released app reads are all there.
    assertThat(entry.path("kind").asText()).isEqualTo("deposited");
    assertThat(entry.path("amount").asText()).isEqualTo("-3450.00");
    told(rider, "rider_cash", entry.path("text").asText());
    assertThat(account(rider).path("rider").path("lastDepositAt").isNull()).isFalse();
  }

  @Test
  void aBankDepositNeedsAReferenceThatNobodyUsedBefore() throws Exception {
    Login rider = rider();
    Login other = rider();
    collected(rider, "1000");
    collected(other, "1000");
    assertThat(handIn(rider, "cash-deposits", "100", "bank", " ", null).status()).isEqualTo(400);
    assertThat(handIn(rider, "cash-deposits", "100", "card", "X1234", null).status())
        .isEqualTo(400);
    assertThat(handIn(rider, "cash-deposits", "0", "cash", "", null).status()).isEqualTo(400);
    assertThat(handIn(rider, "cash-deposits", "-5", "cash", "", null).status()).isEqualTo(400);
    assertThat(handIn(rider, "cash-deposits", "1000.01", "cash", "", null).status()).isEqualTo(400);
    String reference = "UPI " + UUID.randomUUID();
    JsonNode first = data(handIn(rider, "cash-deposits", "400", "upi", reference, null));
    assertThat(account(rider).path("entries").get(0).path("reference").asText())
        .isEqualTo(reference);
    assertThat(refused(handIn(other, "cash-deposits", "400", "bank", reference, null)))
        .contains("used before");
    // Written in another way it is still the same transfer.
    String same = reference.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
    assertThat(handIn(other, "cash-deposits", "400", "bank", same, null).status()).isEqualTo(409);

    // It was the wrong rider: taken back there, and recorded here with the same reference.
    ready(correct(rider, first.path("entryId").asText(), "400", finance));
    ready(handIn(other, "cash-deposits", "400", "bank", reference, null));
    assertThat(sums(rider)).isEqualTo("1000.00 0.00");
    assertThat(sums(other)).isEqualTo("600.00 0.00");
    // The first deposit cannot come back beside the second one.
    String correction = account(rider).path("entries").get(0).path("id").asText();
    assertThat(refused(correct(rider, correction, "400", finance))).contains("Another deposit");

    // Nobody else used this one, so a wrong correction can be taken back.
    String mine = "UPI " + UUID.randomUUID();
    String entry =
        data(handIn(rider, "cash-deposits", "10", "upi", mine, null)).path("entryId").asText();
    ready(correct(rider, entry, "10", finance));
    ready(correct(rider, newest(rider), "10", finance));
    assertThat(sums(rider)).isEqualTo("990.00 0.00");
  }

  @Test
  void aCashOutReferenceIsNoDeposit() throws Exception {
    Login rider = rider();
    wallet(rider, 100);
    collected(rider, "50");
    UUID cashout = requested(rider, 50);
    ready(payCashout(cashout, finance.token()));
    assertThat(handIn(rider, "cash-deposits", "50", "bank", "UTR " + cashout, null).status())
        .isEqualTo(409);
  }

  @Test
  void aCorrectionShowsBothEntries() throws Exception { // 13 AC-4
    Login rider = rider();
    collected(rider, "5000");
    String entry = data(deposit(rider, "4500", "typed", finance.token())).path("entryId").asText();
    assertThat(sums(rider)).isEqualTo("500.00 0.00");
    assertThat(correct(rider, entry, "4500.01", finance).status()).isEqualTo(400);
    ready(correct(rider, entry, "4050", finance));
    assertThat(sums(rider)).isEqualTo("4550.00 0.00");
    JsonNode rows = account(rider).path("entries");
    assertThat(rows).hasSize(3);
    assertThat(rows.get(0).path("correctsId").asText()).isEqualTo(entry);
    assertThat(rows.get(0).path("amount").asText()).isEqualTo("4050.00");
    assertThat(rows.get(0).path("reason").asText()).isEqualTo("The amount was typed wrong");
    assertThat(rows.get(1).path("amount").asText()).isEqualTo("-4500.00");
    assertThat(rows.get(1).path("left").asText()).isEqualTo("450.00");
    // The running balance.
    assertThat(rows.findValuesAsText("heldAfter")).containsExactly("4550.00", "500.00", "5000.00");
    // Never more than the entry, and a collection is not corrected here.
    assertThat(correct(rider, entry, "450.01", finance).status()).isEqualTo(400);
    String collection = rows.get(2).path("id").asText();
    assertThat(correct(rider, collection, "1", finance).status()).isEqualTo(400);
    // A correction can be wrong too. Then its part of the deposit is free again.
    ready(correct(rider, rows.get(0).path("id").asText(), "50", finance));
    assertThat(sums(rider)).isEqualTo("4500.00 0.00");
    assertThat(account(rider).path("entries").get(2).path("left").asText()).isEqualTo("500.00");
    assertThat(read("/api/v1/rider/cash", rider).path("entries").get(1).path("text").asText())
        .contains("corrected receipt", "₹4,050");
    // The entry of one rider is not the entry of another one.
    assertThat(correct(rider(), entry, "1", finance).status()).isEqualTo(404);
  }

  @Test
  void aCorrectionIsRecordedOnceAndNeverGoesBelowZero() throws Exception {
    Login rider = rider();
    collected(rider, "100");
    String entry = data(deposit(rider, "100", "k", finance.token())).path("entryId").asText();
    // The same form twice, because the first answer was lost.
    for (int at = 0; at < 2; at++) {
      ready(
          call(
              "POST",
              RIDERS + rider.id() + "/cash/" + entry + "/corrections",
              Map.of("amount", "30", "reasonCode", "typed_wrong"),
              finance.token(),
              "Idempotency-Key",
              "same"));
    }
    assertThat(sums(rider)).isEqualTo("30.00 0.00");
    String correction = newest(rider);
    ready(deposit(rider, "20", "next", finance.token()));
    // The rider holds 10 now, so the 30 of the correction cannot be taken back.
    assertThat(correct(rider, correction, "30", finance).status()).isEqualTo(400);
    ready(correct(rider, correction, "10", finance));
    assertThat(sums(rider)).isEqualTo("0.00 0.00");
  }

  @Test
  void aCorrectionNeverLeavesADebtBelowZero() throws Exception {
    Login rider = rider();
    collected(rider, "100");
    String request = data(shortage(rider, "100", finance)).path("id").asText();
    ready(approve(request, admin));
    String entry = newest(rider);
    assertThat(account(rider).path("rider").path("lastRepaymentAt").isNull()).isTrue();
    ready(handIn(rider, "cash-repayments", "80", "cash", "", null));
    assertThat(account(rider).path("rider").path("lastRepaymentAt").isNull()).isFalse();
    assertThat(sums(rider)).isEqualTo("0.00 20.00");
    // The rider paid 80 of the 100 back, so only 20 of the missing cash can be taken back.
    assertThat(correct(rider, entry, "20.01", finance).status()).isEqualTo(400);
    assertThat(sums(rider)).isEqualTo("0.00 20.00");
    ready(correct(rider, entry, "20", finance));
    assertThat(sums(rider)).isEqualTo("20.00 0.00");
  }

  @Test
  void aCorrectionAboveTheLimitNeedsASecondPerson() throws Exception {
    Login rider = rider();
    collected(rider, "9000");
    String entry = data(deposit(rider, "9000", "k", finance.token())).path("entryId").asText();
    assertThat(data(correct(rider, entry, "3000", finance)).isNull()).isTrue();
    // The two together are above 5,000 rupees.
    String request = data(correct(rider, entry, "2500", finance)).path("id").asText();
    assertThat(request).isNotBlank();
    namesTheRider(request, rider);
    assertThat(sums(rider)).isEqualTo("3000.00 0.00");
    assertThat(approve(request, finance).status()).isBetween(403, 409);
    ready(approve(request, admin));
    assertThat(sums(rider)).isEqualTo("5500.00 0.00");
    JsonNode corrected = account(rider).path("entries").get(0);
    assertThat(corrected.path("approvalId").asText()).isEqualTo(request);
    // Finance asked, so finance can open the request.
    assertThat(corrected.path("mine").asBoolean()).isTrue();
    assertThat(
            read(RIDERS + rider.id() + "/cash", admin)
                .path("entries")
                .get(0)
                .path("mine")
                .asBoolean())
        .isFalse();
  }

  /** The admin agreed to a correction that was right when somebody asked for it. */
  @Test
  void aCorrectionIsCheckedAgainWhenItIsApproved() throws Exception {
    Login rider = rider();
    collected(rider, "9000");
    ready(approve(data(shortage(rider, "9000", finance)).path("id").asText(), admin));
    String request = data(correct(rider, newest(rider), "8000", finance)).path("id").asText();
    ready(handIn(rider, "cash-repayments", "5000", "cash", "", null));
    assertThat(refused(approve(request, admin))).contains("The rider owes only ₹4,000.00 now.");
    assertThat(sums(rider)).isEqualTo("0.00 4000.00");

    // A small correction of the same entry in between. The large one was asked for without it.
    collected(rider, "9000");
    String entry = data(deposit(rider, "9000", "k", finance.token())).path("entryId").asText();
    request = data(correct(rider, entry, "6000", finance)).path("id").asText();
    assertThat(data(correct(rider, entry, "2000", finance)).isNull()).isTrue();
    assertThat(refused(approve(request, admin))).isEqualTo("This changed. Prepare it again.");
    assertThat(sums(rider)).isEqualTo("2000.00 4000.00");
  }

  /** The page of the rider says what waits, so that nobody asks twice or believes the old sum. */
  @Test
  void thePageOfTheRiderShowsWhatWaits() throws Exception {
    Login rider = rider();
    collected(rider, "9000");
    assertThat(account(rider).path("waiting")).isEmpty();
    String entry = data(deposit(rider, "8000", "k", finance.token())).path("entryId").asText();
    String correction = data(correct(rider, entry, "7000", finance)).path("id").asText();
    String shortage = data(shortage(rider, "400", admin)).path("id").asText();
    JsonNode waiting = account(rider).path("waiting");
    assertThat(waiting.findValuesAsText("id")).containsExactly(shortage, correction);
    assertThat(waiting.findValuesAsText("kind")).containsExactly("shortage", "correction");
    assertThat(waiting.findValuesAsText("amount")).containsExactly("400.00", "7000.00");
    // Finance opens only what finance asked for.
    assertThat(waiting.findValuesAsText("mine")).containsExactly("false", "true");
    ready(approve(correction, admin));
    assertThat(account(rider).path("waiting")).hasSize(1);
  }

  /** A form that comes again with other values is another entry. Silence would lose it. */
  @Test
  void aKeyBelongsToOneEntry() throws Exception {
    Login rider = rider();
    collected(rider, "1000");
    String entry = data(deposit(rider, "100", "k", finance.token())).path("entryId").asText();
    String again = "used for something else";
    assertThat(data(deposit(rider, "100.0", "k", finance.token())).path("entryId").asText())
        .isEqualTo(entry);
    assertThat(refused(deposit(rider, "200", "k", finance.token()))).contains(again);
    String key = UUID.randomUUID().toString();
    String reference = "UTR " + key;
    ready(bank(rider, "300", reference, key));
    ready(bank(rider, "300", reference.replace(" ", ""), key));
    assertThat(refused(bank(rider, "300", "UTR 2" + key, key))).contains(again);
    assertThat(refused(handedIn(rider, "upi", "300", reference, key))).contains(again);
    ready(correction(rider, entry, "30", "c"));
    ready(correction(rider, entry, "30", "c"));
    assertThat(refused(correction(rider, entry, "40", "c"))).contains(again);
    assertThat(refused(correction(rider, newest(rider), "30", "c"))).contains(again);
    // The key of a deposit is no key of a correction.
    assertThat(refused(correction(rider, entry, "100", "k"))).contains(again);
    assertThat(sums(rider)).isEqualTo("630.00 0.00");
  }

  private Reply bank(Login rider, String amount, String reference, String key) {
    return handedIn(rider, "bank", amount, reference, key);
  }

  private Reply handedIn(Login rider, String method, String amount, String reference, String key) {
    return form(
        RIDERS + rider.id() + "/cash-deposits",
        Map.of("amount", amount, "method", method, "reference", reference),
        null,
        finance.token(),
        "Idempotency-Key",
        key);
  }

  private Reply correction(Login rider, String entry, String amount, String key) {
    return call(
        "POST",
        RIDERS + rider.id() + "/cash/" + entry + "/corrections",
        Map.of("amount", amount, "reasonCode", "typed_wrong"),
        finance.token(),
        "Idempotency-Key",
        key);
  }

  @Test
  void onlyARiderHasThisPage() throws Exception {
    UUID customer = login("customer").id();
    for (String path : List.of("/cash", "/cash/statement")) {
      assertThat(call("GET", RIDERS + customer + path, null, finance.token()).status())
          .as(path)
          .isEqualTo(404);
    }
    assertThat(
            form(
                    RIDERS + customer + "/cash-deposits",
                    Map.of("amount", "10", "method", "cash"),
                    null,
                    finance.token(),
                    "Idempotency-Key",
                    "k")
                .status())
        .isEqualTo(404);
    assertThat(number("select count(*) from rider_wallet where account_id = ?", customer)).isZero();
  }

  @Test
  void aShortageMovesTheCashToTheDebt() throws Exception { // 13 AC-9, AC-10, AC-11
    Login rider = rider();
    wallet(rider, 2000);
    collected(rider, "3000");
    assertThat(shortage(rider, "3000.01", admin).status()).isEqualTo(400);
    String request = data(shortage(rider, "3000", admin)).path("id").asText();
    assertThat(sums(rider)).isEqualTo("3000.00 0.00");
    namesTheRider(request, rider);
    // The person who asked cannot agree.
    assertThat(approve(request, admin).status()).isBetween(403, 409);
    assertThat(sums(rider)).isEqualTo("3000.00 0.00");
    ready(approve(request, login("admin")));
    assertThat(sums(rider)).isEqualTo("0.00 3000.00");
    JsonNode mine = read("/api/v1/rider/cash", rider);
    assertThat(mine.path("owed").asText()).isEqualTo("3000.00");
    assertThat(mine.path("entries").get(0).path("text").asText())
        .contains("₹3,000", "missing", "owe ₹3,000", "Contact MedMate support");

    // Held plus owed counts, so the 2,000 rupees of pay stay here.
    Reply asked = cashout(rider, 1);
    assertThat(asked.status()).isEqualTo(400);
    assertThat(asked.body().path("message").asText()).contains("what you owe MedMate");

    assertThat(handIn(rider, "cash-repayments", "3000.01", "cash", "", null).status())
        .isEqualTo(400);
    ready(handIn(rider, "cash-repayments", "1000", "cash", "", null));
    assertThat(sums(rider)).isEqualTo("0.00 2000.00");
    assertThat(cashout(rider, 1).status()).isEqualTo(400);
    ready(handIn(rider, "cash-repayments", "1999.50", "cash", "", null));
    // Half a rupee is left, so one whole rupee stays.
    assertThat(cashout(rider, 2000).status()).isEqualTo(400);
    ready(cashout(rider, 1999));
  }

  @Test
  void theLateListReadsTheOldestCollectionThatIsNotSettled() throws Exception { // 13 AC-7
    Login late = rider();
    Login settled = rider();
    for (Login rider : List.of(late, settled)) {
      collectedAgo(rider, "100", 25);
      collectedAgo(rider, "200", 23);
    }
    // A deposit settles the oldest collection first.
    ready(deposit(settled, "100", "k", finance.token()));
    ready(deposit(late, "99.99", "k", finance.token()));
    assertThat(lateIds()).contains(late.id().toString()).doesNotContain(settled.id().toString());
    JsonNode row = account(late).path("rider");
    assertThat(row.path("late").asBoolean()).isTrue();
    assertThat(row.path("held").asText()).isEqualTo("200.01");
    assertThat(account(settled).path("rider").path("late").asBoolean()).isFalse();
    // Everybody with cash is in the other list, and each page has its own part of it.
    JsonNode all = read("/api/v1/admin/rider-cash?size=1", finance);
    assertThat(all.path("riders")).hasSize(1);
    assertThat(all.path("total").asInt()).isGreaterThan(1);
    assertThat(all.path("lateHours").asInt()).isEqualTo(24);
    jdbc.update("update rider_profile set name = 'Zed %_ Rao' where account_id = ?", settled.id());
    assertThat(
            read("/api/v1/admin/rider-cash?q=%25_%20rao", finance)
                .path("riders")
                .findValuesAsText("accountId"))
        .containsExactly(settled.id().toString());
  }

  @Test
  void onlyFinanceMovesMoney() throws Exception { // 13 AC-6
    Login rider = rider();
    wallet(rider, 100);
    collected(rider, "50");
    String entry = data(deposit(rider, "10", "k", finance.token())).path("entryId").asText();
    UUID cashout = requested(rider, 10);
    Login compliance = platformStaff("compliance");
    Login support = platformStaff("support");
    for (Login person : List.of(compliance, support, rider)) {
      String token = person.token();
      assertThat(deposit(rider, "10", "x", token).status()).isEqualTo(403);
      assertThat(
              form(
                      RIDERS + rider.id() + "/cash-repayments",
                      Map.of("amount", "1", "method", "cash"),
                      null,
                      token,
                      "Idempotency-Key",
                      "x")
                  .status())
          .isEqualTo(403);
      assertThat(correct(rider, entry, "1", person).status()).isEqualTo(403);
      assertThat(shortage(rider, "1", person).status()).isEqualTo(403);
      assertThat(step(cashout, SENT, person).status()).isEqualTo(403);
      int reads = person == compliance ? 200 : 403;
      for (String path :
          List.of(
              "/api/v1/admin/rider-cash",
              RIDERS + rider.id() + "/cash",
              RIDERS + rider.id() + "/cash/statement",
              CASHOUTS,
              CASHOUTS + "/" + cashout)) {
        assertThat(call("GET", path, null, token).status()).as(path).isEqualTo(reads);
      }
    }
    assertThat(sums(rider)).isEqualTo("40.00 0.00");
  }

  @Test
  void aPhotoStaysPrivate() throws Exception {
    Login rider = rider();
    collected(rider, "50");
    assertThat(handIn(rider, "cash-deposits", "50", "cash", "", "no picture").status())
        .isEqualTo(400);
    JsonNode deposit = data(handIn(rider, "cash-deposits", "50", "cash", "", PHOTO));
    JsonNode row = account(rider).path("entries").get(0);
    assertThat(row.path("photo").asBoolean()).isTrue();
    assertThat(account(rider).toString()).doesNotContain("cash-photo");
    String path = RIDERS + rider.id() + "/cash/" + deposit.path("entryId").asText() + "/photo";
    assertThat(raw(path, finance.token())).isEqualTo(200);
    assertThat(raw(path, rider.token())).isEqualTo(403);
    String none = account(rider).path("entries").get(1).path("id").asText();
    assertThat(raw(RIDERS + rider.id() + "/cash/" + none + "/photo", finance.token()))
        .isEqualTo(404);
  }

  @Test
  void aRepeatedFormKeepsOnePhotoAndOneEntry() throws Exception {
    Login rider = rider();
    collected(rider, "50");
    String first = data(handIn(rider, "cash-deposits", "same", PHOTO)).path("entryId").asText();
    String second = data(handIn(rider, "cash-deposits", "same", PHOTO)).path("entryId").asText();
    assertThat(second).isEqualTo(first);
    assertThat(sums(rider)).isEqualTo("40.00 0.00");
    assertThat(raw(RIDERS + rider.id() + "/cash/" + first + "/photo", finance.token()))
        .isEqualTo(200);
    // A key belongs to one kind of form.
    assertThat(handIn(rider, "cash-repayments", "same", null).status()).isEqualTo(409);
  }

  @Test
  void theDatabaseRefusesEveryOtherWay() throws Exception {
    Login rider = rider();
    wallet(rider, 500);
    collected(rider, "100");
    ready(deposit(rider, "100", "k", finance.token()));
    UUID cashout = requested(rider, 100);
    refusedByDatabase("update rider_cash_entry set amount = -1 where account_id = ?", rider.id());
    refusedByDatabase("delete from rider_cash_entry where account_id = ?", rider.id());
    refusedByDatabase("update rider_wallet_entry set amount = 1 where account_id = ?", rider.id());
    refusedByDatabase("delete from rider_wallet_entry where account_id = ?", rider.id());
    refusedByDatabase("update rider_cashout set amount = 1 where id = ?", cashout);
    refusedByDatabase("delete from rider_cashout where id = ?", cashout);
    refusedByDatabase("update rider_cashout set status = 'paid' where id = ?", cashout);
    refusedByDatabase("update rider_cashout set status = 'rejected' where id = ?", cashout);
    ready(step(cashout, REJECT, finance));
    refusedByDatabase("update rider_cashout set status = 'sent' where id = ?", cashout);
    // A transfer comes back once, whatever the code does.
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into rider_wallet_entry (id, account_id, amount, kind, cashout_id,"
                        + " created_at) select gen_random_uuid(), ?, 100, 'cashout_failed', ?,"
                        + " now() from generate_series(1, 2)",
                    rider.id(),
                    cashout))
        .hasMessageContaining("rider_wallet_return_once");
    // The number stays too. Nobody can take it away, and nobody can add one to a UPI cash-out.
    jdbc.update(
        "update rider_profile set payout_kind = 'bank', account_holder = 'Asha',"
            + " account_number = '123456789012', ifsc = 'HDFC0001234' where account_id = ?",
        rider.id());
    UUID bank = requested(rider, 100);
    refusedByDatabase("update rider_cashout set account_number = null where id = ?", bank);
    refusedByDatabase("update rider_cashout set account_number = 'enc1:x' where id = ?", cashout);
    // What a second person approved comes back only with one.
    byHand(
        "update rider_cashout set status = 'sent', sent_at = now(), approved_at = now(),"
            + " approval_id = (select id from approval_request limit 1) where id = ?",
        bank);
    refusedByDatabase(
        "update rider_cashout set status = 'failed', failed_at = now(), failed_by = account_id,"
            + " reason_code = 'transfer_failed' where id = ?",
        bank);
  }

  // ---- cash-outs

  @Test
  void aCashOutIsPaidWithAReferenceAndADay() throws Exception { // 13 AC-2, AC-3
    Login rider = rider();
    wallet(rider, 1000);
    UUID cashout = requested(rider, 300);
    // Without a later entry too, which is how finance sees nearly every waiting cash-out.
    JsonNode asked = detail(cashout);
    assertThat(asked.path("walletBefore").asText()).isEqualTo("1000.00");
    assertThat(asked.path("walletAfter").asText()).isEqualTo("700.00");
    assertThat(refused(step(cashout, pay("UTR 100200"), finance))).contains("as sent first");
    ready(step(cashout, SENT, finance));
    assertThat(step(cashout, Map.of("decision", "paid"), finance).status()).isEqualTo(400);
    assertThat(step(cashout, pay("  "), finance).status()).isEqualTo(400);
    String reference = "UTR " + UUID.randomUUID();
    LocalDate today = LocalDate.now(INDIA);
    for (LocalDate wrong : List.of(today.minusDays(1), today.plusDays(1))) {
      Map<String, Object> body =
          Map.of("decision", "paid", "reference", reference, "paidOn", wrong.toString());
      assertThat(step(cashout, body, finance).status()).isEqualTo(400);
    }
    assertThat(number("select count(*) from used_reference where used_id = ?", cashout)).isZero();
    ready(step(cashout, pay(reference), finance));
    // The first answer was lost: the same entry again is no mistake, another one is.
    ready(step(cashout, pay(reference), admin));
    assertThat(refused(step(cashout, pay("UTR other"), admin))).contains("paid");
    assertThat(balance(rider)).isEqualTo(700);

    // Last month: found by a part of the reference, with the person and the date.
    byHand(
        "update rider_cashout set created_at = created_at - interval '31 days', sent_at = sent_at -"
            + " interval '31 days', decided_at = decided_at - interval '31 days', paid_on ="
            + " paid_on - 31 where id = ?",
        cashout);
    jdbc.update("update account set display_name = 'Farah' where id = ?", finance.id());
    JsonNode found =
        read(CASHOUTS + "?status=paid&q=" + reference.substring(4, 30), finance).path("cashouts");
    assertThat(found).hasSize(1);
    assertThat(found.get(0).path("reference").asText()).isEqualTo(reference);
    assertThat(found.get(0).path("paidOn").asText()).isEqualTo(today.minusDays(31).toString());
    assertThat(found.get(0).path("by").asText()).isEqualTo("Farah");
    JsonNode entry = read("/api/v1/rider/wallet/entries", rider).path("entries").get(0);
    assertThat(entry.path("text").asText())
        .contains("₹300", reference)
        .doesNotContain(receiver(rider));
    // A transfer pays one cash-out.
    UUID second = requested(rider, 100);
    ready(step(second, SENT, finance));
    assertThat(refused(step(second, pay(reference), finance))).contains("used before");
  }

  @Test
  void aRejectedCashOutReturnsTheMoneyWithTheReason() throws Exception { // 13 AC-5
    Login rider = rider();
    wallet(rider, 1500);
    UUID cashout = requested(rider, 1200);
    assertThat(balance(rider)).isEqualTo(300);
    assertThat(step(cashout, Map.of("decision", "rejected"), finance).status()).isEqualTo(400);
    ready(step(cashout, REJECT, finance));
    assertThat(balance(rider)).isEqualTo(1500);
    JsonNode entry = read("/api/v1/rider/wallet/entries", rider).path("entries").get(0);
    assertThat(entry.path("status").asText()).isEqualTo("rejected");
    assertThat(entry.path("reason").asText()).isNotBlank();
    assertThat(entry.path("text").asText())
        .contains("₹1,200", entry.path("reason").asText(), "in your earnings again");
    told(rider, "rider_cashout", entry.path("text").asText());
    assertThat(refused(step(cashout, SENT, finance))).contains("rejected");
    // Our note is for staff only.
    UUID next = requested(rider, 10);
    ready(
        step(
            next,
            Map.of("decision", "rejected", "reasonCode", "other", "note", "Looks like fraud"),
            finance));
    assertThat(read("/api/v1/rider/wallet/entries", rider).toString()).doesNotContain("fraud");
    assertThat(detail(next).path("note").asText()).isEqualTo("Looks like fraud");
  }

  @Test
  void aReturnedPaymentGoesBackToTheWallet() throws Exception { // CSH-9
    Login rider = rider();
    wallet(rider, 6000);
    UUID cashout = requested(rider, 4000);
    ready(payCashout(cashout, finance.token()));
    String request = data(step(cashout, FAILED, finance)).path("approval").path("id").asText();
    // Small or large, it is always the decision of a second person.
    namesTheRider(request, rider);
    assertThat(balance(rider)).isEqualTo(2000);
    assertThat(approve(request, finance).status()).isBetween(403, 409);
    assertThat(detail(cashout).path("failing").asText()).isEqualTo(request);
    ready(approve(request, admin));
    assertThat(balance(rider)).isEqualTo(6000);
    JsonNode row = detail(cashout).path("cashout");
    assertThat(row.path("status").asText()).isEqualTo("failed");
    assertThat(row.path("wasPaid").asBoolean()).isTrue();
    JsonNode entry = read("/api/v1/rider/wallet/entries", rider).path("entries").get(0);
    assertThat(entry.path("title").asText()).isEqualTo("Paid, then returned");
    assertThat(entry.path("kind").asText()).isEqualTo("cashout_failed");
    assertThat(step(cashout, FAILED, finance).status()).isEqualTo(409);
    // The rider asks again. The payment that came back still counts for the 24 hours.
    UUID again = requested(rider, 1001);
    assertThat(refused(step(again, SENT, finance))).contains("second person");
    ready(step(again, REJECT, finance));
    ready(step(requested(rider, 1000), SENT, finance));
  }

  @Test
  void aTransferThatWasNeverMadeReturnsAtOnce() throws Exception {
    Login rider = rider();
    wallet(rider, 500);
    UUID cashout = requested(rider, 500);
    ready(step(cashout, SENT, finance));
    // The second person sees who makes the transfer, and cannot make it too.
    jdbc.update("update account set display_name = 'Farah' where id = ?", finance.id());
    assertThat(refused(step(cashout, SENT, admin))).contains("Farah", "Do not make another");
    assertThat(detail(cashout).path("sentByMe").asBoolean()).isTrue();
    assertThat(read(CASHOUTS + "/" + cashout, admin).path("sentByMe").asBoolean()).isFalse();
    assertThat(step(cashout, REJECT, admin).status()).isEqualTo(409);
    ready(step(cashout, FAILED, admin));
    assertThat(balance(rider)).isEqualTo(500);
    assertThat(detail(cashout).path("steps").findValuesAsText("step"))
        .containsExactly("requested", "sent", "failed");
    assertThat(
            read("/api/v1/rider/wallet/entries", rider)
                .path("entries")
                .get(0)
                .path("title")
                .asText())
        .isEqualTo("Transfer failed");
    assertThat(step(cashout, pay("UTR late"), finance).status()).isEqualTo(409);
  }

  /** One person alone cannot undo what two people decided. */
  @Test
  void anApprovedTransferFailsOnlyWithASecondPerson() throws Exception { // CSH-9
    Login rider = rider();
    wallet(rider, 9000);
    UUID cashout = requested(rider, 6000);
    ready(approve(askToPay(cashout), admin));
    assertThat(detail(cashout).path("secondToFail").asText()).isEqualTo("approved");
    ready(step(cashout, SENT, finance));
    String request = data(step(cashout, FAILED, finance)).path("approval").path("id").asText();
    assertThat(request).isNotBlank();
    assertThat(balance(rider)).isEqualTo(3000);
    JsonNode page = detail(cashout);
    assertThat(page.path("cashout").path("status").asText()).isEqualTo("sent");
    assertThat(page.path("failing").asText()).isEqualTo(request);
    assertThat(page.path("failingMine").asBoolean()).isTrue();
    assertThat(read(CASHOUTS + "/" + cashout, admin).path("failingMine").asBoolean()).isFalse();
    JsonNode sheet = read("/api/v1/admin/approvals/" + request, admin).path("sheet");
    assertThat(sheet.path("facts").findValuesAsText("label"))
        .contains("Marked as sent")
        .doesNotContain("Marked as paid", "Reference");
    assertThat(sheet.path("changes").get(0).path("before").asText()).isEqualTo("Sent");
    assertThat(approve(request, finance).status()).isBetween(403, 409);
    ready(approve(request, admin));
    assertThat(balance(rider)).isEqualTo(9000);
    page = detail(cashout);
    assertThat(page.path("cashout").path("wasPaid").asBoolean()).isFalse();
    assertThat(page.path("steps").findValuesAsText("step"))
        .containsExactly("requested", "approved", "sent", "failed", "agreed");
    entriesMatch(rider);

    // Approved before this release: V59 put it into "sent", and nobody knows who made the transfer.
    UUID old = requested(rider, 5500);
    ready(approve(askToPay(old), admin));
    byHand("update rider_cashout set status = 'sent', sent_at = approved_at where id = ?", old);
    request = data(step(old, FAILED, finance)).path("approval").path("id").asText();
    assertThat(request).isNotBlank();
    // The transfer was found in the bank after all, so the question is closed.
    ready(step(old, pay("UTR " + old), finance));
    assertThat(detail(old).path("failing").isNull()).isTrue();
    assertThat(approve(request, admin).status()).isEqualTo(409);
    assertThat(detail(old).path("secondToFail").asText()).isEqualTo("paid");
    ready(step(old, FAILED, finance));
    assertThat(balance(rider)).isEqualTo(3500);

    // Above the limit without an approval, which the released version allowed.
    Login other = rider();
    wallet(other, 6000);
    UUID large = requested(other, 5001);
    byHand("update rider_cashout set status = 'sent', sent_at = now() where id = ?", large);
    assertThat(detail(large).path("secondToFail").asText()).isEqualTo("amount");
    request = data(step(large, FAILED, finance)).path("approval").path("id").asText();
    assertThat(request).isNotBlank();
    // The admin agrees to what the request says, and that was "sent".
    byHand(
        "update rider_cashout set status = 'paid', decided_at = now(), paid_on = current_date,"
            + " reference = 'BY HAND' where id = ?",
        large);
    assertThat(refused(approve(request, admin))).isEqualTo("This changed. Prepare it again.");
    assertThat(balance(other)).isEqualTo(999);
  }

  @Test
  void aNewDebtIsShownBeforeTheTransfer() throws Exception { // CSH-5
    Login rider = rider();
    wallet(rider, 1000);
    collected(rider, "400");
    ready(approve(data(shortage(rider, "50", finance)).path("id").asText(), admin));
    UUID cashout = requested(rider, 500);
    // The debt from before was taken off when the rider asked.
    assertThat(detail(cashout).path("newDebt").isNull()).isTrue();
    ready(approve(data(shortage(rider, "300", finance)).path("id").asText(), admin));
    assertThat(detail(cashout).path("newDebt").asText()).isEqualTo("300.00");
    ready(handIn(rider, "cash-repayments", "320", "cash", "", null));
    assertThat(detail(cashout).path("newDebt").isNull()).isTrue();
  }

  @Test
  void aCashOutIsFoundByTheNameOnThePageAndByAnyPartOfTheReference() throws Exception {
    Login rider = rider();
    wallet(rider, 100);
    UUID cashout = requested(rider, 100);
    ready(step(cashout, SENT, finance));
    String tail = UUID.randomUUID().toString();
    ready(step(cashout, pay("UTR 55 " + tail), finance));
    for (String typed : List.of("utr55" + tail, "U T R 55" + tail, "55 " + tail)) {
      assertThat(found(typed)).as(typed).containsExactly(cashout.toString());
    }
    String name = "Zubin " + UUID.randomUUID();
    jdbc.update("update account set display_name = ? where id = ?", name, rider.id());
    // The page shows the name of the profile, so nobody looks for the other one.
    assertThat(found(name)).isEmpty();
    jdbc.update("update rider_profile set name = null where account_id = ?", rider.id());
    assertThat(found(name.toUpperCase(java.util.Locale.ROOT))).containsExactly(cashout.toString());
  }

  private List<String> found(String text) {
    return read(
            CASHOUTS
                + "?q="
                + java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8),
            finance)
        .path("cashouts")
        .findValuesAsText("id");
  }

  @Test
  void oneAccountBehindTwoRidersIsOneReceiver() throws Exception { // M3 of Task 5
    Login one = rider();
    Login two = rider();
    jdbc.update(
        "update rider_profile set upi_id = ? where account_id = ?", receiver(one), one.id());
    jdbc.update(
        "update rider_profile set upi_id = ? where account_id = ?",
        receiver(one).toUpperCase(java.util.Locale.ROOT),
        two.id());
    wallet(one, 3000);
    wallet(two, 3000);
    ready(step(requested(one, 3000), SENT, finance));
    UUID second = requested(two, 3000);
    assertThat(refused(step(second, SENT, finance))).contains("second person");
    // What the second person reads: whose account it is, the debt, and the payments that count.
    byHand("update rider_profile set name = null where account_id = ?", one.id());
    collected(two, "0.50");
    String missing = data(shortage(two, "0.50", finance)).path("id").asText();
    ready(approve(missing, admin));
    String request =
        data(call(
                "POST",
                CASHOUTS + "/" + second + "/approval",
                Map.of("reason", "Weekly pay"),
                finance.token()))
            .path("id")
            .asText();
    JsonNode seen = read("/api/v1/admin/approvals/" + request, admin);
    assertThat(seen.path("sheet").toString())
        .contains("Missing cash that the rider owes", "also belongs to a cash-out of a rider");
    assertThat(seen.path("why").path("counted").findValuesAsText("state")).contains("sent");
    byHand("update rider_profile set name = 'Launch Rider' where account_id = ?", one.id());
    assertThat(read("/api/v1/admin/approvals/" + request, admin).path("sheet").toString())
        .contains("also belongs to a cash-out of Launch Rider");
    // The request that waits counts for the first rider too.
    String why = "/api/v1/admin/approvals/why?type=cashout.pay&amount=1&receiverId=" + one.id();
    assertThat(read(why, finance).path("counted").findValuesAsText("state"))
        .contains("sent", "waiting");
    JsonNode detail = detail(second);
    assertThat(detail.path("sameAccount").get(0).asText()).isEqualTo("Launch Rider");
    assertThat(detail.toString()).doesNotContainIgnoringCase(receiver(one));
    assertThat(read(CASHOUTS + "?size=100", finance).toString())
        .doesNotContainIgnoringCase(receiver(one));
  }

  @Test
  void aCashOutFromBeforeThisReleaseHasNoReference() throws Exception {
    Login rider = rider();
    wallet(rider, 700);
    UUID paid = requested(rider, 500);
    ready(payCashout(paid, finance.token()));
    byHand(
        "update rider_cashout set reference = null, paid_on = null, sent_at = null, sent_by = null"
            + " where id = ?",
        paid);
    // It was paid without a reference. Nobody can add one by paying it again.
    assertThat(step(paid, pay("UTR " + UUID.randomUUID()), finance).status()).isEqualTo(409);
    String request =
        data(step(
                paid,
                Map.of(
                    "decision", "failed",
                    "reasonCode", "transfer_failed",
                    "note", "The bank sent a letter"),
                finance))
            .path("approval")
            .path("id")
            .asText();
    assertThat(read("/api/v1/admin/approvals/" + request, admin).toString())
        .contains("No reference was stored", "The bank sent a letter");
    ready(approve(request, admin));
    assertThat(balance(rider)).isEqualTo(700);
    String why = "/api/v1/admin/approvals/why?type=cashout.pay&amount=100&receiverId=" + rider.id();
    assertThat(read(why, finance).path("counted").findValuesAsText("state")).contains("failed");

    // Approved before the release: nobody knows who made the transfer.
    UUID sent = requested(rider, 100);
    ready(step(sent, SENT, finance));
    byHand("update rider_cashout set sent_by = null where id = ?", sent);
    assertThat(refused(step(sent, SENT, finance))).startsWith("Somebody marked");
  }

  @Test
  void aWrongStepIsRefusedWithWords() throws Exception {
    Login rider = rider();
    wallet(rider, 100);
    UUID cashout = requested(rider, 100);
    assertThat(step(cashout, Map.of(), finance).status()).isEqualTo(400);
    assertThat(step(cashout, Map.of("decision", "later"), finance).status()).isEqualTo(400);
    assertThat(call("GET", CASHOUTS + "?status=lost", null, finance.token()).status())
        .isEqualTo(400);
    JsonNode waiting = read(CASHOUTS + "?status=requested&size=100&q=", finance);
    assertThat(waiting.path("cashouts").findValuesAsText("id")).contains(cashout.toString());
    ready(step(cashout, SENT, finance));
    assertThat(detail(cashout).path("cashout").path("status").asText()).isEqualTo("sent");
    Reply asked =
        call(
            "POST",
            CASHOUTS + "/" + cashout + "/approval",
            Map.of("reason", "Weekly pay"),
            finance.token());
    assertThat(refused(asked)).startsWith("You marked");
    String reference = "UTR " + UUID.randomUUID();
    ready(step(cashout, pay(reference), finance));
    // The same reference with another day is another entry.
    Map<String, Object> other =
        Map.of(
            "decision",
            "paid",
            "reference",
            reference,
            "paidOn",
            LocalDate.now(INDIA).minusDays(1).toString());
    assertThat(step(cashout, other, finance).status()).isEqualTo(409);
  }

  @Test
  void aRepaymentIsCorrectedWithItsReference() throws Exception {
    Login rider = rider();
    collected(rider, "6000");
    String request = data(shortage(rider, "6000", finance)).path("id").asText();
    ready(approve(request, admin));
    String reference = "UPI " + UUID.randomUUID();
    String entry =
        data(handIn(rider, "cash-repayments", "6000", "upi", reference, null))
            .path("entryId")
            .asText();
    String correction = data(correct(rider, entry, "6000", finance)).path("id").asText();
    JsonNode sheet = read("/api/v1/admin/approvals/" + correction, admin).path("sheet");
    assertThat(sheet.toString()).contains(reference);
    // Only the debt changes, the cash held does not.
    assertThat(sheet.path("changes")).hasSize(1);
    ready(approve(correction, admin));
    assertThat(sums(rider)).isEqualTo("0.00 6000.00");
    for (String type : List.of("cash.correct", "cash.shortage", "cashout.correct")) {
      assertThat(read("/api/v1/admin/approvals/why?type=" + type, finance).path("reason").asText())
          .as(type)
          .isEqualTo("always");
    }
  }

  @Test
  void anOrderThatCostsNothingLeavesNoCash() throws Exception {
    Login rider = rider();
    cash.collect(rider.id(), UUID.randomUUID(), BigDecimal.ZERO);
    assertThat(account(rider).path("entries")).isEmpty();
  }

  @Test
  void theStatementCountsOnlyWhatWasPaid() throws Exception { // 13 AC-8
    Login rider = rider();
    jdbc.update("insert into rider_wallet values (?, 350, now())", rider.id());
    credit(rider, "earn", 300);
    credit(rider, "bonus", 50);
    ready(step(requested(rider, 200), REJECT, finance));
    String path = RIDERS + rider.id() + "/cash/statement";
    JsonNode day = read(path, finance);
    assertThat(day.path("pay").asText()).startsWith("300");
    assertThat(day.path("bonus").asText()).startsWith("50");
    assertThat(new BigDecimal(day.path("paidOut").asText())).isZero();
    assertThat(day.path("cashouts")).hasSize(1);
    ready(payCashout(requested(rider, 100), finance.token()));
    requested(rider, 10);
    collected(rider, "70");
    ready(deposit(rider, "20.50", "k", finance.token()));
    day = read(path + "?day=" + LocalDate.now(INDIA), finance);
    assertThat(new BigDecimal(day.path("paidOut").asText())).isEqualByComparingTo("100");
    assertThat(day.path("collected").asText()).isEqualTo("70.00");
    assertThat(day.path("deposited").asText()).isEqualTo("20.50");
    assertThat(day.path("heldAfter").asText()).isEqualTo("49.50");
    // The day ends at midnight in India.
    jdbc.update(
        "insert into rider_wallet_entry (id, account_id, amount, kind, order_id, created_at)"
            + " values (?, ?, 5, 'earn', ?, ((? || ' 00:00')::timestamp at time zone"
            + " 'Asia/Kolkata') - interval '1 minute')",
        UUID.randomUUID(),
        rider.id(),
        UUID.randomUUID(),
        LocalDate.now(INDIA).toString());
    assertThat(read(path, finance).path("pay").asText()).isEqualTo(day.path("pay").asText());
    JsonNode yesterday = read(path + "?day=" + LocalDate.now(INDIA).minusDays(1), finance);
    assertThat(new BigDecimal(yesterday.path("pay").asText())).isEqualByComparingTo("5");
    assertThat(yesterday.path("heldAfter").asText()).isEqualTo("0.00");

    // Paid yesterday and returned today: each stands on its own day.
    UUID back = requested(rider, 40);
    ready(payCashout(back, finance.token()));
    String request = data(step(back, FAILED, finance)).path("approval").path("id").asText();
    ready(approve(request, admin));
    byHand(
        "update rider_cashout set created_at = created_at - interval '1 day', sent_at = sent_at -"
            + " interval '1 day', decided_at = decided_at - interval '1 day' where id = ?",
        back);
    day = read(path, finance);
    assertThat(new BigDecimal(day.path("paidOut").asText())).isEqualByComparingTo("100");
    assertThat(new BigDecimal(day.path("returned").asText())).isEqualByComparingTo("40");
    yesterday = read(path + "?day=" + LocalDate.now(INDIA).minusDays(1), finance);
    assertThat(new BigDecimal(yesterday.path("paidOut").asText())).isEqualByComparingTo("40");
    assertThat(new BigDecimal(yesterday.path("returned").asText())).isZero();
    assertThat(call("GET", path + "?day=2999-01-01", null, finance.token()).status())
        .isEqualTo(400);
  }

  // ---- two at the same moment

  @Test
  void twoPeopleCannotBothMakeTheTransfer() throws Exception {
    for (int run = 0; run < 5; run++) {
      Login rider = rider();
      wallet(rider, 500);
      UUID cashout = requested(rider, 500);
      assertThat(count(together(4, () -> step(cashout, SENT, finance)), 200)).isEqualTo(1);
      AtomicInteger turn = new AtomicInteger();
      // Four people enter four references: one is stored.
      List<Reply> paid =
          together(4, () -> step(cashout, pay("UTR " + turn.incrementAndGet() + cashout), finance));
      assertThat(count(paid, 200)).isEqualTo(1);
      assertThat(count(paid, 409)).isEqualTo(3);
      assertThat(number("select count(*) from used_reference where used_id = ?", cashout))
          .isEqualTo(1);
      assertThat(balance(rider)).isZero();
    }
  }

  @Test
  void sendingAndRejectingExcludeEachOther() throws Exception {
    for (int run = 0; run < 3; run++) {
      for (boolean sendFirst : List.of(true, false)) {
        Login rider = rider();
        wallet(rider, 500);
        UUID cashout = requested(rider, 500);
        Callable<Reply> send = () -> step(cashout, SENT, finance);
        Callable<Reply> reject = () -> step(cashout, REJECT, admin);
        List<Reply> replies =
            queued(
                () ->
                    jdbc.queryForList(
                        "select 1 from rider_cashout where id = ? for update", cashout),
                sendFirst ? send : reject,
                sendFirst ? reject : send);
        assertThat(replies).extracting(Reply::status).containsExactly(200, 409);
        assertThat(balance(rider)).isEqualTo(sendFirst ? 0 : 500);
      }
    }
  }

  @Test
  void payingAndFailingExcludeEachOther() throws Exception {
    for (int run = 0; run < 3; run++) {
      Login rider = rider();
      wallet(rider, 500);
      UUID cashout = requested(rider, 500);
      ready(step(cashout, SENT, finance));
      List<Reply> replies =
          queued(
              () ->
                  jdbc.queryForList("select 1 from rider_cashout where id = ? for update", cashout),
              () -> step(cashout, FAILED, admin),
              () -> step(cashout, pay("UTR " + cashout), finance));
      assertThat(replies).extracting(Reply::status).containsExactly(200, 409);
      assertThat(balance(rider)).isEqualTo(500);
    }
  }

  @Test
  void aCorrectionAndACashOutAskAfterEachOther() throws Exception {
    for (int run = 0; run < 3; run++) {
      for (boolean correctFirst : List.of(true, false)) {
        Login rider = rider();
        wallet(rider, 500);
        collected(rider, "500");
        String entry = data(deposit(rider, "500", "k", finance.token())).path("entryId").asText();
        Callable<Reply> correct = () -> correct(rider, entry, "500", finance);
        Callable<Reply> ask = () -> cashout(rider, 500);
        List<Reply> replies =
            queued(
                () -> lockWallet(rider),
                correctFirst ? correct : ask,
                correctFirst ? ask : correct);
        ready(replies.get(0));
        // With the cash back on the rider, the pay stays here. The other way both are right.
        assertThat(replies.get(1).status()).isEqualTo(correctFirst ? 400 : 200);
        assertThat(sums(rider)).isEqualTo("500.00 0.00");
        assertThat(balance(rider)).isEqualTo(correctFirst ? 500 : 0);
        entriesMatch(rider);
      }
    }
  }

  @Test
  void aReturnedPaymentAndANewCashOutBothCount() throws Exception {
    for (int run = 0; run < 3; run++) {
      Login rider = rider();
      wallet(rider, 1000);
      UUID cashout = requested(rider, 600);
      ready(payCashout(cashout, finance.token()));
      String request = data(step(cashout, FAILED, finance)).path("approval").path("id").asText();
      List<Reply> replies =
          queued(
              () -> lockWallet(rider), () -> approve(request, admin), () -> cashout(rider, 1000));
      replies.forEach(LaunchIT::ready);
      assertThat(balance(rider)).isZero();
      entriesMatch(rider);
    }
  }

  @Test
  void aDepositAndADeliveryBothCount() throws Exception {
    for (int run = 0; run < 5; run++) {
      Login rider = rider();
      collected(rider, "300");
      wallet(rider, 1);
      Callable<Reply> deliver = delivery(rider, "200");
      Callable<Reply> deposit = () -> deposit(rider, "500", "k", finance.token());
      // The delivery holds the wallet first, so the deposit already sees its cash.
      queued(() -> lockWallet(rider), deliver, deposit).forEach(LaunchIT::ready);
      assertThat(sums(rider)).isEqualTo("0.00 0.00");
    }
  }

  /** The rider takes this cash at the door. */
  private Callable<Reply> delivery(Login rider, String amount) throws Exception {
    // A rider has one open order at a time.
    jdbc.update(
        "update customer_order set status = 'DELIVERED' where rider_account_id = ?", rider.id());
    UUID order = order(login("customer").id(), rider.id(), "RIDER_ARRIVED_CUSTOMER", amount);
    return () ->
        call(
            "POST",
            "/api/v1/rider/orders/" + order + "/payment",
            Map.of("amount", amount),
            rider.token());
  }

  /** The time is taken after the lock. Otherwise a later sum would stand below an earlier one. */
  @Test
  void anApprovedEntryStandsAfterWhatItWaitedFor() throws Exception {
    for (int run = 0; run < 3; run++) {
      Login rider = rider();
      collected(rider, "9000");
      String entry = data(deposit(rider, "8000", "k", finance.token())).path("entryId").asText();
      String correction = data(correct(rider, entry, "7000", finance)).path("id").asText();
      queued(() -> lockWallet(rider), delivery(rider, "10"), () -> approve(correction, admin))
          .forEach(LaunchIT::ready);
      assertThat(newestKind(rider)).isEqualTo("correction");
      String shortage = data(shortage(rider, "400", finance)).path("id").asText();
      queued(() -> lockWallet(rider), delivery(rider, "20"), () -> approve(shortage, admin))
          .forEach(LaunchIT::ready);
      assertThat(newestKind(rider)).isEqualTo("shortage");

      Login other = rider();
      wallet(other, 1000);
      UUID cashout = requested(other, 600);
      ready(payCashout(cashout, finance.token()));
      String request = data(step(cashout, FAILED, finance)).path("approval").path("id").asText();
      queued(() -> lockWallet(other), () -> cashout(other, 100), () -> approve(request, admin))
          .forEach(LaunchIT::ready);
      assertThat(
              read("/api/v1/rider/wallet/entries", other)
                  .path("entries")
                  .get(0)
                  .path("kind")
                  .asText())
          .isEqualTo("cashout_failed");
    }
  }

  private String newestKind(Login rider) {
    return account(rider).path("entries").get(0).path("kind").asText();
  }

  @Test
  void aShortageAndACashOutAskAfterEachOther() throws Exception {
    for (int run = 0; run < 3; run++) {
      for (boolean shortageFirst : List.of(true, false)) {
        Login rider = rider();
        wallet(rider, 1000);
        collected(rider, "400");
        String request = data(shortage(rider, "400", finance)).path("id").asText();
        Callable<Reply> agree = () -> approve(request, admin);
        // 600 is free before and after the shortage, 601 never.
        Callable<Reply> ask = () -> cashout(rider, 601);
        List<Reply> replies =
            queued(
                () -> lockWallet(rider), shortageFirst ? agree : ask, shortageFirst ? ask : agree);
        ready(replies.get(shortageFirst ? 0 : 1));
        assertThat(replies.get(shortageFirst ? 1 : 0).status()).isEqualTo(400);
        assertThat(sums(rider)).isEqualTo("0.00 400.00");
        ready(cashout(rider, 600));
      }
    }
  }

  @Test
  void aShortageAndADepositCannotTakeTheSameCash() throws Exception {
    for (boolean depositFirst : List.of(true, false)) {
      Login rider = rider();
      collected(rider, "400");
      String request = data(shortage(rider, "400", finance)).path("id").asText();
      Callable<Reply> agree = () -> approve(request, admin);
      Callable<Reply> deposit = () -> deposit(rider, "400", "k", finance.token());
      List<Reply> replies =
          queued(
              () -> lockWallet(rider),
              depositFirst ? deposit : agree,
              depositFirst ? agree : deposit);
      ready(replies.get(0));
      assertThat(sums(rider)).isEqualTo(depositFirst ? "0.00 0.00" : "0.00 400.00");
    }
  }

  @Test
  void aDepositAfterTheRequestCanBeTheMissingCash() throws Exception {
    Login rider = rider();
    collected(rider, "1000");
    String request = data(shortage(rider, "400", finance)).path("id").asText();
    ready(deposit(rider, "400", "k", finance.token()));
    // 600 is still held, so the 400 would fit. The approver agreed to another situation.
    assertThat(approve(request, admin).status()).isEqualTo(409);
    assertThat(sums(rider)).isEqualTo("600.00 0.00");
    // A new collection changes nothing about the missing cash.
    String again = data(shortage(rider, "300", finance)).path("id").asText();
    collected(rider, "50");
    ready(approve(again, admin));
    assertThat(sums(rider)).isEqualTo("350.00 300.00");
  }

  @Test
  void twoCorrectionsNeverTakeBackMoreThanTheDeposit() throws Exception {
    for (int run = 0; run < 5; run++) {
      Login rider = rider();
      collected(rider, "1000");
      String entry = data(deposit(rider, "1000", "k", finance.token())).path("entryId").asText();
      List<Reply> replies = together(4, () -> correct(rider, entry, "600", finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(sums(rider)).isEqualTo("600.00 0.00");
    }
  }

  @Test
  void oneReferenceIsOneDepositForTwoRiders() throws Exception {
    for (int run = 0; run < 5; run++) {
      List<Login> riders = List.of(rider(), rider());
      for (Login rider : riders) {
        collected(rider, "100");
      }
      String reference = "UTR " + UUID.randomUUID();
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(
              2,
              () ->
                  handIn(
                      riders.get(turn.getAndIncrement()),
                      "cash-deposits",
                      "100",
                      "bank",
                      reference,
                      null));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(1);
    }
  }

  /** A reference became free. The old deposit comes back beside a new one with its reference. */
  @Test
  void aFreeReferenceGoesToOneRiderOnly() throws Exception {
    for (int run = 0; run < 3; run++) {
      for (boolean oldFirst : List.of(true, false)) {
        Login one = rider();
        Login two = rider();
        collected(one, "100");
        collected(two, "100");
        String reference = "UTR " + UUID.randomUUID();
        String entry =
            data(handIn(one, "cash-deposits", "100", "bank", reference, null))
                .path("entryId")
                .asText();
        ready(correct(one, entry, "100", finance));
        String back = newest(one);
        Callable<Reply> old = () -> correct(one, back, "100", finance);
        Callable<Reply> fresh = () -> handIn(two, "cash-deposits", "100", "bank", reference, null);
        String key = reference.replace(" ", "").toUpperCase(java.util.Locale.ROOT);
        List<Reply> replies =
            queued(
                () ->
                    jdbc.queryForList(
                        "select 1 from used_reference where reference_key = ? for update", key),
                oldFirst ? old : fresh,
                oldFirst ? fresh : old);
        assertThat(replies).extracting(Reply::status).containsExactly(200, 409);
        assertThat(sums(one)).isEqualTo(oldFirst ? "0.00 0.00" : "100.00 0.00");
        assertThat(sums(two)).isEqualTo(oldFirst ? "100.00 0.00" : "0.00 0.00");
      }
    }
  }

  @Test
  void twoRidersWithOneAccountShareTheLimit() throws Exception {
    for (int run = 0; run < 5; run++) {
      List<UUID> asked = new ArrayList<>();
      String shared = "shared" + UUID.randomUUID().toString().substring(0, 8) + "@upi";
      for (int at = 0; at < 2; at++) {
        Login rider = rider();
        jdbc.update("update rider_profile set upi_id = ? where account_id = ?", shared, rider.id());
        wallet(rider, 3000);
        asked.add(requested(rider, 3000));
      }
      AtomicInteger turn = new AtomicInteger();
      List<Reply> replies =
          together(2, () -> step(asked.get(turn.getAndIncrement()), SENT, finance));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 409)).isEqualTo(1);
    }
  }

  // ---- everything together

  /** Random steps through the real routes, next to a model that knows only the arithmetic. */
  @Test
  void noRupeeIsPaidTwiceOrLost() throws Exception {
    for (int run = 0; run < 3; run++) {
      long seed = System.nanoTime();
      Random random = new Random(seed);
      Login rider = rider();
      wallet(rider, 3000);
      BigDecimal held = BigDecimal.ZERO;
      BigDecimal owed = BigDecimal.ZERO;
      int wallet = 3000;
      Map<String, BigDecimal> left = new HashMap<>();
      Map<String, String> kinds = new HashMap<>();
      Map<UUID, String> cashouts = new HashMap<>();
      Map<UUID, Integer> amounts = new HashMap<>();
      Set<UUID> transferred = new HashSet<>();
      for (int at = 0; at < 120; at++) {
        String step = "seed " + seed + ", step " + at;
        BigDecimal amount = BigDecimal.valueOf(1 + random.nextInt(60_000), 2);
        boolean ok;
        switch (random.nextInt(10)) {
          case 0, 1 -> {
            collected(rider, amount.toPlainString());
            held = held.add(amount);
          }
          case 2 -> {
            Reply reply = deposit(rider, amount.toPlainString(), step, finance.token());
            ok = amount.compareTo(held) <= 0;
            assertThat(reply.status()).as(step).isEqualTo(ok ? 200 : 400);
            if (ok) {
              held = held.subtract(amount);
              left.put(data(reply).path("entryId").asText(), amount);
              kinds.put(data(reply).path("entryId").asText(), "deposit");
            }
          }
          case 3 -> {
            Reply reply = shortage(rider, amount.toPlainString(), finance);
            ok = amount.compareTo(held) <= 0;
            assertThat(reply.status()).as(step).isEqualTo(ok ? 200 : 400);
            if (ok) {
              ready(approve(data(reply).path("id").asText(), admin));
              held = held.subtract(amount);
              owed = owed.add(amount);
              String id = newest(rider);
              left.put(id, amount);
              kinds.put(id, "shortage");
            }
          }
          case 4 -> {
            Reply reply =
                handIn(rider, "cash-repayments", amount.toPlainString(), "cash", "", null);
            ok = amount.compareTo(owed) <= 0;
            assertThat(reply.status()).as(step).isEqualTo(ok ? 200 : 400);
            if (ok) {
              owed = owed.subtract(amount);
              left.put(data(reply).path("entryId").asText(), amount);
              kinds.put(data(reply).path("entryId").asText(), "repayment");
            }
          }
          case 5 -> {
            if (left.isEmpty()) {
              break;
            }
            String entry = List.copyOf(left.keySet()).get(random.nextInt(left.size()));
            BigDecimal heldBack = "repayment".equals(kinds.get(entry)) ? BigDecimal.ZERO : amount;
            BigDecimal owedBack =
                switch (kinds.get(entry)) {
                  case "deposit" -> BigDecimal.ZERO;
                  case "shortage" -> amount.negate();
                  default -> amount;
                };
            ok = amount.compareTo(left.get(entry)) <= 0 && owed.add(owedBack).signum() >= 0;
            Reply reply = correct(rider, entry, amount.toPlainString(), finance);
            assertThat(reply.status()).as(step).isEqualTo(ok ? 200 : 400);
            if (ok) {
              if (!data(reply).isNull()) {
                ready(approve(data(reply).path("id").asText(), admin));
              }
              held = held.add(heldBack);
              owed = owed.add(owedBack);
              left.merge(entry, amount.negate(), BigDecimal::add);
            }
          }
          case 6, 7 -> {
            int rupees = 1 + random.nextInt(900);
            int free =
                BigDecimal.valueOf(wallet)
                    .subtract(held)
                    .subtract(owed)
                    .setScale(0, RoundingMode.FLOOR)
                    .intValue();
            Reply reply = cashout(rider, rupees);
            ok = rupees <= free;
            assertThat(reply.status()).as(step).isEqualTo(ok ? 200 : 400);
            if (ok) {
              UUID id = UUID.fromString(data(reply).path("id").asText());
              wallet -= rupees;
              cashouts.put(id, "requested");
              amounts.put(id, rupees);
            }
          }
          default -> {
            if (cashouts.isEmpty()) {
              break;
            }
            UUID id = List.copyOf(cashouts.keySet()).get(random.nextInt(cashouts.size()));
            String wanted = List.of("sent", "paid", "rejected", "failed").get(random.nextInt(4));
            String state = cashouts.get(id);
            ok =
                switch (wanted) {
                  case "sent", "rejected" -> "requested".equals(state);
                    // The same entry once more is a quiet success.
                  case "paid" -> "sent".equals(state) || "paid".equals(state);
                  default -> "sent".equals(state) || "paid".equals(state);
                };
            Map<String, Object> body =
                switch (wanted) {
                  case "sent" -> SENT;
                  case "paid" -> pay("UTR " + id);
                  case "rejected" -> REJECT;
                  default -> FAILED;
                };
            Reply reply = step(id, body, finance);
            if (ok && "sent".equals(wanted) && reply.status() == 409) {
              // Above the limit of one person.
              ready(approve(askToPay(id), admin));
              reply = step(id, body, finance);
            }
            assertThat(reply.status())
                .as("%s: %s to %s: %s", step, state, wanted, reply.body())
                .isEqualTo(ok ? 200 : 409);
            if (ok) {
              JsonNode second = data(reply).path("approval");
              assertThat(second.isNull() || "failed".equals(wanted)).as(step).isTrue();
              if (!second.isNull()) {
                ready(approve(second.path("id").asText(), admin));
              }
              if ("sent".equals(wanted)) {
                assertThat(transferred.add(id)).as(step).isTrue();
              }
              if ("rejected".equals(wanted) || "failed".equals(wanted)) {
                wallet += amounts.get(id);
              }
              cashouts.put(id, wanted);
            }
          }
        }
        assertThat(sums(rider)).as(step).isEqualTo(held.setScale(2) + " " + owed.setScale(2));
        assertThat(balance(rider)).as(step).isEqualTo(wallet);
        entriesMatch(rider);
      }
      int out =
          cashouts.entrySet().stream()
              .filter(row -> !List.of("rejected", "failed").contains(row.getValue()))
              .mapToInt(row -> amounts.get(row.getKey()))
              .sum();
      assertThat(wallet + out).as("seed %d", seed).isEqualTo(3000);
    }
  }

  // ---- helpers

  /** The balance is the sum of the entries, and nothing is below zero. */
  private void entriesMatch(Login rider) {
    assertThat(
            number(
                "select balance - (select coalesce(sum(amount), 0) from rider_wallet_entry e where"
                    + " e.account_id = w.account_id) from rider_wallet w where account_id = ?",
                rider.id()))
        .isZero();
    assertThat(
            number(
                "select count(*) from (select sum(amount) held, sum(owed) owed from"
                    + " rider_cash_entry where account_id = ?) s where held < 0 or owed < 0",
                rider.id()))
        .isZero();
  }

  private void refusedByDatabase(String sql, UUID id) {
    assertThatThrownBy(() -> jdbc.update(sql, id))
        .as(sql)
        .rootCause()
        .isInstanceOfSatisfying(
            SQLException.class,
            // Not allowed, or not a valid row. A mistake in the statement has another state.
            refusal -> assertThat(refusal.getSQLState()).isIn("42501", "23514"));
  }

  private void told(Login rider, String type, String text) {
    verify(notices, atLeastOnce())
        .send(
            argThat(
                notice ->
                    notice != null
                        && notice.toString().contains(rider.id().toString())
                        && notice.toString().contains(type)
                        && notice.toString().contains(text)));
  }

  private void lockWallet(Login rider) {
    jdbc.queryForList("select 1 from rider_wallet where account_id = ? for update", rider.id());
  }

  /** Pay for one delivery, so that the balance has its entry. */
  private void wallet(Login rider, int rupees) {
    jdbc.update(
        "update rider_profile set upi_id = ? where account_id = ? and upi_id = 'launch@upi'",
        receiver(rider),
        rider.id());
    jdbc.update("insert into rider_wallet values (?, ?, now())", rider.id(), rupees);
    credit(rider, "earn", rupees);
  }

  private void credit(Login rider, String kind, int rupees) {
    jdbc.update(
        "insert into rider_wallet_entry (id, account_id, amount, kind, order_id, created_at)"
            + " values (?, ?, ?, ?, ?, now())",
        UUID.randomUUID(),
        rider.id(),
        rupees,
        kind,
        UUID.randomUUID());
  }

  private void collectedAgo(Login rider, String amount, int hours) throws Exception {
    collected(rider, amount);
    byHand(
        "update rider_cash_entry set recorded_at = now() - make_interval(hours => ?) where"
            + " account_id = ? and amount = ?::numeric",
        hours,
        rider.id(),
        amount);
  }

  private List<String> lateIds() {
    return read("/api/v1/admin/rider-cash?show=late&size=100", finance)
        .path("riders")
        .findValuesAsText("accountId");
  }

  private Reply handIn(
      Login rider, String what, String amount, String method, String reference, String photo) {
    return form(
        RIDERS + rider.id() + "/" + what,
        Map.of("amount", amount, "method", method, "reference", reference),
        photo,
        finance.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private Reply handIn(Login rider, String what, String key, String photo) {
    return form(
        RIDERS + rider.id() + "/" + what,
        Map.of("amount", "10", "method", "cash"),
        photo,
        finance.token(),
        "Idempotency-Key",
        key);
  }

  private Reply correct(Login rider, String entry, String amount, Login person) {
    return call(
        "POST",
        RIDERS + rider.id() + "/cash/" + entry + "/corrections",
        Map.of("amount", amount, "reasonCode", "typed_wrong"),
        person.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private Reply shortage(Login rider, String amount, Login person) {
    return call(
        "POST",
        RIDERS + rider.id() + "/cash-shortages",
        Map.of("amount", amount, "reason", "The rider lost the bag"),
        person.token());
  }

  /** Nobody can agree to something about a rider without knowing the rider. */
  private void namesTheRider(String request, Login rider) {
    JsonNode fact =
        read("/api/v1/admin/approvals/" + request, admin).path("sheet").path("facts").get(0);
    assertThat(fact.path("kind").asText()).isEqualTo("rider");
    assertThat(fact.path("value").asText()).isEqualTo("Launch Rider");
    assertThat(fact.path("recordId").asText()).isEqualTo(rider.id().toString());
  }

  private Reply approve(String request, Login person) {
    return call("POST", "/api/v1/admin/approvals/" + request + "/approve", null, person.token());
  }

  private Reply cashout(Login rider, int rupees) {
    return call("POST", "/api/v1/rider/wallet/cashout", Map.of("amount", rupees), rider.token());
  }

  private UUID requested(Login rider, int rupees) {
    return UUID.fromString(data(cashout(rider, rupees)).path("id").asText());
  }

  private Reply step(UUID cashout, Map<String, Object> decision, Login person) {
    return call("POST", CASHOUTS + "/" + cashout, decision, person.token());
  }

  /** The request to a second person, with its number. */
  private String askToPay(UUID cashout) {
    return data(call(
            "POST",
            CASHOUTS + "/" + cashout + "/approval",
            Map.of("reason", "Pay"),
            finance.token()))
        .path("id")
        .asText();
  }

  private static Map<String, Object> pay(String reference) {
    return Map.of(
        "decision", "paid", "reference", reference, "paidOn", LocalDate.now(INDIA).toString());
  }

  private JsonNode detail(UUID cashout) {
    return read(CASHOUTS + "/" + cashout, finance);
  }

  private JsonNode account(Login rider) {
    return read(RIDERS + rider.id() + "/cash", finance);
  }

  private String newest(Login rider) {
    return account(rider).path("entries").get(0).path("id").asText();
  }

  private int balance(Login rider) {
    return number("select balance from rider_wallet where account_id = ?", rider.id());
  }

  private String sums(Login rider) {
    return text(
        "select concat_ws(' ', coalesce(sum(amount), 0.00), coalesce(sum(owed), 0.00)) from"
            + " rider_cash_entry where account_id = ?",
        rider.id());
  }

  private JsonNode read(String path, Login person) {
    return data(call("GET", path, null, person.token()));
  }

  private static JsonNode data(Reply reply) {
    ready(reply);
    return reply.body().path("data");
  }

  private static String refused(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(409);
    return reply.body().path("message").asText();
  }
}
