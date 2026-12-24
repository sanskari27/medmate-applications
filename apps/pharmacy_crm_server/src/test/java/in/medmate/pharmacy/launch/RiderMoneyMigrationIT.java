package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** V59 on a database with every kind of cash entry and cash-out from before it. */
@ExtendWith(OutputCaptureExtension.class)
class RiderMoneyMigrationIT extends OldDatabase {

  RiderMoneyMigrationIT() {
    super("cash", "58");
  }

  @Test
  void everyOldRowKeepsItsMoneyAndItsState() {
    UUID finance = account("+919000000001", "admin", false);
    UUID rider = account("+919000000002", "rider", false);
    // Without the orders and requests that these rows belong to.
    db.execute("set session_replication_role = replica");
    cash(rider, "500.50", "collected", UUID.randomUUID(), "3 days");
    cash(rider, "-300.25", "deposited", null, "2 days");
    db.update("insert into rider_wallet values (?, 700, now())", rider);
    UUID waits = cashout(rider, "requested", null, null);
    UUID agreed = cashout(rider, "requested", finance, null);
    UUID paid = cashout(rider, "paid", null, finance);
    UUID rejected = cashout(rider, "rejected", null, finance);
    db.execute("set session_replication_role = origin");
    String cashouts =
        "select string_agg(concat_ws(' ', id, account_id, amount, account_number, created_at,"
            + " decided_at, decided_by), ',' order by id) from rider_cashout";
    String entries =
        "select string_agg(concat_ws(' ', id, account_id, amount, kind, order_id, recorded_at),"
            + " ',' order by id) from rider_cash_entry";
    String wallet =
        "select string_agg(concat_ws(' ', id, account_id, amount, kind, cashout_id), ','"
            + " order by id) from rider_wallet_entry";
    List<String> before = List.of(text(cashouts), text(entries), text(wallet));

    migrate();

    assertThat(List.of(text(cashouts), text(entries), text(wallet))).isEqualTo(before);
    assertThat(text("select balance::text from rider_wallet")).isEqualTo("700");
    assertThat(text("select concat_ws(' ', held, owed) from rider_cash_state"))
        .isEqualTo("200.25 0.00");
    assertThat(status(waits)).isEqualTo("requested");
    assertThat(status(paid)).isEqualTo("paid");
    assertThat(status(rejected)).isEqualTo("rejected");
    // Nobody can know if this transfer was made, so it cannot be sent a second time.
    assertThat(status(agreed)).isEqualTo("sent");

    // The start of the server encrypts the numbers of all old rows, also of the finished ones.
    assertThat(db.update("update rider_cashout set account_number = 'enc1:abc'")).isEqualTo(4);
    assertThatThrownBy(() -> db.update("update rider_cashout set account_number = 'enc1:other'"))
        .hasStackTraceContaining("never change");
  }

  /** The released version had no locks, so two people could decide at the same moment. */
  @Test
  void oldMistakesDoNotStopTheReleaseAndAreNamed(CapturedOutput log) {
    UUID finance = account("+919000000001", "admin", false);
    UUID rider = account("+919000000002", "rider", false);
    db.update("insert into rider_wallet values (?, 700, now())", rider);
    db.execute("set session_replication_role = replica");
    // Two deposits of the same cash.
    cash(rider, "300", "collected", UUID.randomUUID(), "3 days");
    cash(rider, "-300", "deposited", null, "2 days");
    cash(rider, "-300", "deposited", null, "2 days");
    UUID twice = cashout(rider, "rejected", null, finance);
    credit(rider, twice, 100);
    UUID paidAndRejected = cashout(rider, "paid", null, finance);
    credit(rider, paidAndRejected, 100);
    UUID askedTwice = cashout(rider, "requested", null, null);
    credit(rider, askedTwice, -100);
    UUID silent = cashout(rider, "requested", null, null);
    db.update("delete from rider_wallet_entry where cashout_id = ?", silent);
    UUID right = cashout(rider, "paid", null, finance);
    db.execute("set session_replication_role = origin");

    migrate();

    assertThat(log.toString())
        .contains(
            "do not add up: "
                + String.join(
                    ", ",
                    List.of(
                        twice.toString(),
                        paidAndRejected.toString(),
                        askedTwice.toString(),
                        silent.toString())))
        .contains("more cash than they collected: " + rider)
        .doesNotContain(right.toString());
    assertThat(text("select held::text from rider_cash_state")).isEqualTo("-300.00");
    // A transfer still comes back once.
    db.update(FAILED, UUID.randomUUID(), rider, right);
    assertThatThrownBy(() -> db.update(FAILED, UUID.randomUUID(), rider, right))
        .hasStackTraceContaining("rider_wallet_return_once");
  }

  private static final String FAILED =
      "insert into rider_wallet_entry (id, account_id, amount, kind, cashout_id, created_at)"
          + " values (?, ?, 100, 'cashout_failed', ?, now())";

  private void credit(UUID rider, UUID cashout, int amount) {
    db.update(
        "insert into rider_wallet_entry (id, account_id, amount, kind, cashout_id, created_at)"
            + " values (?, ?, ?, 'cashout', ?, now())",
        UUID.randomUUID(),
        rider,
        amount,
        cashout);
  }

  private String status(UUID cashout) {
    return text("select status from rider_cashout where id = '" + cashout + "'");
  }

  private void cash(UUID rider, String amount, String kind, UUID order, String ago) {
    db.update(
        "insert into rider_cash_entry (id, account_id, amount, kind, order_id, recorded_by,"
            + " recorded_at) values (?, ?, ?::numeric, ?, ?, ?, now() - ?::interval)",
        UUID.randomUUID(),
        rider,
        amount,
        kind,
        order,
        rider,
        ago);
  }

  private UUID cashout(UUID rider, String status, UUID approver, UUID decider) {
    UUID id = UUID.randomUUID();
    db.update(
        "insert into rider_cashout (id, account_id, amount, status, payout_kind, account_holder,"
            + " account_number, ifsc, created_at, approval_id, approved_at, decided_at,"
            + " decided_by) values (?, ?, 100, ?, 'bank', 'Asha', '123456789012', 'HDFC0001234',"
            + " now() - interval '2 days', ?, case when ? then now() end,"
            + " case when ? then now() end, ?)",
        id,
        rider,
        status,
        approver,
        approver != null,
        decider != null,
        decider);
    db.update(
        "insert into rider_wallet_entry (id, account_id, amount, kind, cashout_id, created_at)"
            + " values (?, ?, -100, 'cashout', ?, now())",
        UUID.randomUUID(),
        rider,
        id);
    if ("rejected".equals(status)) {
      db.update(
          "insert into rider_wallet_entry (id, account_id, amount, kind, cashout_id, created_at)"
              + " values (?, ?, 100, 'cashout', ?, now())",
          UUID.randomUUID(),
          rider,
          id);
    }
    return id;
  }
}
