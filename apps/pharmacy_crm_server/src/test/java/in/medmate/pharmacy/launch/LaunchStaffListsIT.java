package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Search, filters, order and pages of the staff lists. Other tests share the database, so the rows
 * here are dated far in the past or the future and are named uniquely.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LaunchStaffListsIT extends LaunchIT {

  @Test
  void pharmacyOwnersAreSearchedFilteredAndSorted() throws Exception {
    String admin = login("admin").token();
    String word = "Q" + UUID.randomUUID().toString().substring(0, 8);
    String digits = phone();
    Login clearOwner = login("pharmacy", digits);
    UUID clear = shop(clearOwner, word + " b%x", "2001-01-01T00:00:00Z");
    Login askedOwner = login("pharmacy");
    UUID asked = shop(askedOwner, word + " a", "2002-01-01T00:00:00Z");
    Login blockedOwner = login("pharmacy");
    UUID blocked = shop(blockedOwner, word + " c", "2000-01-01T00:00:00Z");
    jdbc.update(
        "insert into pharmacy_block_request (id, pharmacy_id, reason, status, requested_by,"
            + " requested_at) values (?, ?, 'r', 'open', ?, now())",
        UUID.randomUUID(),
        asked,
        askedOwner.id());
    jdbc.update("update account set disabled = true where id = ?", blockedOwner.id());
    jdbc.update("update pharmacy set verification_status = 'rejected' where id = ?", blocked);
    String list = "/pharmacy-owners?q=" + word;

    assertThat(ids(get(list, admin), "owners", "pharmacyId"))
        .containsExactly(asked, clear, blocked);
    assertThat(ids(get(list + "&sort=newest", admin), "owners", "pharmacyId"))
        .containsExactly(asked, clear, blocked);
    JsonNode second = get(list + "&size=1&page=2", admin);
    assertThat(second.path("total").asLong()).isEqualTo(3);
    assertThat(ids(second, "owners", "pharmacyId")).containsExactly(clear);
    assertThat(second.path("owners").get(0).path("city").asText()).isEqualTo("Mysuru");
    assertThat(second.path("owners").get(0).path("createdAt").asText()).startsWith("2001-01-01");
    for (String state : new String[] {"clear", "requested", "blocked"}) {
      JsonNode found = get(list + "&block=" + state, admin);
      assertThat(found.path("total").asLong()).as(state).isEqualTo(1);
      assertThat(found.path("owners").get(0).path("blockState").asText()).isEqualTo(state);
    }
    assertThat(ids(get(list + "&status=rejected", admin), "owners", "pharmacyId"))
        .containsExactly(blocked);
    assertThat(ids(get("/pharmacy-owners?q=" + word + "%20b%25x", admin), "owners", "pharmacyId"))
        .containsExactly(clear);
    assertThat(get("/pharmacy-owners?q=" + word + "%25", admin).path("total").asLong()).isZero();
    String typed = "%2B91%20" + digits.substring(0, 5) + "%20" + digits.substring(5);
    assertThat(ids(get("/pharmacy-owners?q=" + typed, admin), "owners", "pharmacyId"))
        .containsExactly(clear);
    assertThat(ids(get("/pharmacy-owners?q=" + clear, admin), "owners", "pharmacyId"))
        .containsExactly(clear);
    for (String bad : List.of("status=held", "block=open", "sort=city", "size=101", "page=0")) {
      assertThat(call("GET", "/pharmacy-owners?" + bad, null, admin).status())
          .as(bad)
          .isEqualTo(400);
    }
  }

  @Test
  void prescriptionAndMedicineQueuesArePagedOldestFirstWhilePending() throws Exception {
    String admin = login("admin").token();
    UUID customer = login("customer").id();
    List<UUID> uploads = new ArrayList<>();
    List<UUID> requests = new ArrayList<>();
    for (String at : List.of("1990-01-01", "1990-01-02", "2990-01-01")) {
      uploads.add(upload(customer, at + "T00:00:00Z"));
      requests.add(request(customer, at + "T00:00:00Z"));
    }
    try {
      queue(admin, "/api/v1/prescription-uploads", "uploads", uploads);
      queue(admin, "/api/v1/medicine-requests", "requests", requests);
      JsonNode own = get("/api/v1/customer/prescription-uploads", login("customer").token());
      assertThat(own.has("total")).isFalse();
    } finally {
      jdbc.update("delete from medicine_request where account_id = ?", customer);
      jdbc.update("delete from prescription_upload where account_id = ?", customer);
    }
  }

  private void queue(String admin, String path, String field, List<UUID> rows) {
    JsonNode waiting = get(path + "?status=pending&size=2", admin);
    assertThat(ids(waiting, field, "id")).containsExactly(rows.get(0), rows.get(1));
    assertThat(waiting.path("page").asInt()).isEqualTo(1);
    assertThat(waiting.path("size").asInt()).isEqualTo(2);
    assertThat(waiting.path("total").asLong()).isGreaterThanOrEqualTo(3);
    assertThat(ids(get(path + "?size=1", admin), field, "id")).containsExactly(rows.get(2));
    assertThat(get(path + "/" + rows.get(0), admin).path("id").asText())
        .isEqualTo(rows.get(0).toString());
    assertThat(call("GET", path + "/" + UUID.randomUUID(), null, admin).status()).isEqualTo(404);
    assertThat(call("GET", path + "?size=101", null, admin).status()).isEqualTo(400);
  }

  @Test
  void orderPrescriptionsRidersAndSupportCasesPutWaitingWorkOldestFirst() throws Exception {
    String admin = login("admin").token();
    Login customer = login("customer");
    List<UUID> orders = new ArrayList<>();
    for (String at : List.of("1990-01-01", "1990-01-02", "2990-01-01")) {
      orders.add(prescriptionOrder(customer.id(), at + "T00:00:00Z"));
    }
    List<UUID> riders = new ArrayList<>();
    for (String at : List.of("1990-01-02", "1990-01-01")) {
      Login rider = rider();
      jdbc.update(
          "update rider_profile set verification_status = 'pending', online = false,"
              + " submitted_at = ? where account_id = ?",
          at(at + "T00:00:00Z"),
          rider.id());
      riders.add(rider.id());
    }
    List<UUID> cases = new ArrayList<>();
    for (String at : List.of("1990-01-01", "1990-01-02", "2990-01-01")) {
      cases.add(supportCase(customer.id(), at + "T00:00:00Z"));
    }
    try {
      String queue = "/api/v1/admin/order-prescriptions";
      JsonNode waiting = get(queue + "?status=pending&size=2", admin);
      assertThat(ids(waiting, "orders", "id")).containsExactly(orders.get(0), orders.get(1));
      assertThat(waiting.path("total").asLong()).isGreaterThanOrEqualTo(3);
      assertThat(waiting.has("stats")).isTrue();
      assertThat(ids(get(queue + "?status=all&size=1", admin), "orders", "id"))
          .containsExactly(orders.get(2));
      assertThat(call("GET", queue + "?size=101", null, admin).status()).isEqualTo(400);

      assertThat(
              ids(get("/api/v1/admin/riders?status=pending&size=2", admin), "riders", "accountId"))
          .containsExactly(riders.get(1), riders.get(0));

      JsonNode chats = get("/api/v1/support/cases?status=waiting&size=2", admin);
      assertThat(ids(chats, "cases", "id")).containsExactly(cases.get(0), cases.get(1));
      assertThat(chats.path("total").asLong()).isGreaterThanOrEqualTo(3);
      assertThat(ids(get("/api/v1/support/cases?size=1", admin), "cases", "id"))
          .containsExactly(cases.get(2));
      // The filter keeps the caller's own scope.
      assertThat(
              get("/api/v1/support/cases?status=waiting", customer.token()).path("total").asLong())
          .isEqualTo(3);
      assertThat(
              get("/api/v1/support/cases?status=waiting", login("customer").token())
                  .path("total")
                  .asLong())
          .isZero();
      assertThat(call("GET", "/api/v1/support/cases?status=closed", null, admin).status())
          .isEqualTo(400);
    } finally {
      for (UUID order : orders) {
        jdbc.update("delete from customer_order_line where order_id = ?", order);
        jdbc.update("delete from customer_order where id = ?", order);
      }
      for (UUID id : cases) {
        jdbc.update("delete from support_case where id = ?", id);
      }
      for (UUID rider : riders) {
        jdbc.update("delete from rider_profile where account_id = ?", rider);
      }
    }
  }

  private JsonNode get(String path, String token) {
    Reply reply = call("GET", path, null, token);
    assertThat(reply.status()).as("%s %s", path, reply.body()).isEqualTo(200);
    return reply.body().path("data");
  }

  private static List<UUID> ids(JsonNode data, String list, String field) {
    List<UUID> ids = new ArrayList<>();
    data.path(list).forEach(row -> ids.add(UUID.fromString(row.path(field).asText())));
    return ids;
  }

  private static Timestamp at(String instant) {
    return Timestamp.from(Instant.parse(instant));
  }

  private UUID shop(Login owner, String name, String created) {
    UUID id = pharmacy(owner.id());
    jdbc.update(
        "update pharmacy set name = ?, city = 'Mysuru', created_at = ? where id = ?",
        name,
        at(created),
        id);
    return id;
  }

  private UUID upload(UUID customer, String created) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into prescription_upload (id, account_id, file_name, content_type, object_key,"
            + " status, created_at) values (?, ?, 'rx.pdf', 'application/pdf', ?, 'pending', ?)",
        id,
        customer,
        id.toString(),
        at(created));
    return id;
  }

  private UUID request(UUID customer, String created) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into medicine_request (id, account_id, name, qty, prescription, timing,"
            + " address_line, phone, status, created_at)"
            + " values (?, ?, 'Crocin', 1, 'unsure', 'asap', 'Home', '+919800011122', 'pending', ?)",
        id,
        customer,
        at(created));
    return id;
  }

  private UUID prescriptionOrder(UUID customer, String created) throws Exception {
    UUID id = order(customer, null, "PRESCRIPTION_PENDING", "10");
    jdbc.update("update customer_order set created_at = ? where id = ?", at(created), id);
    jdbc.update(
        "insert into customer_order_line (id, order_id, pharmacy_id, product_id, name, qty,"
            + " unit_price, line_total, requires_prescription)"
            + " values (?, ?, ?, 'P1', 'Crocin', 1, 10, 10, true)",
        UUID.randomUUID(),
        id,
        pharmacy(login("pharmacy").id()));
    return id;
  }

  private UUID supportCase(UUID customer, String created) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into support_case (id, ticket_number, opened_by, subject, category, status,"
            + " created_at) values (?, ?, ?, 'Help', 'Other', 'waiting', ?)",
        id,
        ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L),
        customer,
        at(created));
    return id;
  }
}
