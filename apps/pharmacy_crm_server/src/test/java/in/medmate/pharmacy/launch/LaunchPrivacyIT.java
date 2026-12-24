package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LaunchPrivacyIT extends LaunchIT {

  @Test
  void deletingAnAccountRemovesThePersonAndKeepsTheOrder() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String phone = phone();
    Login customer = login("customer", phone);
    address(customer);
    ready(
        call(
            "PUT",
            "/api/v1/customer/cart/lines",
            Map.of("productId", stock(shop, 5), "qty", 1),
            customer.token()));
    jdbc.update(
        "insert into customer_profile (account_id, email, blood_group, updated_at) values (?,"
            + " 'asha@example.com', 'O+', now())",
        customer.id());
    jdbc.update(
        "insert into customer_family_member (id, account_id, display_name, relation, consent,"
            + " created_at, updated_at) values (?, ?, 'Asha', 'self', true, now(), now())",
        UUID.randomUUID(),
        customer.id());
    jdbc.update(
        "insert into prescription_upload (id, account_id, file_name, content_type, object_key,"
            + " status, created_at) values (?, ?, 'rx.png', 'image/png', ?, 'pending', now())",
        UUID.randomUUID(),
        customer.id(),
        "launch/" + UUID.randomUUID());
    jdbc.update(
        "insert into device_push_token (id, account_id, audience, platform, token, updated_at)"
            + " values (?, ?, 'CUSTOMER', 'IOS', ?, now())",
        UUID.randomUUID(),
        customer.id(),
        "token-" + UUID.randomUUID());
    jdbc.update(
        "insert into send_log (id, at, channel, type, state, phone, receiver, ended_at,"
            + " account_type)"
            + " values (?, now(), 'sms', 'sign_in_code', 'sent', ?, 'x', now(), 'customer'),"
            + " (?, now(), 'sms', 'sign_in_code', 'sent', ?, 'x', now(), 'rider')",
        UUID.randomUUID(),
        "+91" + phone,
        UUID.randomUUID(),
        "+91" + phone);
    UUID order = placed(customer.id(), null, shop, "CONFIRMATION_PENDING", "p1", 1, "15.00");
    shipTo(order);

    assertThat(call("DELETE", "/api/v1/customer/profile", null, customer.token()).status())
        .isEqualTo(409);
    jdbc.update("update customer_order set status = 'DELIVERED' where id = ?", order);
    Reply erased = call("DELETE", "/api/v1/customer/profile", null, customer.token());
    assertThat(erased.status()).as("%s", erased.body()).isLessThan(300);
    assertThat(
            jdbc.queryForList(
                "select account_type from send_log where phone = ?", String.class, "+91" + phone))
        .as("a rider with the same number keeps the own rows")
        .containsExactly("rider");

    for (String table :
        List.of(
            "customer_profile",
            "customer_delivery_address",
            "customer_family_member",
            "prescription_upload",
            "device_push_token",
            "customer_cart_line")) {
      assertThat(number("select count(*) from " + table + " where account_id = ?", customer.id()))
          .as(table)
          .isZero();
    }
    assertThat(
            number(
                "select count(*) from refresh_session where account_id = ? and revoked = false",
                customer.id()))
        .isZero();
    assertThat(text("select display_name from account where id = ?", customer.id())).isNull();
    assertThat(number("select count(*) from account where phone = ?", "+91" + phone)).isZero();
    assertThat(text("select ship_line1 from customer_order where id = ?", order)).isNull();
    // The same phone can start again as a new person.
    Login again = login("customer", phone);
    Reply orders = call("GET", "/api/v1/customer/orders", null, again.token());
    assertThat(orders.status()).isEqualTo(200);
    assertThat(orders.body().path("data").path("orders")).isEmpty();
  }

  @Test
  void ridersSeeContactDetailsOnlyDuringTheirOwnTrip() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login customer = login("customer");
    wallet(customer.id(), 120);
    Login rider = rider();
    jdbc.update(
        "insert into rider_location (account_id, latitude, longitude, recorded_at) values (?,"
            + " 12.9716, 77.5946, now())",
        rider.id());
    UUID order = placed(customer.id(), null, shop, "ASSIGNING_RIDER", "p1", 1, "15.00");
    shipTo(order);

    JsonNode waiting = null;
    for (JsonNode row :
        call("GET", "/api/v1/rider/orders", null, rider.token()).body().path("data")) {
      if (order.toString().equals(row.path("id").asText())) {
        waiting = row;
      }
    }
    assertThat(waiting).isNotNull();
    assertThat(waiting.toString()).doesNotContain("9800011122", "12 Sample", "Asha", "Crocin");
    assertThat(waiting.path("reward").path("walletBalance").asInt()).isZero();
    assertThat(waiting.path("address").path("city").asText()).isEqualTo("Bengaluru");
    assertThat(waiting.path("lines").path(0).path("qty").asInt()).isEqualTo(1);

    jdbc.update(
        "update customer_order set status = 'RIDER_ON_THE_WAY', rider_account_id = ? where id = ?",
        rider.id(),
        order);
    JsonNode carrying = trip(rider, order);
    assertThat(carrying.path("address").path("receiverPhone").asText()).isEqualTo("9800011122");
    assertThat(carrying.path("reward").path("walletBalance").asInt()).isZero();

    jdbc.update("update customer_order set status = 'DELIVERED' where id = ?", order);
    assertThat(trip(rider, order).toString()).doesNotContain("9800011122", "12 Sample", "Crocin");
    assertThat(
            call("GET", "/api/v1/orders/" + order + "/tracking", null, rider.token())
                .body()
                .toString())
        .doesNotContain("9800011122", "12 Sample");
  }

  @Test
  void aCustomerSeesTheRiderOnTheMapOnlyDuringTheTrip() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login customer = login("customer");
    Login rider = rider();
    jdbc.update(
        "insert into rider_location (account_id, latitude, longitude, recorded_at) values (?,"
            + " 12.9716, 77.5946, now())",
        rider.id());
    UUID order = placed(customer.id(), rider.id(), shop, "RIDER_ON_THE_WAY", "p1", 1, "15.00");
    String path = "/api/v1/orders/" + order + "/tracking";
    assertThat(call("GET", path, null, customer.token()).body().at("/data/rider").isObject())
        .isTrue();
    jdbc.update("update customer_order set status = 'DELIVERED' where id = ?", order);
    assertThat(call("GET", path, null, customer.token()).body().at("/data/rider").isObject())
        .isFalse();
  }

  @Test
  void editingAnAddressDoesNotMoveAnOrder() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login customer = shopper(shop, stock(shop, 5), 1);
    Reply placed = checkout(customer, "address");
    assertThat(placed.status()).as("%s", placed.body()).isEqualTo(200);
    String order = placed.body().at("/data/orders/0/id").asText();
    jdbc.update(
        "update customer_delivery_address set line1 = '99 Other Road' where account_id = ?",
        customer.id());
    assertThat(line1(customer, order)).isEqualTo("12 Sample Street");
    jdbc.update("delete from customer_delivery_address where account_id = ?", customer.id());
    assertThat(line1(customer, order)).isEqualTo("12 Sample Street");
  }

  @Test
  void aBlockedShopTakesNoNewOrders() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    Login customer = shopper(shop, stock(shop, 5), 1);
    jdbc.update("update account set disabled = true where id = ?", owner.id());
    assertThat(checkout(customer, "blocked").status()).isBetween(400, 499);
    assertThat(number("select count(*) from customer_order where account_id = ?", customer.id()))
        .isZero();
    assertThat(
            call(
                    "GET",
                    "/api/v1/customer/pharmacies/nearby?latitude=12.9716&longitude=77.5946",
                    null,
                    customer.token())
                .body()
                .toString())
        .doesNotContain(shop.toString());
  }

  @Test
  void everyConsentChangeIsRecorded() throws Exception {
    Login customer = login("customer");
    privacy(customer, true);
    privacy(customer, true);
    privacy(customer, false);
    assertThat(
            jdbc.queryForList(
                "select granted from customer_consent_event where account_id = ? and consent ="
                    + " 'health' order by recorded_at",
                Boolean.class,
                customer.id()))
        .containsExactly(true, false);
  }

  private void privacy(Login customer, boolean health) {
    ready(
        call(
            "PUT",
            "/api/v1/customer/privacy",
            Map.of(
                "permissions",
                Map.of("location", false, "notifications", false, "camera", false),
                "consents",
                Map.of("health", health, "usage", false, "offers", false, "payments", false)),
            customer.token()));
  }

  private String line1(Login customer, String order) {
    return call("GET", "/api/v1/customer/orders/" + order, null, customer.token())
        .body()
        .at("/data/address/line1")
        .asText();
  }

  private JsonNode trip(Login rider, UUID order) {
    return call("GET", "/api/v1/rider/orders/" + order, null, rider.token()).body().path("data");
  }

  private void shipTo(UUID order) {
    jdbc.update(
        "update customer_order set ship_label = 'Home', ship_line1 = '12 Sample Street', ship_line2"
            + " = 'Layout', ship_city = 'Bengaluru', ship_pincode = '560001', ship_receiver_name ="
            + " 'Asha', ship_receiver_phone = '9800011122', customer_latitude = 12.9716,"
            + " customer_longitude = 77.5946 where id = ?",
        order);
  }
}
