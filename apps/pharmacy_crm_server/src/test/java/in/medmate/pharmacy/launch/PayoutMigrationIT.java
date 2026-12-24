package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** V57 and V58 on a database with every kind of payout from before it, in a schema of its own. */
class PayoutMigrationIT extends OldDatabase {

  private static final String ANNA = "+919000000001";
  private static final String BELA = "+919000000002";

  private int orders;

  PayoutMigrationIT() {
    super("payouts", "56");
  }

  @Test
  void everyOldRowKeepsItsMoney() {
    UUID anna = account(ANNA, "admin", false);
    UUID bela = account(BELA, "admin", false);
    UUID one = shop("One", false);
    UUID two = shop("Two", false);
    UUID locked = shop("Locked", true);

    // One transfer in two steps, typed in two ways, and the same reference for a second shop (D26).
    UUID first = row(one, "100.10", "0", "paid", "NEFT 77", "2026-11-02 10:00+05:30", anna, null);
    row(one, "50.05", "10.00", "paid", "neft77 ", "2026-11-03 10:00+05:30", bela, null);
    row(two, "70.00", "0", "paid", "NEFT 77", "2026-11-02 10:00+05:30", anna, null);
    // Paid without a reference, twice.
    row(one, "9.99", "0", "paid", null, "2026-11-04 23:50+05:30", null, null);
    row(one, "1.01", "0", "paid", " ", "2026-11-05 09:00+05:30", null, null);
    // Paid after a second person agreed: to both, and to one of two orders with one reference.
    UUID both = request(locked, anna, "approved");
    agreed(row(locked, "3.00", "0", "paid", "UTR 5", "2026-11-06 09:00+05:30", bela, both));
    agreed(row(locked, "4.00", "0", "paid", "UTR 5", "2026-11-06 09:00+05:30", bela, both));
    UUID half = request(one, anna, "approved");
    agreed(row(locked, "5.00", "0", "paid", "UTR 6", "2026-11-07 09:00+05:30", bela, half));
    row(locked, "6.00", "0", "paid", "UTR 6", "2026-11-07 09:00+05:30", bela, null);
    // Asked, but never agreed.
    UUID never = request(two, bela, "expired");
    row(locked, "7.00", "0", "paid", "UTR 7", "2026-11-08 09:00+05:30", bela, never);
    // Never paid: free, waiting for approval, approved.
    UUID due = row(one, "33.33", "3.33", "due", null, null, null, null);
    UUID waits = request(two, anna, "waiting");
    row(two, "6000.00", "0", "due", null, null, null, waits);
    UUID agreed = request(two, anna, "approved");
    UUID sent = row(two, "5500.00", "0", "due", null, null, null, agreed);
    agreed(sent);
    row(locked, "12.00", "0", "due", null, null, null, null);
    // Everything came back before the payment.
    row(one, "20.00", "20.00", "due", null, null, null, null);
    UUID cashout = request(one, anna, "waiting");
    db.update("update approval_request set type = 'cashout.pay' where id = ?", cashout);

    String dueBefore = text("select sum(net)::text from pharmacy_payout where status = 'due'");
    String paidBefore = text("select sum(net)::text from pharmacy_payout where status = 'paid'");
    List<String> rowsBefore =
        db.queryForList(
            "select concat_ws(' ', id, gross, returned, commission, net) from pharmacy_payout"
                + " order by id",
            String.class);

    migrate();

    // To the paisa: every row, the sum that is due or on its way, and the sum that was paid.
    assertThat(
            db.queryForList(
                "select concat_ws(' ', id, gross, returned, commission, net) from pharmacy_payout"
                    + " order by id",
                String.class))
        .isEqualTo(rowsBefore);
    assertThat(text("select sum(amount)::text from payout_movement where kind <> 'payment'"))
        .isEqualTo(text("select (" + dueBefore + " + " + paidBefore + ")::text"));
    assertThat(text("select (-sum(amount))::text from payout_movement where kind = 'payment'"))
        .isEqualTo(paidBefore);
    assertThat(text("select sum(amount)::text from payout_movement")).isEqualTo(dueBefore);
    assertThat(
            number(
                "select count(*) from pharmacy_payment p where total <> (select sum(amount) from"
                    + " pharmacy_payment_item i where i.payment_id = p.id)"))
        .isZero();

    // One payment for each shop and transfer, with the last person and time.
    assertThat(
            db.queryForList(
                "select concat_ws(' ', s.name, p.status, p.total, coalesce(btrim(p.reference),"
                    + " 'none'), p.paid_on, a.phone) from pharmacy_payment p join pharmacy s on"
                    + " s.id = p.pharmacy_id left join account a on a.id = p.paid_by"
                    + " order by s.name, p.paid_at nulls last",
                String.class))
        .containsExactly(
            "Locked paid 7.00 UTR 5 2026-11-06 " + BELA,
            "Locked paid 11.00 UTR 6 2026-11-07 " + BELA,
            "Locked paid 7.00 UTR 7 2026-11-08 " + BELA,
            "One paid 140.15 neft77 2026-11-03 " + BELA,
            "One paid 9.99 none 2026-11-04",
            "One paid 1.01 none 2026-11-05",
            "Two paid 70.00 NEFT 77 2026-11-02 " + ANNA,
            // Somebody may have made this transfer already, so nobody can prepare it again.
            "Two sent 5500.00 none");
    // The person who agreed stays readable where one request covers the whole payment.
    assertThat(
            db.queryForList(
                "select concat_ws(' ', reference, approval_id, second_person, approved_at is not"
                    + " null) from pharmacy_payment where pharmacy_id = '"
                    + locked
                    + "' order by reference",
                String.class))
        .containsExactly("UTR 5 " + both + " t t", "UTR 6 f f", "UTR 7 f f");
    assertThat(number("select count(*) from pharmacy_payout where payment_id is null"))
        .isEqualTo(4);
    // Nobody can use the shared reference for a new payment.
    assertThat(db.queryForList("select reference_key from used_reference", String.class))
        .containsExactlyInAnyOrder("NEFT77", "UTR5", "UTR6", "UTR7");
    // What was typed stays readable.
    assertThat(text("select old_reference from pharmacy_payout where id = '" + first + "'"))
        .isEqualTo("NEFT 77");

    // The open request ends, and only this kind of request.
    assertThat(
            text("select state || ': ' || note from approval_request where id = '" + waits + "'"))
        .isEqualTo("failed: Payouts are prepared in a new way. Prepare the payment again.");
    assertThat(text("select state from approval_request where id = '" + agreed + "'"))
        .isEqualTo("approved");
    assertThat(text("select state from approval_request where id = '" + cashout + "'"))
        .isEqualTo("waiting");
    // A locked shop is paid nothing (12 rule 10).
    assertThat(db.queryForList("select pharmacy_id from payout_hold", UUID.class))
        .containsExactly(locked);
    assertThat(number("select count(*) from payout_entry where held and payment_id is null"))
        .isEqualTo(1);

    // What finance and the shop read on the first day.
    assertThat(
            text(
                "select concat_ws(' ', goods, discount, returned, commission, net, later, held)"
                    + " from payout_order where id = '"
                    + due
                    + "'"))
        .isEqualTo("33.33 0.00 3.33 0.00 30.00 0 f");
    assertThat(number("select count(*) from payout_order where payment_status = 'paid'"))
        .isEqualTo(10);
  }

  private UUID shop(String name, boolean locked) {
    UUID id = UUID.randomUUID();
    db.update(
        "insert into pharmacy (id, owner_account_id, verification_status, created_at, name)"
            + " values (?, ?, 'approved', now(), ?)",
        id,
        account("+91" + LaunchIT.phone(), "pharmacy", locked),
        name);
    return id;
  }

  private UUID request(UUID shop, UUID by, String state) {
    UUID id = UUID.randomUUID();
    db.update(
        "insert into approval_request (id, type, state, target_type, target_id, receiver_type,"
            + " receiver_id, amount, saved, reason, asked_by, asked_at, single_admin, decided_at)"
            + " values (?, 'payout.pay', ?, 'pharmacy', ?, 'pharmacy', ?, 6000, '{}', 'Pay day',"
            + " ?, now() - interval '25 hours', true, case when ? = 'waiting' then null else now()"
            + " end)",
        id,
        state,
        shop + state,
        shop,
        by,
        state);
    return id;
  }

  private void agreed(UUID payout) {
    db.update("update pharmacy_payout set approved_at = paid_at where id = ?", payout);
    db.update(
        "update pharmacy_payout set approved_at = now() where id = ? and paid_at is null", payout);
  }

  private UUID row(
      UUID shop,
      String gross,
      String returned,
      String status,
      String reference,
      String paidAt,
      UUID paidBy,
      UUID request) {
    UUID order = UUID.randomUUID();
    db.update(
        "insert into customer_order (id, account_id, checkout_key, payment_method, delivery_type,"
            + " status, currency, merchandise, delivery_fee, discount, platform_fee, extra_fee,"
            + " payable, wallet_spent, payment_status, patient_name, patient_phone, delivery_otp,"
            + " delivery_otp_attempts, delivery_otp_matched, reward_granted, created_at,"
            + " updated_at) values (?, ?, ?, 'COD', 'STANDARD', 'DELIVERED', 'INR', 1, 0, 0, 0, 0,"
            + " 1, 0, 'PAID', 'Asha', '9800011122', '1234', 0, true, false, now(), now())",
        order,
        account("+91" + LaunchIT.phone(), "customer", false),
        "k" + orders++);
    UUID id = UUID.randomUUID();
    db.update(
        "insert into pharmacy_payout (id, order_id, pharmacy_id, gross, returned,"
            + " commission_percent, commission, net, status, delivered_at, paid_at, paid_by,"
            + " reference, approval_id) values (?, ?, ?, ?::numeric, ?::numeric, 0, 0, ?::numeric -"
            + " ?::numeric, ?, now() - interval '9 days', ?::timestamptz, ?, ?, ?)",
        id,
        order,
        shop,
        gross,
        returned,
        gross,
        returned,
        status,
        paidAt,
        paidBy,
        reference,
        request);
    return id;
  }
}
