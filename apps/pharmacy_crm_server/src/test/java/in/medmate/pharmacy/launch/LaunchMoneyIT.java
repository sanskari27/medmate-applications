package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.application.orders.OrderExpiry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class LaunchMoneyIT extends LaunchIT {

  @Autowired private TransactionTemplate transactions;
  @Autowired private CustomerWallet wallets;
  @Autowired private OrderExpiry expiry;

  @Test
  void acceptingAnOnlineOrderKeepsACounterSaleMadeMeanwhile() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    UUID order =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 3, "15");
    CountDownLatch selling = new CountDownLatch(1);
    CompletableFuture<Void> counter =
        CompletableFuture.runAsync(
            () ->
                transactions.executeWithoutResult(
                    state -> {
                      jdbc.queryForList("select id from pharmacy where id = ? for update", shop);
                      jdbc.update(
                          "update inventory_batch set qty = qty - 6, paid_qty = paid_qty - 6,"
                              + " version = version + 1 where pharmacy_id = ?",
                          shop);
                      selling.countDown();
                      pause(1_500);
                    }));
    selling.await();
    Reply accepted = accept(owner, order);
    counter.join();
    assertThat(accepted.status()).isEqualTo(200);
    assertThat(onHand(shop, product)).isEqualTo(1);
  }

  @Test
  void parallelCashoutsPayTheBalanceOnce() throws Exception {
    Login rider = rider();
    jdbc.update("insert into rider_wallet values (?, 500, now())", rider.id());
    List<Reply> replies =
        together(
            8,
            () ->
                call("POST", "/api/v1/rider/wallet/cashout", Map.of("amount", 500), rider.token()));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(number("select sum(amount) from rider_cashout where account_id = ?", rider.id()))
        .isEqualTo(500);
  }

  @Test
  void aCashoutIsDecidedOnce() throws Exception {
    Login rider = rider();
    Login admin = login("admin");
    jdbc.update("insert into rider_wallet values (?, 0, now())", rider.id());
    UUID cashout = UUID.randomUUID();
    jdbc.update(
        "insert into rider_cashout (id, account_id, amount, status, payout_kind, upi_id,"
            + " created_at) values (?, ?, 500, 'requested', 'upi', 'launch@upi', now())",
        cashout,
        rider.id());
    AtomicInteger turn = new AtomicInteger();
    List<Reply> replies =
        together(
            8,
            () ->
                call(
                    "POST",
                    "/api/v1/admin/rider-cashouts/" + cashout,
                    Map.of("decision", turn.getAndIncrement() % 2 == 0 ? "paid" : "rejected"),
                    admin.token()));
    assertThat(count(replies, 200)).isEqualTo(1);
    String status = text("select status from rider_cashout where id = ?", cashout);
    assertThat(number("select balance from rider_wallet where account_id = ?", rider.id()))
        .isEqualTo("rejected".equals(status) ? 500 : 0);
  }

  @Test
  void parallelCheckoutsCannotSpendTheSameCredit() throws Exception {
    UUID customer = login("customer").id();
    wallet(customer, 100);
    AtomicInteger taken = new AtomicInteger();
    together(
        8,
        () -> {
          taken.addAndGet(wallets.debit(customer, 80));
          return new Reply(200, null);
        });
    assertThat(taken).hasValue(100);
    assertThat(number("select balance from customer_wallet where customer_id = ?", customer))
        .isZero();
  }

  @Test
  void cancellingReturnsTheCreditAndTheCouponOnce() throws Exception {
    Login customer = login("customer");
    UUID shop = pharmacy(login("pharmacy").id());
    wallet(customer.id(), 0);
    UUID order =
        placed(customer.id(), null, shop, "CONFIRMATION_PENDING", stock(shop, 10), 2, "15");
    jdbc.update("update customer_order set wallet_spent = 40 where id = ?", order);
    UUID coupon = coupon();
    jdbc.update(
        "insert into coupon_redemption (id, coupon_id, customer_id, order_total, discount,"
            + " redeemed_at, idempotency_key) values (?, ?, ?, 30, 0, now(), ?)",
        UUID.randomUUID(),
        coupon,
        customer.id(),
        order.toString());
    String path = "/api/v1/customer/orders/" + order + "/cancel";
    List<Reply> replies = together(4, () -> call("POST", path, null, customer.token()));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(balance(customer.id())).isEqualTo(40);
    assertThat(number("select count(*) from coupon_redemption where coupon_id = ?", coupon))
        .isZero();
  }

  @Test
  void rewardsArriveWithTheFirstDelivery() throws Exception {
    Login friend = login("customer");
    Login customer = login("customer");
    wallet(friend.id(), 0);
    wallet(customer.id(), 0);
    jdbc.update(
        "update customer_wallet set referred_by = ? where customer_id = ?",
        friend.id(),
        customer.id());
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 10);
    deliver(customer.id(), shop, product);
    assertThat(balance(customer.id())).isEqualTo(115);
    assertThat(balance(friend.id())).isEqualTo(100);
    deliver(customer.id(), shop, product);
    assertThat(balance(customer.id())).isEqualTo(130);
    assertThat(balance(friend.id())).isEqualTo(100);
  }

  @Test
  void codIsPaidOnlyWhenTheRiderConfirmsTheAmountAndTheCashIsOwed() throws Exception {
    Login rider = rider();
    Login admin = login("admin");
    UUID shop = pharmacy(login("pharmacy").id());
    jdbc.update("insert into rider_wallet values (?, 500, now())", rider.id());
    UUID order =
        placed(
            login("customer").id(),
            rider.id(),
            shop,
            "RIDER_ARRIVED_CUSTOMER",
            stock(shop, 30),
            20,
            "15");
    String path = "/api/v1/rider/orders/" + order + "/payment";
    Reply opened = call("POST", path, null, rider.token());
    assertThat(opened.body().path("data").path("paymentStatus").asText()).isEqualTo("PENDING");
    assertThat(call("POST", path, Map.of("amount", "299.00"), rider.token()).status())
        .isEqualTo(400);
    for (int at = 0; at < 2; at++) {
      Reply paid = call("POST", path, Map.of("amount", "300.00"), rider.token());
      assertThat(paid.body().path("data").path("paymentStatus").asText()).isEqualTo("PAID");
    }
    assertThat(held(rider)).isEqualTo("300.00");
    assertThat(
            call("POST", "/api/v1/rider/wallet/cashout", Map.of("amount", 201), rider.token())
                .status())
        .isEqualTo(400);
    assertThat(
            call("POST", "/api/v1/rider/wallet/cashout", Map.of("amount", 200), rider.token())
                .status())
        .isEqualTo(200);

    String deposit = "/api/v1/admin/riders/" + rider.id() + "/cash-deposits";
    assertThat(call("POST", deposit, Map.of("amount", "10"), rider.token()).status())
        .isEqualTo(403);
    assertThat(
            call(
                    "POST",
                    deposit,
                    Map.of("amount", "301"),
                    admin.token(),
                    "Idempotency-Key",
                    "desk-1")
                .status())
        .isEqualTo(400);
    assertThat(
            call(
                    "POST",
                    deposit,
                    Map.of("amount", "300"),
                    admin.token(),
                    "Idempotency-Key",
                    "desk-1")
                .status())
        .isEqualTo(200);
    assertThat(held(rider)).isEqualTo("0.00");
  }

  @Test
  void supportCanCancelAfterThePharmacyAccepted() throws Exception {
    Login owner = login("pharmacy");
    Login admin = login("admin");
    Login rider = rider();
    Login customer = login("customer");
    UUID shop = pharmacy(owner.id());
    String product = stock(shop, 10);
    UUID order = placed(customer.id(), null, shop, "CONFIRMATION_PENDING", product, 3, "15");
    assertThat(accept(owner, order).status()).isEqualTo(200);
    assertThat(onHand(shop, product)).isEqualTo(7);
    jdbc.update(
        "update customer_order set status = 'RIDER_ASSIGNED', rider_account_id = ? where id = ?",
        rider.id(),
        order);
    jdbc.update("insert into rider_duty values (?, true)", rider.id());

    String path = "/api/v1/admin/orders/" + order + "/cancel";
    assertThat(call("POST", path, Map.of("reason", "x"), customer.token()).status()).isEqualTo(403);
    assertThat(call("POST", path, Map.of(), admin.token()).status()).isEqualTo(400);
    assertThat(call("POST", path, Map.of("reason", "Shop closed"), admin.token()).status())
        .isEqualTo(200);
    assertThat(call("POST", path, Map.of("reason", "Shop closed"), admin.token()).status())
        .isEqualTo(409);
    assertThat(onHand(shop, product)).isEqualTo(10);
    assertThat(number("select count(*) from rider_duty where account_id = ? and busy", rider.id()))
        .isZero();
    assertThat(
            text(
                "select actor_account_id::text from customer_order_event"
                    + " where order_id = ? and status = 'CANCELLED'",
                order))
        .isEqualTo(admin.id().toString());
  }

  @Test
  void supportCanFindAnotherRiderAndResetALockedCode() throws Exception {
    Login admin = login("admin");
    Login rider = rider();
    UUID shop = pharmacy(login("pharmacy").id());
    UUID order =
        placed(
            login("customer").id(), rider.id(), shop, "RIDER_ASSIGNED", stock(shop, 10), 1, "15");
    jdbc.update("insert into rider_duty values (?, true)", rider.id());
    jdbc.update("update customer_order set delivery_otp_attempts = 5 where id = ?", order);
    String path = "/api/v1/admin/orders/" + order;
    assertThat(call("POST", path + "/delivery-code", null, admin.token()).status()).isEqualTo(200);
    assertThat(number("select delivery_otp_attempts from customer_order where id = ?", order))
        .isZero();
    assertThat(
            call("POST", path + "/reassign", Map.of("reason", "Rider ill"), admin.token()).status())
        .isEqualTo(200);
    assertThat(text("select status from customer_order where id = ?", order))
        .isEqualTo("ASSIGNING_RIDER");
    assertThat(
            number(
                "select count(*) from order_offers where order_id = ? and closed_at is null",
                order))
        .isEqualTo(1);
    assertThat(number("select count(*) from rider_duty where account_id = ? and busy", rider.id()))
        .isZero();
  }

  @Test
  void ordersNobodyAnswersAreCancelledAndTheirCreditReturned() throws Exception {
    Login customer = login("customer");
    wallet(customer.id(), 0);
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 10);
    UUID stale = placed(customer.id(), null, shop, "CONFIRMATION_PENDING", product, 1, "15");
    UUID fresh = placed(customer.id(), null, shop, "CONFIRMATION_PENDING", product, 1, "15");
    jdbc.update(
        "update customer_order set wallet_spent = 25, updated_at = now() - interval '3 hours'"
            + " where id = ?",
        stale);
    expiry.sweep();
    assertThat(text("select status from customer_order where id = ?", stale))
        .isEqualTo("CANCELLED");
    assertThat(text("select status from customer_order where id = ?", fresh))
        .isEqualTo("CONFIRMATION_PENDING");
    assertThat(balance(customer.id())).isEqualTo(25);
  }

  @Test
  void openingTheOrderListDoesNotReviveACancelledOrder() throws Exception {
    Login customer = login("customer");
    UUID shop = pharmacy(login("pharmacy").id());
    UUID order =
        placed(customer.id(), null, shop, "PRESCRIPTION_PENDING", stock(shop, 10), 1, "15");
    UUID upload = UUID.randomUUID();
    jdbc.update(
        "insert into prescription_upload (id, account_id, object_key, content_type, file_name,"
            + " status, created_at, reviewed_at, reviewer_account_id,"
            + " expires_on) values (?, ?, ?, 'image/png', 'rx.png', 'approved', now(), now(), ?,"
            + " current_date + 30)",
        upload,
        customer.id(),
        upload.toString(),
        customer.id());
    jdbc.update("update customer_order set prescription_upload_id = ? where id = ?", upload, order);
    CountDownLatch cancelling = new CountDownLatch(1);
    CompletableFuture<Void> cancel =
        CompletableFuture.runAsync(
            () ->
                transactions.executeWithoutResult(
                    state -> {
                      jdbc.update(
                          "update customer_order set status = 'CANCELLED', version = version + 1"
                              + " where id = ?",
                          order);
                      cancelling.countDown();
                      pause(1_000);
                    }));
    cancelling.await();
    Reply listed = call("GET", "/api/v1/customer/orders", null, customer.token());
    cancel.join();
    assertThat(listed.status()).isEqualTo(200);
    assertThat(text("select status from customer_order where id = ?", order))
        .isEqualTo("CANCELLED");
  }

  private void deliver(UUID customer, UUID shop, String product) throws Exception {
    Login rider = rider();
    UUID order = placed(customer, rider.id(), shop, "RIDER_ARRIVED_CUSTOMER", product, 1, "200");
    jdbc.update(
        "update customer_order set delivery_otp_matched = true, payment_status = 'PAID'"
            + " where id = ?",
        order);
    assertThat(
            call("POST", "/api/v1/rider/orders/" + order + "/deliver", null, rider.token())
                .status())
        .isEqualTo(200);
  }

  private Reply accept(Login owner, UUID order) {
    return call(
        "POST",
        "/api/v1/pharmacy/online-orders/" + order + "/decision",
        Map.of("decision", "accept"),
        owner.token());
  }

  private int balance(UUID customer) {
    return number("select balance from customer_wallet where customer_id = ?", customer);
  }

  private String held(Login rider) {
    return call("GET", "/api/v1/rider/cash", null, rider.token())
        .body()
        .path("data")
        .path("held")
        .asText();
  }

  private UUID coupon() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into coupon (id, code, title, discount_type, discount_value, pharmacy_scope,"
            + " active, banner_key, banner_content_type, created_at, updated_at)"
            + " values (?, ?, 'Launch', 'flat', 10, 'all', true, 'b', 'image/png', now(), now())",
        id,
        code());
    return id;
  }

  private static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
