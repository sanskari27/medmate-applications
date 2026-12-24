package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** Real HTTP and real Postgres, because mocks cannot show lock and proxy faults. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
abstract class LaunchIT {

  record Reply(int status, JsonNode body) {}

  record Login(UUID id, String token) {}

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper json;
  @Autowired TransactionTemplate transactions;

  private final HttpClient http = HttpClient.newHttpClient();

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    if (System.getenv("SPRING_DATASOURCE_URL") != null) {
      return;
    }
    registry.add(
        "spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_server");
    registry.add("spring.datasource.username", () -> "postgres");
    registry.add("spring.datasource.password", () -> "postgres");
  }

  Reply call(String method, String path, Object body, String token, String... headers) {
    try {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
              .timeout(Duration.ofSeconds(15))
              .header("Content-Type", "application/json")
              .method(
                  method,
                  body == null
                      ? HttpRequest.BodyPublishers.noBody()
                      : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
      if (token != null) {
        request.header("Authorization", "Bearer " + token);
      }
      for (int at = 0; at < headers.length; at += 2) {
        request.setHeader(headers[at], headers[at + 1]);
      }
      HttpResponse<String> response =
          http.send(request.build(), HttpResponse.BodyHandlers.ofString());
      return new Reply(response.statusCode(), json.readTree(response.body()));
    } catch (Exception exception) {
      throw new IllegalStateException(method + " " + path + " did not answer", exception);
    }
  }

  /**
   * A form with an optional photo.
   *
   * @param photo the first bytes decide what it is, or null
   */
  Reply form(
      String path, Map<String, String> fields, String photo, String token, String... headers) {
    StringBuilder parts = new StringBuilder();
    fields.forEach(
        (name, value) ->
            parts
                .append("--cut\r\nContent-Disposition: form-data; name=\"")
                .append(name)
                .append("\"\r\n\r\n")
                .append(value)
                .append("\r\n"));
    if (photo != null) {
      parts
          .append("--cut\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"p.png\"")
          .append("\r\nContent-Type: image/png\r\n\r\n")
          .append(photo)
          .append("\r\n");
    }
    try {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
              .timeout(Duration.ofSeconds(15))
              .header("Content-Type", "multipart/form-data; boundary=cut")
              .header("Authorization", "Bearer " + token)
              .POST(
                  HttpRequest.BodyPublishers.ofString(
                      parts + "--cut--\r\n", StandardCharsets.ISO_8859_1));
      for (int at = 0; at < headers.length; at += 2) {
        request.setHeader(headers[at], headers[at + 1]);
      }
      HttpResponse<String> response =
          http.send(request.build(), HttpResponse.BodyHandlers.ofString());
      return new Reply(response.statusCode(), json.readTree(response.body()));
    } catch (Exception exception) {
      throw new IllegalStateException("POST " + path + " did not answer", exception);
    }
  }

  /** A paid order at the door, without the way to it. */
  void collected(Login rider, String amount) throws Exception {
    jdbc.update(
        "insert into rider_cash_entry (id, account_id, kind, amount, order_id, recorded_by,"
            + " recorded_at) values (?, ?, 'collected', ?::numeric, ?, ?, now())",
        UUID.randomUUID(),
        rider.id(),
        amount,
        order(login("customer").id(), rider.id(), "DELIVERED", amount),
        rider.id());
  }

  /** CSH-1 in cash. */
  Reply deposit(Login rider, String amount, String key, String token) {
    return form(
        "/api/v1/admin/riders/" + rider.id() + "/cash-deposits",
        Map.of("amount", amount, "method", "cash"),
        null,
        token,
        "Idempotency-Key",
        key);
  }

  /** One receiver for each rider, because riders with one account share the limit. */
  static String receiver(Login rider) {
    return "launch" + rider.id().toString().substring(0, 8) + "@upi";
  }

  /** From the request to the end: marked as sent, then as paid. Stops where it is refused. */
  Reply payCashout(UUID cashout, String token) {
    String path = "/api/v1/admin/rider-cashouts/" + cashout;
    Reply sent = call("POST", path, Map.of("decision", "sent"), token);
    return sent.status() != 200
        ? sent
        : call(
            "POST",
            path,
            Map.of("decision", "paid", "reference", "UTR " + cashout, "paidOn", ""),
            token);
  }

  /** For facts that nobody can change, such as the time of a payment. */
  void byHand(String sql, Object... args) {
    transactions.executeWithoutResult(
        now -> {
          jdbc.execute("set local session_replication_role = replica");
          jdbc.update(sql, args);
        });
  }

  /** For answers that are files and not JSON. */
  int raw(String path, String token) throws Exception {
    return http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .build(),
            HttpResponse.BodyHandlers.discarding())
        .statusCode();
  }

  /** Starts every job at the same moment. */
  List<Reply> together(int count, Callable<Reply> job) throws Exception {
    CyclicBarrier start = new CyclicBarrier(count);
    try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
      List<Future<Reply>> running = new ArrayList<>();
      for (int at = 0; at < count; at++) {
        running.add(
            pool.submit(
                () -> {
                  start.await();
                  return job.call();
                }));
      }
      List<Reply> replies = new ArrayList<>();
      for (Future<Reply> reply : running) {
        replies.add(reply.get());
      }
      return replies;
    }
  }

  /**
   * Two calls that both wait before they start, so the second one decides on what the first one
   * left behind.
   *
   * @param lock takes what the calls wait for
   */
  List<Reply> queued(Runnable lock, Callable<Reply> first, Callable<Reply> second)
      throws Exception {
    List<Future<Reply>> running = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      transactions.executeWithoutResult(
          now -> {
            lock.run();
            for (Callable<Reply> call : List.of(first, second)) {
              running.add(pool.submit(call));
              waitForMe(running.size());
            }
          });
      return List.of(running.get(0).get(), running.get(1).get());
    }
  }

  /** Until this many connections wait for the transaction of this test, one behind the other. */
  private void waitForMe(int count) {
    Instant end = Instant.now().plusSeconds(10);
    while (true) {
      // Within one transaction Postgres repeats its first answer about the connections.
      jdbc.execute("select pg_stat_clear_snapshot()");
      int waiting =
          number(
              """
              with recursive behind(pid) as (
                select pg_backend_pid()
                union
                select a.pid from pg_stat_activity a
                join behind b on b.pid = any(pg_blocking_pids(a.pid)))
              select count(*) - 1 from behind
              """);
      if (waiting == count) {
        return;
      }
      assertThat(Instant.now()).as("%d of %d calls wait", waiting, count).isBefore(end);
      Thread.onSpinWait();
    }
  }

  static long count(List<Reply> replies, int status) {
    return replies.stream().filter(reply -> reply.status() == status).count();
  }

  static String phone() {
    return "9" + ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
  }

  Login login(String type) throws Exception {
    return login(type, phone());
  }

  Login login(String type, String phone) throws Exception {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into account (id, phone, account_type, display_name, disabled, created_at)"
            + " values (?, ?, ?, 'Launch', false, now())",
        id,
        "+91" + phone,
        type);
    Reply reply = call("POST", "/auth/refresh", Map.of("refreshToken", refreshToken(id)), null);
    return new Login(id, reply.body().path("data").path("accessToken").asText());
  }

  /** Signs the account in on one more device. */
  String refreshToken(UUID accountId) throws Exception {
    String refresh = "launch-" + UUID.randomUUID();
    jdbc.update(
        "insert into refresh_session (token_hash, account_id, expires_at, revoked)"
            + " values (?, ?, now() + interval '1 day', false)",
        HexFormat.of()
            .formatHex(
                MessageDigest.getInstance("SHA-256")
                    .digest(refresh.getBytes(StandardCharsets.UTF_8))),
        accountId);
    return refresh;
  }

  /** Somebody of MedMate with these roles. */
  Login platformStaff(String... roles) throws Exception {
    Login person = login("staff");
    for (String role : roles) {
      jdbc.update(
          "insert into staff_subtype (id, account_id, subtype) values (?, ?, ?)",
          UUID.randomUUID(),
          person.id(),
          role);
    }
    return person;
  }

  Login rider() throws Exception {
    Login rider = login("rider");
    jdbc.update(
        "insert into rider_profile (account_id, name, verification_status, online, payout_kind,"
            + " upi_id, payout_accepted, account_holder, created_at, updated_at)"
            + " values (?, 'Launch Rider', 'approved', true, 'upi', 'launch@upi', true, 'Rider',"
            + " now(), now())",
        rider.id());
    return rider;
  }

  UUID pharmacy(UUID owner) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into pharmacy (id, owner_account_id, verification_status, name,"
            + " accept_online_orders, invoice_prefix, latitude, longitude, created_at)"
            + " values (?, ?, 'approved', 'Launch Pharmacy', true, 'LCH', 12.9716, 77.5946, now())",
        id,
        owner);
    return id;
  }

  Login staff(UUID pharmacy, String... keys) throws Exception {
    Login staff = login("pharmacy");
    jdbc.update("insert into pharmacy_membership values (?, ?)", staff.id(), pharmacy);
    for (String key : keys) {
      jdbc.update(
          "insert into pharmacy_permission (id, account_id, permission_key) values (?, ?, ?)",
          UUID.randomUUID(),
          staff.id(),
          key);
    }
    return staff;
  }

  UUID order(UUID customer, UUID rider, String status, String payable) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into customer_order (id, account_id, rider_account_id, checkout_key,"
            + " payment_method, delivery_type, status, currency, merchandise, delivery_fee,"
            + " discount, platform_fee, extra_fee, payable, wallet_spent, payment_status,"
            + " patient_name, patient_phone, delivery_otp, delivery_otp_attempts,"
            + " delivery_otp_matched, reward_granted, created_at, updated_at)"
            + " values (?, ?, ?, ?, 'COD', 'STANDARD', ?, 'INR', ?::numeric, 0, 0, 0, 0,"
            + " ?::numeric, 0, 'PENDING', 'Asha', '9800011122', '1234', 0, false, false, now(),"
            + " now())",
        id,
        customer,
        rider,
        id.toString(),
        status,
        payable,
        payable);
    return id;
  }

  /** One order of one product at one pharmacy. */
  UUID placed(
      UUID customer,
      UUID rider,
      UUID pharmacy,
      String status,
      String product,
      int qty,
      String rate) {
    java.math.BigDecimal total =
        new java.math.BigDecimal(rate).multiply(java.math.BigDecimal.valueOf(qty));
    UUID id = order(customer, rider, status, total.toPlainString());
    jdbc.update(
        "insert into customer_order_pharmacy (id, order_id, pharmacy_id, name, latitude, longitude,"
            + " merchandise, discount, platform_fee, extra_fee, wallet_spent, payable)"
            + " values (?, ?, ?, 'Launch Pharmacy', 12.9716, 77.5946, ?, 0, 0, 0, 0, ?)",
        UUID.randomUUID(),
        id,
        pharmacy,
        total,
        total);
    jdbc.update(
        "insert into customer_order_line (id, order_id, pharmacy_id, product_id, name, qty,"
            + " unit_price, line_total, requires_prescription)"
            + " values (?, ?, ?, ?, 'Crocin', ?, ?::numeric, ?, false)",
        UUID.randomUUID(),
        id,
        pharmacy,
        product,
        qty,
        rate,
        total);
    return id;
  }

  String stock(UUID pharmacy, int qty) {
    String product = "lch" + UUID.randomUUID().toString().substring(0, 8);
    jdbc.update(
        "insert into inventory_product (id, pharmacy_id, product_id, name, reorder_level,"
            + " prescription_required, online_mrp, online_price)"
            + " values (?, ?, ?, 'Crocin', 0, false, 18.00, 15.00)",
        UUID.randomUUID(),
        pharmacy,
        product);
    jdbc.update(
        "insert into inventory_batch (id, pharmacy_id, product_id, batch_no, expiry, qty, paid_qty,"
            + " rate, mrp, gst) values (?, ?, ?, 'B1', '2099-06', ?, ?, 10.00, 18.00, 0)",
        UUID.randomUUID(),
        pharmacy,
        product,
        qty,
        qty);
    return product;
  }

  int onHand(UUID pharmacy, String product) {
    return number(
        "select sum(qty) from inventory_batch where pharmacy_id = ? and product_id = ?",
        pharmacy,
        product);
  }

  int number(String sql, Object... args) {
    Integer value = jdbc.queryForObject(sql, Integer.class, args);
    return value == null ? 0 : value;
  }

  String text(String sql, Object... args) {
    return jdbc.queryForObject(sql, String.class, args);
  }

  void wallet(UUID customer, int balance) {
    jdbc.update(
        "insert into customer_wallet (customer_id, balance, referral_code, created_at)"
            + " values (?, ?, ?, now())",
        customer,
        balance,
        code());
  }

  static String code() {
    StringBuilder out = new StringBuilder();
    for (int at = 0; at < 8; at++) {
      out.append("ABCDEFGHJK".charAt(ThreadLocalRandom.current().nextInt(10)));
    }
    return out.toString();
  }

  Reply checkout(Login customer, String key) {
    return call(
        "POST",
        "/api/v1/customer/cart/checkout",
        Map.of("applyWallet", false),
        customer.token(),
        "Idempotency-Key",
        key);
  }

  /** A customer with a cart that is ready to order. */
  Login shopper(UUID shop, String product, int qty) throws Exception {
    Login customer = login("customer");
    address(customer);
    fill(customer, shop, product, qty);
    return customer;
  }

  void address(Login customer) {
    ready(
        call(
            "POST",
            "/api/v1/customer/addresses",
            Map.of(
                "label", "Home",
                "line1", "12 Sample Street",
                "line2", "Sample Layout",
                "city", "Bengaluru",
                "pincode", "560001",
                "latitude", 12.9716,
                "longitude", 77.5946,
                "receiverName", "Asha",
                "receiverPhone", "9800011122",
                "selected", true),
            customer.token()));
  }

  void fill(Login customer, UUID shop, String product, int qty) {
    String cart = "/api/v1/customer/cart/";
    ready(call("PUT", cart + "lines", Map.of("productId", product, "qty", qty), customer.token()));
    ready(call("PUT", cart + "pharmacies", Map.of("pharmacyIds", List.of(shop)), customer.token()));
    ready(call("PUT", cart + "payment-method", Map.of("type", "cod"), customer.token()));
    ready(call("PUT", cart + "delivery-type", Map.of("type", "standard"), customer.token()));
  }

  /** An order that was delivered 8 days ago, so the shop can be paid for it. */
  UUID earned(UUID shop, String net) throws Exception {
    return earned(shop, net, "8 days");
  }

  UUID earned(UUID shop, String net, String age) throws Exception {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into pharmacy_payout (id, order_id, pharmacy_id, gross, commission_percent,"
            + " commission, net, delivered_at)"
            + " values (?, ?, ?, ?::numeric, 0, 0, ?::numeric, now() - ?::interval)",
        id,
        order(login("customer").id(), null, "DELIVERED", net),
        shop,
        net,
        net,
        age);
    return id;
  }

  /** A shop with bank details that a second person confirmed long ago. */
  UUID paidShop() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    bank(shop);
    return shop;
  }

  UUID bank(UUID shop) throws Exception {
    UUID by = login("admin").id();
    jdbc.update("update account set disabled = true where id = ?", by);
    UUID request = UUID.randomUUID();
    jdbc.update(
        "insert into approval_request (id, type, state, target_type, target_id, saved, reason,"
            + " asked_by, asked_at, single_admin, decided_at) values (?, 'pharmacy.bank',"
            + " 'expired', 'pharmacy_bank', ?, '-', 'Test', ?, now() - interval '30 days', false,"
            + " now() - interval '30 days')",
        request,
        request.toString(),
        by);
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into pharmacy_bank_change (id, pharmacy_id, state, new_kind, new_holder,"
            + " new_account_number, new_ifsc, phone, proof_key, proof_type, changed_by,"
            + " changed_at, approval_id, decided_by, decided_at) values (?, ?, 'confirmed',"
            + " 'bank', 'Launch Pharmacy', '123456789012', 'HDFC0001234', '+919800011122', 'none',"
            + " 'image/png', ?, now() - interval '30 days', ?, ?, now() - interval '30 days')",
        id,
        shop,
        by,
        request,
        by);
    return id;
  }

  /** PAY-2 for one shop. The answer about the shop, with a payment or with a problem. */
  JsonNode prepare(UUID shop, Login by) {
    Reply reply =
        call(
            "POST",
            "/api/v1/admin/payouts/payments",
            Map.of("pharmacyIds", List.of(shop)),
            by.token());
    ready(reply);
    return reply.body().path("data").get(0);
  }

  Reply pay(String payment, String amount, String reference, Login by) {
    return call(
        "POST",
        "/api/v1/admin/payouts/payments/" + payment + "/paid",
        Map.of("amount", amount, "reference", reference),
        by.token());
  }

  /** From the orders of a shop to a payment that is paid, by one person. */
  String paid(UUID shop, String amount, Login by) {
    String payment = prepare(shop, by).path("paymentId").asText();
    ready(call("POST", "/api/v1/admin/payouts/payments/" + payment + "/sent", null, by.token()));
    ready(pay(payment, amount, "UTR " + UUID.randomUUID(), by));
    return payment;
  }

  static void ready(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isBetween(200, 201);
  }
}
