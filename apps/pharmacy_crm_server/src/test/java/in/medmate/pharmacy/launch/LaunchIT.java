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

/** Real HTTP and real Postgres, because mocks cannot show lock and proxy faults. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
abstract class LaunchIT {

  record Reply(int status, JsonNode body) {}

  record Login(UUID id, String token) {}

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper json;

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

  static void ready(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isBetween(200, 201);
  }
}
