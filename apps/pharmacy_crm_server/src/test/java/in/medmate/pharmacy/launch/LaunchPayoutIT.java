package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.orders.OfferDispatch;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** What the platform owes to shops and riders, and what a customer may still order. */
class LaunchPayoutIT extends LaunchIT {

  @Autowired private OfferDispatch dispatch;

  @AfterEach
  void clearRates() {
    jdbc.update("delete from rider_daily_bonus_stage");
    jdbc.update("delete from rider_work_rates");
  }

  @Test
  void cardAndUpiAreOffWithoutAGateway() throws Exception {
    Login customer = buyer(pharmacy(login("pharmacy").id()), "15.00");
    ready(
        call(
            "PUT",
            "/api/v1/customer/cart/payment-method",
            Map.of("type", "card"),
            customer.token()));
    assertThat(method(customer, "CARD").path("enabled").asBoolean()).isFalse();
    assertThat(method(customer, "UPI").path("enabled").asBoolean()).isFalse();
    assertThat(method(customer, "COD").path("enabled").asBoolean()).isTrue();
    assertThat(checkout(customer, "card-1").status()).isEqualTo(422);
  }

  @Test
  void cashOnDeliveryStopsAtWhatARiderMayCarry() throws Exception {
    Login customer = buyer(pharmacy(login("pharmacy").id()), "6000.00");
    assertThat(method(customer, "COD").path("enabled").asBoolean()).isFalse();
    assertThat(method(customer, "COD").path("reason").asText()).contains("5000");
    Reply refused = checkout(customer, "cod-1");
    assertThat(refused.status()).isEqualTo(422);
    assertThat(refused.body().path("message").asText()).contains("5000");
  }

  @Test
  void aCustomerCannotStackUpCashOrders() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 100);
    Login customer = shopper(shop, product, 1);
    for (int at = 0; at < 3; at++) {
      ready(checkout(customer, "open-" + at));
      fill(customer, shop, product, 1);
    }
    Reply fourth = checkout(customer, "open-3");
    assertThat(fourth.status()).isEqualTo(409);
    jdbc.update(
        "update customer_order set status = 'DELIVERED' where account_id = ? and checkout_key ="
            + " 'open-0'",
        customer.id());
    ready(checkout(customer, "open-3"));
  }

  @Test
  void aCouponDoesNotDiscountPrescriptionMedicine() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String plain = stock(shop, 10);
    String script = stock(shop, 10);
    jdbc.update(
        "update inventory_product set prescription_required = true where product_id = ?", script);
    String code = code();
    jdbc.update(
        "insert into coupon (id, code, title, discount_type, discount_value, pharmacy_scope,"
            + " active, banner_key, banner_content_type, created_at, updated_at)"
            + " values (?, ?, 'Half', 'pct', 50, 'all', true, 'b', 'image/png', now(), now())",
        UUID.randomUUID(),
        code);
    Login customer = shopper(shop, script, 1);
    ready(call("PUT", "/api/v1/customer/cart/coupon", Map.of("code", code), customer.token()));
    assertThat(cart(customer).path("totals").path("discount").asText()).isEqualTo("0.00");
    fill(customer, shop, plain, 2);
    assertThat(cart(customer).path("totals").path("discount").asText()).isEqualTo("15.00");
  }

  @Test
  void aDeliveredOrderIsOwedToThePharmacyOnce() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    Login admin = login("admin");
    UUID order = delivered(shop, stock(shop, 10), rider());

    JsonNode mine = payouts(owner, "/api/v1/pharmacy/payouts");
    assertThat(mine.path("due").asText()).isEqualTo("30.00");
    assertThat(mine.path("payouts")).hasSize(1);
    assertThat(mine.path("payouts").get(0).path("orderId").asText()).isEqualTo(order.toString());

    // A customer can still complain, so it is not paid before 7 days are over (12 rule 4).
    bank(shop);
    assertThat(prepare(shop, admin).path("problem").asText()).isEqualTo("Nothing is due now.");
    aWeekLater(order);
    List<Reply> made =
        together(
            4,
            () ->
                call(
                    "POST",
                    "/api/v1/admin/payouts/payments",
                    Map.of("pharmacyIds", List.of(shop)),
                    admin.token()));
    assertThat(made.stream().map(reply -> reply.body().path("data").get(0).path("total").asText()))
        .containsOnlyOnce("30.00");
    String payment = text("select id::text from pharmacy_payment where pharmacy_id = ?", shop);
    assertThat(raw("/api/v1/admin/payouts/export?status=due", owner.token())).isEqualTo(403);
    ready(call("POST", "/api/v1/admin/payouts/payments/" + payment + "/sent", null, admin.token()));
    assertThat(pay(payment, "30", "NEFT 1", owner).status()).isEqualTo(403);
    ready(pay(payment, "30", "NEFT 1", admin));
    mine = payouts(owner, "/api/v1/pharmacy/payouts");
    assertThat(mine.path("due").asText()).isEqualTo("0.00");
    assertThat(mine.path("payouts").get(0).path("reference").asText()).isEqualTo("NEFT 1");
    assertThat(mine.path("payouts").get(0).path("status").asText()).isEqualTo("paid");
  }

  @Test
  void aReturnOfAnOnlineOrderLowersWhatTheShopIsOwed() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    UUID order =
        placed(
            login("customer").id(), null, shop, "CONFIRMATION_PENDING", stock(shop, 10), 2, "15");
    ready(
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token()));
    String bill = text("select number from bill where order_id = ?", order);
    String returns = "/pharmacy/bills/" + bill + "/returns";
    Map<String, Object> one = Map.of("lines", List.of(Map.of("position", 0, "qty", 1)));
    assertThat(call("POST", returns, one, owner.token()).status()).isEqualTo(409);

    finish(order, rider());
    ready(call("POST", returns, one, owner.token()));
    assertThat(payouts(owner, "/api/v1/pharmacy/payouts").path("due").asText()).isEqualTo("15.00");
    // 12 AC-2 and rule 3: the payment is fixed, so a later return lowers the next one.
    Login admin = login("admin");
    bank(shop);
    aWeekLater(order);
    String payment = prepare(shop, admin).path("paymentId").asText();
    ready(call("POST", returns, one, owner.token()));
    ready(call("POST", "/api/v1/admin/payouts/payments/" + payment + "/sent", null, admin.token()));
    ready(pay(payment, "15.00", "NEFT of " + payment, admin));
    JsonNode mine = payouts(owner, "/api/v1/pharmacy/payouts");
    assertThat(mine.path("due").asText()).isEqualTo("-15.00");
    assertThat(mine.path("payouts").get(0).path("net").asText()).isEqualTo("15.00");
    assertThat(mine.path("payouts").get(0).path("later").asText()).isEqualTo("-15.00");
    assertThat(prepare(shop, admin).path("problem").asText())
        .isEqualTo(
            "This pharmacy owes MedMate ₹15.00. New orders must cover it before anything is paid.");
    earned(shop, "100");
    assertThat(prepare(shop, admin).path("total").asText()).isEqualTo("85.00");
    // Both packs are back, so there is nothing left to return.
    assertThat(call("POST", returns, one, owner.token()).status()).isEqualTo(400);
  }

  @Test
  void aRiderGetsTheDailyBonusOnceAtTheStage() throws Exception {
    jdbc.update("insert into rider_daily_bonus_stage values (2, 75)");
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 10);
    Login rider = rider();
    delivered(shop, product, rider);
    assertThat(earned(rider)).isZero();
    delivered(shop, product, rider);
    assertThat(earned(rider)).isEqualTo(75);
    delivered(shop, product, rider);
    assertThat(earned(rider)).isEqualTo(75);
  }

  @Test
  void anOfferPaysForTheTripToTheCustomer() throws Exception {
    jdbc.update("insert into rider_work_rates values (1, 20, 10, now())");
    UUID shop = pharmacy(login("pharmacy").id());
    UUID order =
        placed(login("customer").id(), null, shop, "ASSIGNING_RIDER", stock(shop, 10), 1, "15");
    jdbc.update(
        "update customer_order set customer_latitude = 13.0166, customer_longitude = 77.5946 where"
            + " id = ?",
        order);
    // Only eight riders get an offer, so riders left by other tests must not take the places.
    jdbc.update("update rider_profile set online = false");
    Login rider = rider();
    jdbc.update(
        "insert into rider_location (account_id, latitude, longitude, recorded_at)"
            + " values (?, 12.9716, 77.5946, now())",
        rider.id());
    dispatch.open(order);
    dispatch.run(Instant.now().plusSeconds(1));
    // The rider stands at the shop. The customer is 5 km away: 20 + 5 x 10.
    assertThat(
            number(
                "select earn_rupees from rider_ride_offers where order_id = ? and rider_id"
                    + " = ?",
                order,
                rider.id()))
        .isEqualTo(70);
  }

  @Test
  void aReferralNeedsAnOrderOfHealthProductsAbove199() throws Exception {
    Login friend = login("customer");
    Login customer = login("customer");
    wallet(friend.id(), 0);
    wallet(customer.id(), 0);
    jdbc.update(
        "update customer_wallet set referred_by = ? where customer_id = ?",
        friend.id(),
        customer.id());
    UUID shop = pharmacy(login("pharmacy").id());
    finish(
        placed(customer.id(), null, shop, "ASSIGNING_RIDER", stock(shop, 10), 1, "199"), rider());
    assertThat(number("select balance from customer_wallet where customer_id = ?", friend.id()))
        .isZero();
  }

  private JsonNode payouts(Login who, String path) {
    Reply reply = call("GET", path, null, who.token());
    ready(reply);
    return reply.body().path("data");
  }

  private JsonNode cart(Login customer) {
    Reply reply = call("GET", "/api/v1/customer/cart", null, customer.token());
    ready(reply);
    return reply.body().path("data").has("cart")
        ? reply.body().path("data").path("cart")
        : reply.body().path("data");
  }

  private JsonNode method(Login customer, String type) {
    for (JsonNode row : cart(customer).path("paymentMethods")) {
      if (type.equals(row.path("type").asText())) {
        return row;
      }
    }
    throw new IllegalStateException(type + " is missing");
  }

  private Login buyer(UUID shop, String price) throws Exception {
    String product = stock(shop, 10);
    jdbc.update("update inventory_batch set mrp = 9000 where product_id = ?", product);
    jdbc.update(
        "update inventory_product set online_mrp = 9000, online_price = ?::numeric where"
            + " product_id = ?",
        price,
        product);
    return shopper(shop, product, 1);
  }

  private int earned(Login rider) {
    return number(
        "select coalesce(sum(balance), 0) from rider_wallet where account_id = ?", rider.id());
  }

  private UUID delivered(UUID shop, String product, Login rider) throws Exception {
    UUID order = placed(login("customer").id(), null, shop, "ASSIGNING_RIDER", product, 2, "15");
    finish(order, rider);
    return order;
  }

  /** The time of a delivery never changes, so the trigger is away for this one statement. */
  private void aWeekLater(UUID order) {
    jdbc.execute(
        "set session_replication_role = replica; update pharmacy_payout set delivered_at ="
            + " delivered_at - interval '7 days' where order_id = '"
            + order
            + "'; reset session_replication_role");
  }

  private void finish(UUID order, Login rider) {
    jdbc.update(
        "update customer_order set rider_account_id = ?, status = 'RIDER_ARRIVED_CUSTOMER',"
            + " payment_status = 'PAID', delivery_otp_matched = true where id = ?",
        rider.id(),
        order);
    ready(call("POST", "/api/v1/rider/orders/" + order + "/deliver", null, rider.token()));
  }
}
