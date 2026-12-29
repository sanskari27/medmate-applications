package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.audit.AuditCheck;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.orders.OrderExpiry;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** docs/admin-portal/02-audit-log.md: who changed what, and who opened what. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class LaunchAuditIT extends LaunchIT {

  private static final Map<String, Object> REJECTED =
      Map.of("decision", "rejected", "reasonCode", "check");

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
  private static final List<String> ROLES =
      List.of("support", "finance", "sales", "compliance", "pharmacist");
  private static final String AUDIT = "/api/v1/admin/audit";
  private static final String VIEWS = "/api/v1/admin/sensitive-views";
  private static final String SUBJECT = VIEWS + "/subject";

  /**
   * Routes that staff can call and that are no change by staff. A new staff route does not belong
   * here: give it a row, and add it to the table in {@link #everyStaffWriteLeavesItsRows}.
   */
  private static final Set<String> NOT_A_STAFF_WRITE =
      Set.of(
          // Signing in and out. Nobody is signed in when these start.
          "POST /auth/otp/send",
          "POST /auth/otp/verify",
          "POST /auth/pin",
          "POST /auth/recovery",
          "POST /auth/refresh",
          "POST /auth/sign-out",
          "POST /auth/admin-bootstrap",
          // Open to the public and to the payment provider.
          "POST /api/v1/leads",
          "POST /webhooks/cashfree",
          // Only for the customer of the order, so staff get "not found".
          "POST /api/v1/customer/orders/{orderId}/cancel",
          "POST /api/v1/customer/orders/{orderId}/payment",
          "POST /api/v1/customer/orders/{orderId}/payment/confirm",
          // Refuse staff only after the file or the body is read.
          "POST /api/v1/customer/prescription-uploads",
          "POST /api/v1/rider/orders/{orderId}/parcel-photo",
          "POST /auth/pin/set",
          // Exists in the tests only.
          "POST /probe/valid",
          // Shows the text of an email. Nothing is sent.
          "POST /pharmacy-applications/{id}/decision-preview",
          // These read one full number and leave a row in the log of views.
          "POST /staff/{id}/phone",
          "POST /staff/requests/{id}/phone",
          "POST /pharmacy-owners/{id}/number",
          "POST /api/v1/admin/riders/{accountId}/number",
          "POST /api/v1/admin/rider-cashouts/{id}/number",
          "POST /api/v1/admin/payouts/shops/{pharmacyId}/bank/{id}/number");

  /** Every GET that shows staff a sensitive record or file. Each one writes to the log of views. */
  private static final Set<String> SENSITIVE_READ =
      Set.of(
          "GET /api/v1/admin/order-prescriptions/{orderId}",
          "GET /api/v1/admin/order-prescriptions/{orderId}/file",
          "GET /api/v1/admin/order-prescriptions/{orderId}/file/{page}",
          "GET /api/v1/admin/payouts/shops/{pharmacyId}/bank/{id}/proof",
          "GET /api/v1/admin/riders/{accountId}/documents/{slot}",
          "GET /api/v1/admin/riders/{id}/cash/{entryId}/photo",
          "GET /api/v1/admin/riders/{accountId}/photos/{photoId}",
          "GET /api/v1/customer/prescription-uploads/{id}/file",
          "GET /api/v1/customer/prescription-uploads/{id}/file/{page}",
          "GET /api/v1/medicine-requests/{id}",
          "GET /api/v1/prescription-uploads/{id}",
          "GET /api/v1/prescription-uploads/{id}/file",
          "GET /api/v1/prescription-uploads/{id}/file/{page}",
          "GET /api/v1/support/messages/{messageId}/image",
          "GET /pharmacies/{pharmacyId}/documents/{slot}",
          "GET /staff/{id}/registration/proof");

  /**
   * Every other GET that staff can call. A new one belongs here only when it shows no prescription,
   * no health details, no identity paper and no full number.
   */
  private static final Set<String> OPEN_READ =
      Set.of(
          // Open to everybody, also without an account.
          "GET /",
          "GET /api/products",
          "GET /api/products/{productId}",
          "GET /api/search",
          "GET /api/v1/app-sections",
          "GET /api/v1/catalog",
          "GET /api/v1/catalog/categories",
          "GET /api/v1/support/faqs",
          "GET /payments/cashfree/return",
          "GET /session",
          // Lists. A list shows no file and no number.
          "GET /api/v1/admin/audit",
          "GET /api/v1/admin/approvals",
          "GET /api/v1/admin/approvals/mine",
          "GET /api/v1/admin/approvals/why",
          "GET /api/v1/admin/channels",
          "GET /api/v1/admin/order-prescriptions",
          "GET /api/v1/admin/orders",
          "GET /api/v1/admin/payouts",
          "GET /api/v1/admin/payouts/export",
          "GET /api/v1/admin/payouts/orders",
          "GET /api/v1/admin/payouts/payments",
          "GET /api/v1/admin/payouts/payments/export",
          "GET /api/v1/admin/rider-cash",
          "GET /api/v1/admin/rider-cashouts",
          "GET /api/v1/admin/rider-cashouts/{id}",
          "GET /api/v1/admin/riders",
          "GET /api/v1/admin/riders/{id}/cash",
          "GET /api/v1/admin/riders/{id}/cash/statement",
          "GET /api/v1/coupons",
          "GET /api/v1/inventory-prep",
          "GET /api/v1/leads",
          "GET /api/v1/medicine-requests",
          "GET /api/v1/prescription-uploads",
          "GET /api/v1/support/cases",
          "GET /api/v1/team-chat/people",
          "GET /api/v1/team-chat/threads",
          "GET /pharmacy-applications",
          "GET /pharmacy-insights",
          "GET /pharmacy-owners",
          "GET /staff",
          // One record, with its numbers masked.
          "GET /api/v1/admin/approvals/{id}",
          "GET /api/v1/admin/audit/{id}",
          "GET /api/v1/admin/reason-codes",
          "GET /api/v1/admin/orders/{orderId}",
          "GET /api/v1/admin/orders/{orderId}/parcel-photo",
          "GET /api/v1/admin/payouts/payments/{id}",
          "GET /api/v1/admin/payouts/shops/{pharmacyId}",
          "GET /api/v1/admin/payouts/shops/{pharmacyId}/orders/{id}",
          "GET /api/v1/admin/payouts/shops/{pharmacyId}/statement",
          "GET /api/v1/admin/payouts/shops/{pharmacyId}/statement/export",
          "GET /api/v1/admin/rider-work-rates",
          "GET /staff/{id}",
          "GET /staff/me/email",
          "GET /staff/me/recovery-codes",
          "GET /staff/role-guide",
          "GET /api/v1/admin/riders/{accountId}",
          "GET /api/v1/coupons/{id}",
          "GET /api/v1/inventory-prep/{id}",
          "GET /api/v1/inventory-prep/{id}/export",
          "GET /api/v1/leads/{id}",
          "GET /api/v1/support/cases/{id}",
          "GET /api/v1/team-chat/messages/{id}/file",
          "GET /api/v1/team-chat/search",
          "GET /api/v1/team-chat/threads/{id}/messages",
          "GET /pharmacy-applications/{id}",
          "GET /pharmacy-insights/{id}",
          "GET /pharmacy-owners/{id}",
          // Writes its own row in the audit log.
          "GET /api/v1/admin/sensitive-views",
          // Only for the customer of the order, so staff get "not found".
          "GET /api/v1/orders/{orderId}/tracking",
          // The description of the routes.
          "GET /swagger-ui.html",
          "GET /v3/api-docs",
          "GET /v3/api-docs.yaml",
          "GET /v3/api-docs/swagger-config",
          // Exist in the tests only.
          "GET /probe/boom",
          "GET /probe/down",
          "GET /probe/failure/{kind}",
          "GET /probe/missing");

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  @Autowired PlatformTransactionManager transactions;

  @Autowired
  @Qualifier("catalogTransactionManager")
  PlatformTransactionManager catalogueTransactions;

  @Autowired StaffAudit audit;
  @Autowired AuditCheck check;
  @Autowired OrderExpiry expiry;
  @Autowired DocumentStore store;
  @MockitoBean MailSender mail;
  @MockitoSpyBean StaffAuditRepository rows;
  @MockitoSpyBean HealthAccessRepository views;

  private final Set<String> covered = new TreeSet<>();
  private final Set<String> openedRoutes = new TreeSet<>();
  private Login admin;
  private Login everyRole;

  @BeforeEach
  void signIn() throws Exception {
    admin = login("admin");
  }

  // ---- 02 AC-2: every write

  @Test
  void everyStaffWriteLeavesItsRows() throws Exception { // 02 AC-2
    pharmacyWrites();
    staffWrites();
    orderWrites();
    clinicalWrites();
    moneyWrites();
    supportWrites();
    teamChatWrites();
    catalogueWrites();
    couponWrites();
    complianceWrites();

    Set<String> forgotten = new TreeSet<>();
    for (Map.Entry<String, RequestMappingInfo> handler : handlers().entrySet()) {
      String route = handler.getKey();
      if (route.startsWith("GET ")
          || covered.contains(route)
          || NOT_A_STAFF_WRITE.contains(route)) {
        continue;
      }
      if (staffCanCall(route, handler.getValue())) {
        forgotten.add(route);
      }
    }
    assertThat(forgotten).as("routes that staff can call, without an audit row").isEmpty();
  }

  @Test
  void everyReadForStaffIsSensitiveOrNot() throws Exception {
    Set<String> unknown = new TreeSet<>();
    Set<String> gone = new TreeSet<>(SENSITIVE_READ);
    gone.addAll(OPEN_READ);
    for (Map.Entry<String, RequestMappingInfo> handler : handlers().entrySet()) {
      String route = handler.getKey();
      if (route.startsWith("GET ")
          && !gone.remove(route)
          && staffCanCall(route, handler.getValue())) {
        unknown.add(route);
      }
    }
    assertThat(unknown).as("add these to SENSITIVE_READ or to OPEN_READ").isEmpty();
    assertThat(gone).as("these do not exist any more").isEmpty();
  }

  /** By method and path, and by content type where one path has more than one handler. */
  private Map<String, RequestMappingInfo> handlers() {
    Map<String, List<RequestMappingInfo>> byRoute = new TreeMap<>();
    for (RequestMappingInfo mapping : mappings.getHandlerMethods().keySet()) {
      for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
        for (String pattern : mapping.getPathPatternsCondition().getPatternValues()) {
          byRoute.computeIfAbsent(method + " " + pattern, key -> new ArrayList<>()).add(mapping);
        }
      }
    }
    Map<String, RequestMappingInfo> handlers = new TreeMap<>();
    byRoute.forEach(
        (route, found) -> {
          for (RequestMappingInfo mapping : found) {
            String key = found.size() == 1 ? route : route + " " + mapping.getConsumesCondition();
            assertThat(handlers.put(key, mapping)).as(key).isNull();
          }
        });
    return handlers;
  }

  private boolean staffCanCall(String route, RequestMappingInfo mapping) throws Exception {
    if (everyRole == null) {
      everyRole = platformStaff("finance", "support", "sales", "compliance", "pharmacist");
    }
    String[] parts = route.split(" ");
    for (Login person : List.of(admin, everyRole)) {
      int answer = probe(mapping, RequestMethod.valueOf(parts[0]), parts[1], person.token());
      if (answer != 401 && answer != 403) {
        return true;
      }
    }
    return false;
  }

  private void pharmacyWrites() throws Exception {
    Login compliance = platformStaff("compliance");
    UUID shop = pharmacy(login("pharmacy").id());
    String owner = "/pharmacy-owners/" + shop;
    String asks = "POST /pharmacy-owners/{id}/block-requests";
    String decides = "POST /pharmacy-owners/{id}/block-requests/{requestId}/decision";
    write(asks, "pharmacy.lock_request", owner + "/block-requests", reason(), compliance);
    write(
        decides,
        "approval.reject",
        owner + "/block-requests/" + openRequest(shop) + "/decision",
        Map.of("decision", "reject"));
    write(asks, "pharmacy.lock_request", owner + "/block-requests", reason(), compliance);
    UUID request = openRequest(shop);
    // A locked pharmacy is paid nothing, and that is a change of its own (12 rule 10).
    Sent locked =
        send(
            "POST",
            owner + "/block-requests/" + request + "/decision",
            Map.of("decision", "approve"),
            admin);
    assertThat(actions(locked)).containsExactlyInAnyOrder("pharmacy.lock", "payout.hold");
    assertThat(
            number(
                "select count(*) from staff_audit where record_id = ? and approval_id = ?",
                shop.toString(),
                request))
        .isEqualTo(1);
    write("POST /pharmacy-owners/{id}/unblock", "pharmacy.unlock", owner + "/unblock", reason());
    // The payouts are still on hold, so this is one change.
    write("POST /pharmacy-owners/{id}/block", "pharmacy.lock", owner + "/block", reason());

    UUID applicant = pharmacy(login("pharmacy").id());
    jdbc.update(
        "update pharmacy set verification_status = 'pending_compliance' where id = ?", applicant);
    String application = "/pharmacy-applications/" + applicant;
    write(
        "POST /pharmacy-applications/{id}/compliance-decision",
        "pharmacy.compliance_approve",
        application + "/compliance-decision",
        Map.of("decision", "approve"));
    write(
        "POST /pharmacy-applications/{id}/admin-decision",
        "pharmacy.approve",
        application + "/admin-decision",
        Map.of("decision", "approve"));
    Map<String, Object> reject = Map.of("decision", "reject", "comment", "Wrong licence");
    // The pharmacy is approved now, so the next decision is about a change.
    for (var change :
        Map.of(
                "pharmacy.change_approve",
                Map.of("decision", "approve"),
                "pharmacy.change_reject",
                reject)
            .entrySet()) {
      jdbc.update(
          "update pharmacy set verification_status = 'approved', recheck_status = 'pending_admin'"
              + " where id = ?",
          applicant);
      write(
          "POST /pharmacy-applications/{id}/admin-decision",
          change.getKey(),
          application + "/admin-decision",
          change.getValue());
    }
    jdbc.update(
        "update pharmacy set verification_status = 'pending_admin', recheck_status = null"
            + " where id = ?",
        applicant);
    write(
        "POST /pharmacy-applications/{id}/admin-decision",
        "pharmacy.reject",
        application + "/admin-decision",
        reject);
  }

  private void staffWrites() throws Exception {
    String person =
        "/staff/"
            + write(
                    "POST /staff",
                    "staff.create",
                    "/staff",
                    Map.of(
                        "phone",
                        phone(),
                        "displayName",
                        "Asha",
                        "email",
                        "asha@medmate.example",
                        "subtypes",
                        List.of("support")))
                .path("person")
                .path("id")
                .asText();
    String route = "PATCH /staff/{id}";
    Map<String, Object> left = Map.of("reasonCode", "left");
    write(route, "staff.change", person, Map.of("displayName", "Asha Rao"));
    write(
        route,
        "staff.roles",
        person,
        Map.of("subtypes", List.of("support", "pharmacist"), "reason", "More work"));
    write("POST /staff/{id}/registration", 1, "staff.registration", registration(person));
    write(
        "POST /staff/{id}/sessions/end", "staff.sessions_end", person + "/sessions/end", reason());
    write("POST /staff/{id}/disable", "staff.disable", person + "/disable", left);
    write("POST /staff/{id}/enable", "staff.enable", person + "/enable", reason());

    // 01 ACC-6, ACC-7 and the urgent removal. Three admins, so that the third one can confirm.
    write(
        "POST /staff/admins",
        "approval.request",
        "/staff/admins",
        Map.of(
            "phone",
            phone(),
            "displayName",
            "Ravi",
            "email",
            "ravi@medmate.example",
            "reason",
            "Second admin"));
    Login other = login("admin");
    String second = "/staff/" + other.id();
    write(
        "POST /staff/{id}/removal-request", "approval.request", second + "/removal-request", left);
    write("POST /staff/{id}/suspend", "admin.suspend", second + "/suspend", left);
    write(
        "POST /staff/{id}/suspend/lift", "admin.suspend_lift", second + "/suspend/lift", reason());
    // Nobody suspends the same person twice in a week.
    Login third = login("admin");
    ready(call("POST", second + "/suspend", left, third.token()));
    write(
        "POST /staff/{id}/suspend/confirm",
        "admin.disable",
        second + "/suspend/confirm",
        Map.of(),
        login("admin"));
    write(
        "POST /staff/{id}/enable-request",
        "approval.request",
        second + "/enable-request",
        reason());
    write(
        "POST /staff/me/recovery-codes",
        "admin.recovery_codes",
        "/staff/me/recovery-codes",
        Map.of());
    // A save without a change leaves nothing.
    assertThat(actions(send("PATCH", person, Map.of("displayName", "Asha Rao"), admin))).isEmpty();

    when(mail.configured()).thenReturn(true);
    String address = "asha-" + UUID.randomUUID() + "@medmate.example";
    write("POST /staff/me/email", "staff.email_set", "/staff/me/email", Map.of("email", address));
    ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
    verify(mail).send(any(), eq(address), any(), text.capture());
    Matcher code = Pattern.compile("\\d{6}").matcher(text.getValue());
    assertThat(code.find()).isTrue();
    write(
        "POST /staff/me/email/confirm",
        "staff.email_set",
        "/staff/me/email/confirm",
        Map.of("code", code.group()));
  }

  private void orderWrites() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    UUID customer = login("customer").id();
    String orders = "/api/v1/admin/orders/";
    UUID order = placed(customer, rider().id(), shop, "RIDER_ASSIGNED", stock(shop, 5), 1, "15");
    write(
        "POST /api/v1/admin/orders/{orderId}/delivery-code",
        "order.code_sent",
        orders + order + "/delivery-code",
        Map.of());
    write(
        "POST /api/v1/admin/orders/{orderId}/reassign",
        "order.reassign",
        orders + order + "/reassign",
        reason());
    write(
        "POST /api/v1/admin/orders/{orderId}/cancel",
        "order.cancel",
        orders + order + "/cancel",
        reason());
    storedStatusIsReal(order);
    assertThat(
            text(
                "select string_agg(staff_audit::text, '') from staff_audit"
                    + " where record_id = ?",
                order.toString()))
        .doesNotContain(text("select delivery_otp from customer_order where id = ?", order));
  }

  /** The row is written before the change, so the new status in it must be the one that follows. */
  private void storedStatusIsReal(UUID order) {
    assertThat(
            text(
                "select after_values ->> 'status' from staff_audit where record_id = ?"
                    + " and after_values ->> 'status' is not null order by at desc limit 1",
                order.toString()))
        .isEqualTo(text("select status from customer_order where id = ?", order));
  }

  private void clinicalWrites() throws Exception {
    String route = "POST /api/v1/admin/order-prescriptions/{orderId}/decision";
    String path = "/api/v1/admin/order-prescriptions/";
    UUID approved = prescriptionOrder(login("customer").id());
    write(
        route,
        "clinical.order_approve",
        path + approved + "/decision",
        Map.of("decision", "approve", "prescribedBy", "Dr Rao"));
    storedStatusIsReal(approved);
    UUID refused = prescriptionOrder(login("customer").id());
    write(
        route,
        "clinical.order_reject",
        path + refused + "/decision",
        Map.of("decision", "reject", "reason", "Asthma medicine is missing"));
    storedStatusIsReal(refused);
    // The clinical reason stays on the order.
    assertThat(
            text(
                "select coalesce(reason, 'none') from staff_audit where record_id = ?",
                refused.toString()))
        .isEqualTo("none");

    UUID customer = login("customer").id();
    write(
        "POST /api/v1/prescription-uploads/{id}/decision",
        "clinical.upload_reject",
        "/api/v1/prescription-uploads/" + upload(customer) + "/decision",
        Map.of("decision", "reject", "reason", "Not readable"));
    write(
        "POST /api/v1/medicine-requests/{id}/decision",
        "clinical.request_decide",
        "/api/v1/medicine-requests/" + medicineRequest(customer) + "/decision",
        Map.of("decision", "reject", "reason", "Not available"));
  }

  private void moneyWrites() throws Exception {
    Login rider = rider();
    String riders = "/api/v1/admin/riders/";
    jdbc.update(
        "update rider_profile set verification_status = 'pending' where account_id = ?",
        rider.id());
    String review = "POST /api/v1/admin/riders/{accountId}/review";
    write(review, "rider.approve", riders + rider.id() + "/review", Map.of("decision", "approve"));
    Login refused = rider();
    jdbc.update(
        "update rider_profile set verification_status = 'pending' where account_id = ?",
        refused.id());
    write(
        review,
        "rider.reject",
        riders + refused.id() + "/review",
        Map.of("decision", "reject", "comment", "Photo is not clear"));

    String rates = "/api/v1/admin/rider-work-rates";
    int rupees = ThreadLocalRandom.current().nextInt(10, 100_000);
    Map<String, Object> body =
        Map.of(
            "perOrderRupees",
            rupees + ".00",
            "perKmRupees",
            "4.00",
            "dailyBonuses",
            List.of(Map.of("orderCount", 5, "bonusRupees", 50)),
            "reason",
            "Fuel costs more");
    Login finance = platformStaff("finance");
    String approvals = "/api/v1/admin/approvals/";
    String asked =
        write(
                "POST /api/v1/admin/rider-work-rates/approval",
                "approval.request",
                rates + "/approval",
                body,
                finance)
            .path("id")
            .asText();
    Sent approve = send("POST", approvals + asked + "/approve", Map.of(), admin);
    assertThat(actions(approve)).containsExactlyInAnyOrder("approval.approve", "rider.rates");
    covered.add("POST /api/v1/admin/approvals/{id}/approve");
    // The same rates again change nothing.
    Sent same = send("POST", rates + "/approval", body, finance);
    assertThat(same.reply().status()).isEqualTo(409);
    assertThat(actions(same)).isEmpty();

    String ask = "POST /api/v1/admin/rider-cashouts/{id}/approval";
    String large = "/api/v1/admin/rider-cashouts/" + cashout(rider) + "/approval";
    String first = write(ask, "approval.request", large, reason(), finance).path("id").asText();
    write(
        "POST /api/v1/admin/approvals/{id}/reject",
        "approval.reject",
        approvals + first + "/reject",
        reason());
    String second = write(ask, "approval.request", large, reason(), finance).path("id").asText();
    write(
        "POST /api/v1/admin/approvals/{id}/withdraw",
        "approval.withdraw",
        approvals + second + "/withdraw",
        Map.of(),
        finance);

    for (String decision : List.of("confirm", "refuse")) {
      write(
          "POST /api/v1/admin/riders/{accountId}/bank-change/{changeId}/" + decision,
          "bank." + decision,
          riders + rider.id() + "/bank-change/" + bankChange(rider) + "/" + decision,
          reason(),
          finance);
    }

    cashWrites(rider, finance);
    payoutWrites(finance);
  }

  private void cashWrites(Login rider, Login finance) throws Exception {
    collected(rider, "300.00");
    String path = "/api/v1/admin/riders/" + rider.id() + "/";
    String deposits = "POST /api/v1/admin/riders/{id}/cash-deposits";
    JsonNode deposit =
        write(deposits, 1, "cash.deposit", handIn(path + "cash-deposits", "100", "one"));
    // The same key again answers the same and records nothing.
    Sent repeat = handIn(path + "cash-deposits", "100", "one");
    assertThat(repeat.reply().status()).isEqualTo(200);
    assertThat(actions(repeat)).isEmpty();

    write(
        "POST /api/v1/admin/riders/{id}/cash/{entryId}/corrections",
        1,
        "cash.correct",
        send(
            "POST",
            path + "cash/" + deposit.path("entryId").asText() + "/corrections",
            Map.of("amount", "40", "reasonCode", "typed_wrong"),
            finance,
            "Idempotency-Key",
            "two"));

    String request =
        write(
                "POST /api/v1/admin/riders/{id}/cash-shortages",
                "approval.request",
                path + "cash-shortages",
                Map.of("amount", "200", "reason", "Lost bag"),
                finance)
            .path("id")
            .asText();
    Sent approve = send("POST", "/api/v1/admin/approvals/" + request + "/approve", null, admin);
    assertThat(actions(approve)).containsExactlyInAnyOrder("approval.approve", "cash.shortage");
    write(
        "POST /api/v1/admin/riders/{id}/cash-repayments",
        1,
        "cash.repaid",
        handIn(path + "cash-repayments", "50", "three"));

    String decision = "POST /api/v1/admin/rider-cashouts/{id}";
    String cashouts = "/api/v1/admin/rider-cashouts/";
    write(decision, "cashout.reject", cashouts + cashout(rider), REJECTED);
    UUID paid = cashout(rider);
    write(decision, "cashout.sent", cashouts + paid, Map.of("decision", "sent"));
    write(
        decision,
        "cashout.paid",
        cashouts + paid,
        Map.of("decision", "paid", "reference", "UTR " + paid));
    Map<String, Object> failed = Map.of("decision", "failed", "reasonCode", "transfer_failed");
    String back =
        write(decision, "approval.request", cashouts + paid, failed, finance)
            .path("approval")
            .path("id")
            .asText();
    approve = send("POST", "/api/v1/admin/approvals/" + back + "/approve", null, admin);
    assertThat(actions(approve)).containsExactlyInAnyOrder("approval.approve", "cashout.correct");
    UUID sent = cashout(rider);
    ready(call("POST", cashouts + sent, Map.of("decision", "sent"), admin.token()));
    write(decision, "cashout.correct", cashouts + sent, failed);
  }

  private Sent handIn(String path, String amount, String key) {
    String id = UUID.randomUUID().toString();
    return new Sent(
        id,
        form(
            path,
            Map.of("amount", amount, "method", "cash"),
            null,
            admin.token(),
            "Idempotency-Key",
            key,
            "X-Request-Id",
            id));
  }

  private void payoutWrites(Login finance) throws Exception {
    String payments = "/api/v1/admin/payouts/payments";
    UUID shop = paidShop();
    UUID other = paidShop();
    UUID order = earned(shop, "30");
    earned(other, "6000");
    Sent both = send("POST", payments, Map.of("pharmacyIds", List.of(shop, other)), finance);
    assertThat(both.reply().status()).isEqualTo(200);
    assertThat(actions(both))
        .containsExactlyInAnyOrder("payout.prepare", "payout.prepare", "approval.request");
    covered.add("POST " + payments);
    String small = payment(shop);
    String large = payments + "/" + payment(other);
    String request =
        text("select approval_id::text from pharmacy_payment where pharmacy_id = ?", other);
    ready(call("POST", "/api/v1/admin/approvals/" + request + "/reject", reason(), admin.token()));
    write(
        "POST /api/v1/admin/payouts/payments/{id}/approval",
        "approval.request",
        large + "/approval",
        reason(),
        finance);
    // It ends the open request too.
    assertThat(actions(send("POST", large + "/withdraw", reason(), finance)))
        .containsExactlyInAnyOrder("payout.withdraw", "approval.fail");
    covered.add("POST /api/v1/admin/payouts/payments/{id}/withdraw");
    write(
        "POST /api/v1/admin/payouts/payments/{id}/sent",
        "payout.sent",
        payments + "/" + small + "/sent",
        null,
        finance);
    write(
        "POST /api/v1/admin/payouts/payments/{id}/paid",
        "payout.paid",
        payments + "/" + small + "/paid",
        Map.of("amount", "30", "reference", "NEFT " + small),
        finance);
    String failed =
        write(
                "POST /api/v1/admin/payouts/payments/{id}/failed",
                "approval.request",
                payments + "/" + small + "/failed",
                reason(),
                finance)
            .path("id")
            .asText();
    approved(failed, "payout.failed");
    String shops = "/api/v1/admin/payouts/shops/";
    Map<String, Object> correction = new LinkedHashMap<>(reason());
    correction.put("payoutId", order);
    correction.put("amount", "-5");
    String corrected =
        write(
                "POST /api/v1/admin/payouts/shops/{pharmacyId}/corrections",
                "approval.request",
                shops + shop + "/corrections",
                correction,
                finance)
            .path("id")
            .asText();
    approved(corrected, "payout.correct");
    write(
        "POST /api/v1/admin/payouts/shops/{pharmacyId}/holds",
        "payout.hold",
        shops + shop + "/holds",
        reason(),
        finance);
    write(
        "POST /api/v1/admin/payouts/holds/{id}/release",
        "payout.release",
        "/api/v1/admin/payouts/holds/"
            + text("select id::text from payout_hold where pharmacy_id = ?", shop)
            + "/release",
        reason(),
        finance);

    String bank = "POST /api/v1/admin/payouts/shops/{pharmacyId}/bank";
    write(bank, 1, "payout.bank_set", bankDetails(shop, "998877665544"));
    write(
        bank + "/{id}/refuse",
        "bank.refuse",
        shops + shop + "/bank/" + waiting(shop) + "/refuse",
        reason(),
        finance);
    write(bank, 1, "payout.bank_set", bankDetails(shop, "998877665544"));
    String confirmed =
        write(
                bank + "/{id}/confirm",
                "approval.request",
                shops + shop + "/bank/" + waiting(shop) + "/confirm",
                reason(),
                finance)
            .path("id")
            .asText();
    // Who recorded the details cannot confirm them.
    admin = login("admin");
    approved(confirmed, "bank.confirm");
  }

  private void approved(String request, String action) {
    assertThat(
            actions(send("POST", "/api/v1/admin/approvals/" + request + "/approve", null, admin)))
        .containsExactlyInAnyOrder("approval.approve", action);
  }

  private String payment(UUID shop) {
    return text(
        "select id::text from pharmacy_payment where pharmacy_id = ? and status = 'prepared'",
        shop);
  }

  private String waiting(UUID shop) {
    return text(
        "select id::text from pharmacy_bank_change where pharmacy_id = ? and state = 'waiting'",
        shop);
  }

  private Sent bankDetails(UUID shop, String number) throws Exception {
    StringBuilder parts = new StringBuilder();
    Map.of("kind", "bank", "holder", "Shop", "number", number, "ifsc", "HDFC0001234")
        .forEach(
            (name, value) ->
                parts
                    .append("\r\n--cut\r\nContent-Disposition: form-data; name=\"")
                    .append(name)
                    .append("\"\r\n\r\n")
                    .append(value));
    return multipart(
        "POST",
        "/api/v1/admin/payouts/shops/" + shop + "/bank",
        parts
            + "\r\n--cut\r\nContent-Disposition: form-data; name=\"proof\"; filename=\"p.pdf\""
            + "\r\nContent-Type: application/pdf\r\n\r\n%PDF-1.4");
  }

  private void supportWrites() throws Exception {
    String faqs = "/api/v1/support/faqs";
    Map<String, Object> text = Map.of("question", "When?", "answer", "Today");
    String first = write("POST /api/v1/support/faqs", "faq.change", faqs, text).path("id").asText();
    write("POST /api/v1/support/faqs", "faq.change", faqs, text);
    write(
        "PATCH /api/v1/support/faqs/{id}",
        "faq.change",
        faqs + "/" + first,
        Map.of("question", "When?", "answer", "Tomorrow", "published", true));
    List<String> order =
        new ArrayList<>(
            jdbc.queryForList(
                "select id::text from support_faq order by position, id", String.class));
    send("POST", faqs + "/order", Map.of("ids", order), admin);
    // One row for each question that moved.
    Collections.swap(order, 0, 1);
    write(
        "POST /api/v1/support/faqs/order",
        2,
        "faq.change",
        send("POST", faqs + "/order", Map.of("ids", order), admin));

    UUID id = supportCase(login("customer").id());
    String path = "/api/v1/support/cases/" + id;
    write("POST /api/v1/support/cases/{id}/claim", "case.take", path + "/claim", Map.of());
    write(
        "POST /api/v1/support/cases/{id}/messages [application/json]",
        "case.reply",
        path + "/messages",
        Map.of("text", "We look into it"));
    write(
        "POST /api/v1/support/cases/{id}/messages [multipart/form-data]",
        1,
        "case.reply",
        multipart(
            "POST",
            path + "/messages",
            "\r\n--cut\r\nContent-Disposition: form-data; name=\"text\"\r\n\r\nSee the photo"));
    write("POST /api/v1/support/cases/{id}/resolve", "case.resolve", path + "/resolve", Map.of());

    UUID lead = UUID.randomUUID();
    jdbc.update(
        "insert into website_leads (id, site, type, status, created_at, name, client_ip)"
            + " values (?, 'nammamedmate', 'contact', 'new', now(), 'Asha', '')",
        lead);
    String leads = "/api/v1/leads/" + lead;
    write("PATCH /api/v1/leads/{id}", "lead.stage", leads, Map.of("status", "contacted"));
    assertThat(actions(send("PATCH", leads, Map.of("status", "contacted"), admin))).isEmpty();
  }

  private void teamChatWrites() throws Exception {
    Login finance = platformStaff("finance");
    String direct =
        write(
                "POST /api/v1/team-chat/direct",
                "chat.direct",
                "/api/v1/team-chat/direct",
                Map.of("accountId", finance.id().toString()))
            .path("id")
            .asText();
    String group =
        write(
                "POST /api/v1/team-chat/groups",
                "chat.group",
                "/api/v1/team-chat/groups",
                Map.of("name", "Night shift"))
            .path("id")
            .asText();
    write(
        "POST /api/v1/team-chat/groups/{id}/members",
        "chat.member",
        "/api/v1/team-chat/groups/" + group + "/members",
        Map.of("accountId", finance.id().toString()));
    String message =
        write(
                "POST /api/v1/team-chat/threads/{id}/messages",
                1,
                "chat.message",
                multipart(
                    "POST",
                    "/api/v1/team-chat/threads/" + direct + "/messages",
                    "\r\n--cut\r\nContent-Disposition: form-data; name=\"text\"\r\n\r\nNeed the file"))
            .path("id")
            .asText();
    write(
        "PATCH /api/v1/team-chat/messages/{id}",
        "chat.edit",
        "/api/v1/team-chat/messages/" + message,
        Map.of("body", "Sending now"));
    write(
        "POST /api/v1/team-chat/threads/{id}/read",
        "chat.read",
        "/api/v1/team-chat/threads/" + direct + "/read",
        Map.of());
    write(
        "DELETE /api/v1/team-chat/messages/{id}",
        "chat.delete",
        "/api/v1/team-chat/messages/" + message,
        null);
    write(
        "DELETE /api/v1/team-chat/groups/{id}/members/{accountId}",
        "chat.member",
        "/api/v1/team-chat/groups/" + group + "/members/" + finance.id(),
        null);
  }

  private void catalogueWrites() {
    String tag = UUID.randomUUID().toString().substring(0, 8);
    Map<String, Object> drug = new LinkedHashMap<>();
    drug.put("productId", "lad" + tag);
    drug.put("productName", "Launch " + tag);
    drug.put("prescriptionRequired", false);
    drug.put("package", "Strip");
    drug.put("mrp", 18);
    drug.put("qtyUnit", "count");
    String drugs = "/api/v1/catalog/drugs";
    write("POST /api/v1/catalog/drugs", 2, "catalog.change", send("POST", drugs, drug, admin));
    drug.put("mrp", 20);
    Sent changed = send("PUT", drugs + "/lad" + tag, drug, admin);
    write("PUT /api/v1/catalog/drugs/{productId}", 2, "catalog.change", changed);
    assertThat(
            jdbc.queryForList(
                "select phase || ' ' || before_values::text || ' ' || after_values::text"
                    + " from staff_audit where request_id = ? order by phase desc",
                String.class,
                changed.requestId()))
        .containsExactly(
            "started {\"mrp\": \"18.00\"} {\"mrp\": \"20.00\"}",
            "done {\"mrp\": \"18.00\"} {\"mrp\": \"20.00\"}");
    assertThat(actions(send("PUT", drugs + "/lad" + tag, drug, admin))).isEmpty();
    // A refused change leaves nothing.
    assertThat(actions(send("POST", drugs, drug, admin))).isEmpty();

    Map<String, Object> soap = new LinkedHashMap<>();
    soap.put("productId", "laf" + tag);
    soap.put("productName", "Soap " + tag);
    soap.put("package", "Box");
    soap.put("type", "Soap");
    String fmcg = "/api/v1/catalog/fmcg";
    write("POST /api/v1/catalog/fmcg", 2, "catalog.change", send("POST", fmcg, soap, admin));
    soap.put("package", "Bottle");
    write(
        "PUT /api/v1/catalog/fmcg/{productId}",
        2,
        "catalog.change",
        send("PUT", fmcg + "/laf" + tag, soap, admin));

    String sections = "/api/v1/app-sections";
    Map<String, Object> section = new LinkedHashMap<>();
    section.put("title", "Launch " + tag);
    section.put("published", false);
    section.put(
        "categories",
        List.of(Map.of("name", "Care", "images", List.of("https://img.example/1.png"))));
    String id =
        write("POST /api/v1/app-sections", "section.change", sections, section)
            .path("section")
            .path("id")
            .asText();
    section.put("published", true);
    write("PUT /api/v1/app-sections/{id}", "section.publish", sections + "/" + id, section);

    String prep = "/api/v1/inventory-prep";
    String sheet =
        write("POST /api/v1/inventory-prep", "prep.create", prep, Map.of("name", "Launch " + tag))
            .path("list")
            .path("id")
            .asText();
    write(
        "PATCH /api/v1/inventory-prep/{id}",
        "prep.change",
        prep + "/" + sheet,
        Map.of("name", "Opening " + tag));
    Map<String, Object> one =
        Map.of("productId", "lad" + tag, "productName", "A", "batchNo", "B1", "qty", 5);
    Map<String, Object> two =
        Map.of("productId", "laf" + tag, "productName", "B", "batchNo", "B2", "qty", 6);
    String lines = "PUT /api/v1/inventory-prep/{id}/lines";
    write(lines, "prep.change", prep + "/" + sheet + "/lines", Map.of("lines", List.of(one)));
    Sent added =
        send("PUT", prep + "/" + sheet + "/lines", Map.of("lines", List.of(one, two)), admin);
    write(lines, 1, "prep.change", added);
    // Only the new line is stored, not the whole sheet.
    assertThat(
            text(
                "select after_values::text from staff_audit where request_id = ?",
                added.requestId()))
        .contains("B2")
        .doesNotContain("B1");
    write("DELETE /api/v1/inventory-prep/{id}", "prep.delete", prep + "/" + sheet, null);
  }

  private void couponWrites() throws Exception {
    Map<String, Object> coupon = coupon();
    Sent created = form("POST", "/api/v1/coupons", coupon);
    String id =
        write("POST /api/v1/coupons", 1, "coupon.change", created)
            .path("coupon")
            .path("id")
            .asText();
    coupon.put("title", "Second offer");
    String route = "PUT /api/v1/coupons/{id}";
    write(route, 1, "coupon.change", form("PUT", "/api/v1/coupons/" + id, coupon));
    coupon.put("active", false);
    write(route, 1, "coupon.stop", form("PUT", "/api/v1/coupons/" + id, coupon));
  }

  private void complianceWrites() throws Exception {
    String phone = phone();
    login("customer", phone);
    write(
        "POST /api/v1/admin/sensitive-views/subject",
        "audit.subject_search",
        SUBJECT,
        Map.of("phone", phone));
    write(
        "POST /api/v1/admin/messages/search",
        "message.search",
        "/api/v1/admin/messages/search",
        Map.of("phone", phone));
  }

  // ---- the log itself

  @Test
  void aLockedPharmacyShowsWhoWhenWhyAndWhat() throws Exception { // 02 AC-1
    UUID shop = pharmacy(login("pharmacy").id());
    assertThat(
            call("POST", "/pharmacy-owners/" + shop + "/block", Map.of(), admin.token()).status())
        .isEqualTo(400);
    Instant start = Instant.now();
    ready(
        call(
            "POST",
            "/pharmacy-owners/" + shop + "/block",
            Map.of("reasonCode", "other", "note", "Court order 7 of 2026"),
            admin.token()));
    JsonNode found =
        data(AUDIT + today() + "&action=pharmacy.lock&recordType=pharmacy&recordId=" + shop, admin);
    assertThat(found.path("total").asInt()).isEqualTo(1);
    JsonNode row = found.path("rows").get(0);
    assertThat(row.path("person").asText()).isEqualTo("Launch");
    assertThat(row.path("personId").asText()).isEqualTo(admin.id().toString());
    assertThat(row.path("roles").get(0).asText()).isEqualTo("admin");
    assertThat(row.path("action").asText()).isEqualTo("pharmacy.lock");
    assertThat(row.path("reasonCode").asText()).isEqualTo("other");
    assertThat(row.path("reason").asText()).isEqualTo("Court order 7 of 2026");
    assertThat(Instant.parse(row.path("at").asText()))
        .isBetween(start.minusSeconds(1), Instant.now());
    JsonNode detail = data(AUDIT + "/" + row.path("id").asText(), admin);
    assertThat(detail.path("before").path("locked").asBoolean()).isFalse();
    assertThat(detail.path("after").path("locked").asBoolean()).isTrue();
    assertThat(detail.path("networkAddress").asText()).isEqualTo("127.0.0.1");
    assertThat(detail.path("requestId").asText()).isNotBlank();
    assertThat(call("GET", AUDIT + "/" + UUID.randomUUID(), null, admin.token()).status())
        .isEqualTo(404);
  }

  @Test
  void theLogNamesTheRecordAsItIsCalledToday() throws Exception { // 02 AC-1
    UUID shop = pharmacy(login("pharmacy").id());
    Login person = platformStaff("support");
    Login rider = rider();
    String tag = UUID.randomUUID().toString().substring(0, 8);
    Map<String, Object> coupon = coupon();
    String couponId =
        form("POST", "/api/v1/coupons", coupon)
            .reply()
            .body()
            .path("data")
            .path("coupon")
            .path("id")
            .asText();
    ready(call("POST", "/pharmacy-owners/" + shop + "/block", reason(), admin.token()));
    ready(call("PATCH", "/staff/" + person.id(), Map.of("displayName", "Asha"), admin.token()));
    collected(rider, "300.00");
    ready(deposit(rider, "100", tag, admin.token()));
    Map<String, Object> drug = new LinkedHashMap<>();
    drug.put("productId", "lad" + tag);
    drug.put("productName", "Launch " + tag);
    drug.put("prescriptionRequired", false);
    drug.put("package", "Strip");
    drug.put("mrp", 18);
    drug.put("qtyUnit", "count");
    ready(call("POST", "/api/v1/catalog/drugs", drug, admin.token()));
    UUID customer = login("customer").id();
    UUID order = placed(customer, rider.id(), shop, "RIDER_ASSIGNED", stock(shop, 5), 1, "15");
    ready(call("POST", "/api/v1/admin/orders/" + order + "/reassign", reason(), admin.token()));

    // A name is read, not stored.
    jdbc.update("update pharmacy set name = 'Second Name' where id = ?", shop);
    for (Map.Entry<String, String> name :
        Map.of(
                shop.toString(),
                "Second Name",
                person.id().toString(),
                "Asha",
                rider.id().toString(),
                "Launch Rider",
                couponId,
                coupon.get("code").toString(),
                "lad" + tag,
                "Launch " + tag)
            .entrySet()) {
      assertThat(named(name.getKey()).path("recordName").asText()).isEqualTo(name.getValue());
    }
    JsonNode moved = named(order.toString());
    assertThat(moved.path("recordName").isNull()).isTrue();
    JsonNode detail = data(AUDIT + "/" + moved.path("id").asText(), admin);
    assertThat(detail.path("before").path("riderId").asText()).isEqualTo(rider.id().toString());
    assertThat(detail.path("names").path(rider.id().toString()).asText()).isEqualTo("Launch Rider");
  }

  private JsonNode named(String record) {
    return data(AUDIT + today() + "&recordId=" + record, admin).path("rows").get(0);
  }

  @Test
  void aPaymentStaysAsItIsWhenItsRowCannotBeSaved() throws Exception { // 02 AC-3
    UUID shop = paidShop();
    earned(shop, "30");
    String id = prepare(shop, admin).path("paymentId").asText();
    ready(call("POST", "/api/v1/admin/payouts/payments/" + id + "/sent", null, admin.token()));
    doThrow(new IllegalStateException("audit is down")).when(rows).saveAndFlush(any());
    try {
      assertThat(pay(id, "30", "NEFT " + id, admin).status()).isEqualTo(500);
      // One shop that breaks is said for this shop. Nothing of it stays.
      earned(shop, "5");
      assertThat(prepare(shop, admin).path("problem").asText())
          .isEqualTo("The payment could not be prepared. Try again.");
    } finally {
      reset(rows);
    }
    assertThat(text("select status from pharmacy_payment where id = ?::uuid", id))
        .isEqualTo("sent");
    assertThat(number("select count(*) from used_reference where used_id = ?::uuid", id)).isZero();
    ready(pay(id, "30", "NEFT " + id, admin));
    assertThat(prepare(shop, admin).path("total").asText()).isEqualTo("5.00");
  }

  @Test
  void theDatabaseRefusesToChangeOrDeleteARow() throws Exception { // 02 AC-4
    UUID shop = pharmacy(login("pharmacy").id());
    ready(call("POST", "/pharmacy-owners/" + shop + "/block", reason(), admin.token()));
    assertThat(data("/api/v1/admin/riders/" + rider().id(), admin)).isNotNull();
    jdbc.execute(
        "grant update, delete, truncate on staff_audit, health_access_log to current_user");
    try {
      // Even with the rights back, the trigger refuses.
      for (String change :
          List.of(
              "update staff_audit set reason = 'x'",
              "delete from staff_audit",
              "truncate staff_audit",
              "update health_access_log set reason = 'x'",
              "delete from health_access_log",
              "truncate health_access_log")) {
        assertThatThrownBy(() -> jdbc.execute(change))
            .as(change)
            .rootCause()
            .hasMessageContaining("can only be added");
      }
    } finally {
      jdbc.execute(
          "revoke update, delete, truncate on staff_audit, health_access_log from current_user");
    }
    assertThat(
            number(
                "select count(*) from information_schema.role_table_grants where table_name in"
                    + " ('staff_audit', 'health_access_log') and privilege_type in"
                    + " ('UPDATE', 'DELETE', 'TRUNCATE')"))
        .isZero();
  }

  @Test
  void aRowNeedsTheTransactionOfItsChange() {
    assertThatThrownBy(() -> audit.write(AuditEntry.of("a.b", "x", 1)))
        .isInstanceOf(IllegalTransactionStateException.class);
    assertThatThrownBy(() -> audit.system(AuditEntry.of("a.b", "x", 1)))
        .isInstanceOf(IllegalTransactionStateException.class);
  }

  @Test
  void aRefusedWriteLeavesNoRow() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Sent refused =
        send("POST", "/pharmacy-owners/" + shop + "/block", reason(), platformStaff("support"));
    assertThat(refused.reply().status()).isEqualTo(403);
    assertThat(actions(refused)).isEmpty();
    // Four people press at the same moment. One change, one row for the lock and one for the hold.
    List<Reply> replies =
        together(
            4, () -> call("POST", "/pharmacy-owners/" + shop + "/block", reason(), admin.token()));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(
            jdbc.queryForList(
                "select action from staff_audit where record_id = ?",
                String.class,
                shop.toString()))
        .containsExactlyInAnyOrder("pharmacy.lock", "payout.hold");
  }

  @Test
  void theSystemIsNamedForItsOwnWork() throws Exception {
    UUID order = order(login("customer").id(), null, "PAYMENT_PENDING", "10");
    jdbc.update(
        "update customer_order set updated_at = now() - interval '2 days' where id = ?", order);
    jdbc.update("delete from shedlock where name = 'orderExpiry'");
    expiry.sweep();
    Map<String, Object> row =
        jdbc.queryForMap("select * from staff_audit where record_id = ?", order.toString());
    assertThat(row.get("actor_name")).isEqualTo("System");
    assertThat(row.get("actor_account_id")).isNull();
    assertThat(row.get("mark")).isEqualTo("system");
    assertThat(row.get("action")).isEqualTo("order.cancel");
    assertThat(row.get("reason")).isNotNull();
    JsonNode listed = data(AUDIT + today() + "&mark=system&recordId=" + order, admin);
    assertThat(listed.path("rows").get(0).path("roles")).isEmpty();
  }

  @Test
  void theNightlyCheckListsACatalogueChangeThatNeverFinished(CapturedOutput output) {
    UUID open = UUID.randomUUID();
    UUID saved = UUID.randomUUID();
    UUID failed = UUID.randomUUID();
    String insert =
        "insert into staff_audit (id, at, actor_roles, action, record_type, record_id, phase,"
            + " started_id) values (?, now() - interval '40 days', 'sales', 'catalog.change',"
            + " 'product', 'DR1', ?, ?)";
    for (UUID started : List.of(open, saved, failed)) {
      jdbc.update(insert, started, "started", null);
    }
    jdbc.update(insert, UUID.randomUUID(), "done", saved);
    jdbc.update(insert, UUID.randomUUID(), "failed", failed);
    jdbc.update("delete from shedlock where name = 'auditCheck'");
    check.unfinished();
    // It does not go silent, however old it is.
    assertThat(output)
        .contains(open.toString())
        .doesNotContain(saved.toString())
        .doesNotContain(failed.toString());
  }

  @Test
  void aCatalogueChangeThatFailedIsNotLeftOpen() {
    String product = "lad" + UUID.randomUUID().toString().substring(0, 8);
    asAdmin(
        () -> {
          TransactionTemplate catalogue = new TransactionTemplate(catalogueTransactions);
          assertThatThrownBy(
                  () ->
                      catalogue.executeWithoutResult(
                          state -> {
                            audit.catalogue(
                                AuditEntry.of("catalog.change", "product", product)
                                    .change("mrp", "18.00", "20.00"));
                            throw new IllegalStateException("The stock did not follow");
                          }))
              .hasMessage("The stock did not follow");
        });
    assertThat(
            jdbc.queryForList(
                "select phase from staff_audit where record_id = ? order by at, phase desc",
                String.class,
                product))
        .containsExactly("started", "failed");
    JsonNode last = data(AUDIT + today() + "&recordId=" + product, admin).path("rows");
    assertThat(last).extracting(row -> row.path("phase").asText()).contains("failed");
  }

  /** A mail or a refund that follows must not leave while the row can still fail. */
  @Test
  void aRowIsInTheDatabaseBeforeTheChangeGoesOn() {
    String record = UUID.randomUUID().toString();
    asAdmin(
        () ->
            new TransactionTemplate(transactions)
                .executeWithoutResult(
                    state -> {
                      audit.write(AuditEntry.of("lead.stage", "lead", record));
                      audit.system(AuditEntry.of("lead.stage", "lead", record));
                      assertThat(
                              number(
                                  "select count(*) from staff_audit where record_id = ?", record))
                          .isEqualTo(2);
                      state.setRollbackOnly();
                    }));
    assertThat(number("select count(*) from staff_audit where record_id = ?", record)).isZero();
  }

  private void asAdmin(Runnable work) {
    CurrentPrincipal.set(
        new Principal(
            admin.id(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    try {
      work.run();
    } finally {
      CurrentPrincipal.clear();
    }
  }

  // ---- two people at the same moment

  /** Every row starts from the value that the row before it left, and the last one is the truth. */
  @SuppressWarnings("unchecked")
  private void follows(String record, String field, Object stored) throws Exception {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "select before_values::text as b, after_values::text as a from staff_audit"
                + " where record_id = ? and jsonb_exists(coalesce(after_values, before_values), ?)"
                + " order by at",
            record,
            field);
    Object last = null;
    for (Map<String, Object> row : rows) {
      Map<String, Object> before = json.readValue(row.get("b") + "", Map.class);
      Map<String, Object> after = json.readValue(row.get("a") + "", Map.class);
      if (last != null) {
        assertThat(before.get(field)).as(field).isEqualTo(last);
      }
      last = after.get(field);
    }
    assertThat(last).as(field).isEqualTo(stored);
  }

  @Test
  void theLogIsTrueWhenTwoAdminsChangeOnePerson() throws Exception { // 02 AC-2
    for (int round = 0; round < 6; round++) {
      Login person = platformStaff("support");
      String path = "/staff/" + person.id();
      AtomicInteger at = new AtomicInteger();
      List<Reply> replies =
          together(
              5,
              () -> {
                int turn = at.getAndIncrement();
                if (turn == 0) {
                  Map<String, Object> left = Map.of("reasonCode", "left");
                  return call("POST", path + "/disable", left, admin.token());
                }
                Map<String, Object> body =
                    Map.of(
                        "displayName",
                        "Asha " + turn,
                        "subtypes",
                        List.of(ROLES.get(turn)),
                        "reason",
                        "Other work");
                return call("PATCH", path, body, admin.token());
              });
      assertThat(count(replies, 200)).isEqualTo(5);
      Map<String, Object> stored =
          jdbc.queryForMap("select disabled, display_name from account where id = ?", person.id());
      assertThat(stored.get("disabled")).as("round " + round).isEqualTo(true);
      follows(person.id().toString(), "status", "disabled");
      follows(person.id().toString(), "displayName", stored.get("display_name"));
      follows(
          person.id().toString(),
          "roles",
          jdbc.queryForList(
              "select subtype from staff_subtype where account_id = ?", String.class, person.id()));
    }
    // The same press four times is one change.
    Login person = platformStaff("support");
    together(
        4,
        () ->
            call(
                "POST",
                "/staff/" + person.id() + "/disable",
                Map.of("reasonCode", "left"),
                admin.token()));
    assertThat(
            number("select count(*) from staff_audit where record_id = ?", person.id().toString()))
        .isEqualTo(1);
  }

  @Test
  void anEditCannotSwitchAStoppedCouponOnUnseen() throws Exception { // 02 AC-2
    for (int round = 0; round < 6; round++) {
      Map<String, Object> coupon = coupon();
      String path =
          "/api/v1/coupons/"
              + form("POST", "/api/v1/coupons", coupon)
                  .reply()
                  .body()
                  .path("data")
                  .path("coupon")
                  .path("id")
                  .asText();
      AtomicInteger at = new AtomicInteger();
      List<Reply> replies =
          together(
              5,
              () -> {
                int turn = at.getAndIncrement();
                Map<String, Object> body = new LinkedHashMap<>(coupon);
                body.put(turn == 0 ? "active" : "title", turn == 0 ? false : "Offer " + turn);
                return form("PUT", path, body).reply();
              });
      assertThat(count(replies, 200)).isEqualTo(5);
      String id = path.substring(path.lastIndexOf('/') + 1);
      Map<String, Object> stored =
          jdbc.queryForMap("select active, title from coupon where id = ?", UUID.fromString(id));
      follows(id, "active", stored.get("active"));
      follows(id, "title", stored.get("title"));
    }
  }

  @Test
  void theLogIsReadByComplianceAndAdminsAndNeedsDays() throws Exception { // 02 AC-7
    for (String role : List.of("finance", "support", "sales", "pharmacist")) {
      Login person = platformStaff(role);
      for (String path :
          List.of(AUDIT + today(), AUDIT + "/" + UUID.randomUUID(), VIEWS + today())) {
        assertThat(call("GET", path, null, person.token()).status()).as(role).isEqualTo(403);
      }
    }
    Login compliance = platformStaff("compliance");
    assertThat(call("GET", AUDIT + today(), null, compliance.token()).status()).isEqualTo(200);
    for (String bad :
        List.of(
            "",
            "?from=2026-01-01",
            "?from=2026-01-01&to=2026-04-03",
            today() + "&page=0",
            today() + "&mark=odd")) {
      assertThat(call("GET", AUDIT + bad, null, compliance.token()).status())
          .as(bad)
          .isEqualTo(400);
    }
    for (String bad : List.of("", today() + "&kind=odd", today() + "&subject=Asha")) {
      assertThat(call("GET", VIEWS + bad, null, compliance.token()).status())
          .as(bad)
          .isEqualTo(400);
    }
  }

  @Test
  void theFiltersFindARowInItsIndianDay() throws Exception { // 02 AC-8
    String record = UUID.randomUUID().toString();
    String name = "Zed%" + record.substring(0, 6);
    UUID person = UUID.randomUUID();
    String insert =
        "insert into staff_audit (id, at, actor_account_id, actor_name, actor_roles, action,"
            + " record_type, record_id, mark) values (?, ?::timestamptz, ?, ?, 'finance,support',"
            + " 'order.cancel', 'order', ?, ?)";
    // 23:59 in India on the day before, and two moments of the day itself.
    jdbc.update(insert, UUID.randomUUID(), "2001-05-09T18:29:00Z", person, name, record, null);
    jdbc.update(insert, UUID.randomUUID(), "2001-05-09T18:30:00Z", person, name, record, "bulk");
    jdbc.update(insert, UUID.randomUUID(), "2001-05-10T18:29:59Z", person, name, record, null);
    String day = AUDIT + "?from=2001-05-10&to=2001-05-10&recordId=" + record;
    JsonNode found = data(day, admin);
    assertThat(found.path("total").asInt()).isEqualTo(2);
    assertThat(found.path("rows").get(0).path("at").asText())
        .startsWith("2001-05-10T23:59:59+05:30");
    assertThat(found.path("rows").get(0).path("roles")).hasSize(2);
    assertThat(data(day + "&page=2&size=1", admin).path("rows")).hasSize(1);
    for (Map.Entry<String, Integer> filter :
        Map.of(
                "&person=zed%25" + record.substring(0, 6),
                2,
                "&person=zed_",
                0,
                "&person=" + person,
                2,
                "&action=order.cancel",
                2,
                "&action=order.reassign",
                0,
                "&recordType=rider",
                0,
                "&mark=bulk",
                1)
            .entrySet()) {
      assertThat(data(day + filter.getKey(), admin).path("total").asInt())
          .as(filter.getKey())
          .isEqualTo(filter.getValue());
    }
  }

  // ---- sensitive views

  @Test
  void complianceFindsWhoOpenedAPrescription() throws Exception { // 02 AC-5
    String phone = phone();
    Login customer = login("customer", phone);
    UUID upload = upload(customer.id());
    Login pharmacist = platformStaff("pharmacist");
    Login compliance = platformStaff("compliance");
    String file = "/api/v1/prescription-uploads/" + upload + "/file";
    assertThat(raw(file, pharmacist.token())).isEqualTo(200);
    // The customer reads the same file, and nobody else needs to know.
    assertThat(raw(file, customer.token())).isEqualTo(200);

    // The phone number goes into a body, and only the account id into an address.
    Login rider = login("rider", phone);
    Reply accounts = call("POST", SUBJECT, Map.of("phone", phone), compliance.token());
    assertThat(accounts.body().path("data").path("accountIds"))
        .extracting(JsonNode::asText)
        .containsExactlyInAnyOrder(customer.id().toString(), rider.id().toString());
    String nobody = phone();
    assertThat(call("POST", SUBJECT, Map.of("phone", nobody), compliance.token()).status())
        .isEqualTo(404);
    assertThat(call("POST", SUBJECT, Map.of("phone", "98"), compliance.token()).status())
        .isEqualTo(400);
    assertThat(call("GET", VIEWS + today() + "&subject=" + phone, null, admin.token()).status())
        .isEqualTo(400);
    assertThat(
            call("POST", SUBJECT, Map.of("phone", phone), platformStaff("support").token())
                .status())
        .isEqualTo(403);

    String both = customer.id() + "," + rider.id();
    String search = VIEWS + today() + "&subject=" + both;
    JsonNode found = data(search, compliance);
    assertThat(found.path("total").asInt()).isEqualTo(1);
    JsonNode row = found.path("rows").get(0);
    assertThat(row.path("personId").asText()).isEqualTo(pharmacist.id().toString());
    assertThat(row.path("subject").asText()).isEqualTo("Launch");
    assertThat(row.path("kind").asText()).isEqualTo("prescription");
    assertThat(row.path("detail").asText()).isEqualTo("page 1");
    assertThat(row.path("refused").asBoolean()).isFalse();
    assertThat(data(search + "&kind=patient", compliance).path("total").asInt()).isZero();
    assertThat(
            data(VIEWS + today() + "&person=" + pharmacist.id(), compliance).path("total").asInt())
        .isEqualTo(1);

    // A refusal before the record was looked up names no customer, and it is listed too.
    UUID other = UUID.randomUUID();
    assertThat(raw("/api/v1/prescription-uploads/" + other, platformStaff("support").token()))
        .isEqualTo(403);
    JsonNode refusals = data(VIEWS + today() + "&size=100", admin).path("rows");
    assertThat(refusals)
        .anySatisfy(
            view -> {
              assertThat(view.path("recordId").asText()).isEqualTo(other.toString());
              assertThat(view.path("refused").asBoolean()).isTrue();
              assertThat(view.path("subject").isNull()).isTrue();
            });
    assertThat(data(VIEWS + today() + "&subject=" + customer.id(), admin).path("total").asInt())
        .isEqualTo(1);

    // AUD-5: reading the list is itself in the audit log, without the phone number.
    assertThat(
            jdbc.queryForList(
                "select record_id from staff_audit where action = 'audit.views_read'"
                    + " and actor_account_id = ? order by at",
                String.class,
                compliance.id()))
        .containsExactly(both, both, "all");

    // Each search leaves a row, also one that found nobody. The number is in none of them.
    List<Map<String, Object>> searches =
        jdbc.queryForList(
            "select record_id, a::text as whole from staff_audit a"
                + " where action = 'audit.subject_search' and actor_account_id = ? order by at",
            compliance.id());
    assertThat(searches).hasSize(2);
    assertThat(searches.get(0).get("record_id").toString().split(","))
        .containsExactlyInAnyOrder(customer.id().toString(), rider.id().toString());
    assertThat(searches.get(1).get("record_id")).isEqualTo("unknown");
    assertThat(searches)
        .allSatisfy(
            left ->
                assertThat(left.get("whole").toString())
                    .doesNotContain(phone.substring(phone.length() - 10))
                    .doesNotContain(nobody.substring(nobody.length() - 10)));
  }

  @Test
  void aViewThatCannotBeRecordedDoesNotHappen() throws Exception {
    UUID upload = upload(login("customer").id());
    doThrow(new IllegalStateException("log is down")).when(views).save(any());
    try {
      for (String path :
          List.of(
              "/api/v1/prescription-uploads/" + upload,
              "/api/v1/prescription-uploads/" + upload + "/file")) {
        assertThat(raw(path, admin.token())).as(path).isEqualTo(500);
      }
    } finally {
      reset(views);
    }
  }

  @Test
  void everySensitiveViewIsRecordedAndSoIsEveryRefusal() throws Exception {
    Login rider = rider();
    String key = store.put(UUID.randomUUID(), rider.id().toString(), new byte[] {1}, "image/png");
    jdbc.update(
        "insert into rider_document (id, account_id, slot, object_key, content_type, file_name)"
            + " values (?, ?, 'pan', ?, 'image/png', 'pan.png')",
        UUID.randomUUID(),
        rider.id(),
        key);
    UUID photo = UUID.randomUUID();
    jdbc.update(
        "insert into rider_photo (id, account_id, object_key, content_type, latitude, longitude,"
            + " created_at) values (?, ?, ?, 'image/png', 1, 2, now())",
        photo,
        rider.id(),
        key);
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    jdbc.update(
        "insert into pharmacy_document (id, pharmacy_id, slot, object_key, content_type)"
            + " values (?, ?, 'gst', ?, 'image/png')",
        UUID.randomUUID(),
        shop,
        key);
    Login customer = login("customer");
    UUID order = prescriptionOrder(customer.id());
    UUID upload = upload(customer.id());
    UUID request = medicineRequest(customer.id());
    UUID message = UUID.randomUUID();
    jdbc.update(
        "insert into support_message (id, case_id, author_id, body, created_at, image_type,"
            + " image_bytes) values (?, ?, ?, 'See', now(), 'image/png', ?)",
        message,
        supportCase(customer.id()),
        customer.id(),
        new byte[] {1});

    Login finance = platformStaff("finance");
    Login support = platformStaff("support");
    String riders = "/api/v1/admin/riders/" + rider.id();
    opened("rider_document", riders + "/documents/pan", rider.id(), "pan", finance);
    opened("rider_document", riders + "/photos/" + photo, rider.id(), "photo " + photo, finance);
    opened(
        "pharmacy_document", "/pharmacies/" + shop + "/documents/gst", owner.id(), "gst", support);
    String orders = "/api/v1/admin/order-prescriptions/" + order;
    opened("prescription", orders, customer.id(), "order", support);
    opened("prescription", orders + "/file", customer.id(), "page 1", support);
    opened("prescription", "/api/v1/prescription-uploads/" + upload, customer.id(), null, support);
    opened(
        "prescription",
        "/api/v1/prescription-uploads/" + upload + "/file",
        customer.id(),
        "page 1",
        support);
    opened(
        "medicine_request", "/api/v1/medicine-requests/" + request, customer.id(), null, support);
    String image = "/api/v1/support/messages/" + message + "/image";
    opened("support_photo", image, customer.id(), null, finance);
    opened("prescription", orders + "/file/0", customer.id(), "page 1", support);
    String file = "prescription-uploads/" + upload + "/file";
    for (String path : List.of(file + "/0", "customer/" + file, "customer/" + file + "/0")) {
      opened("prescription", "/api/v1/" + path, customer.id(), "page 1", support);
    }
    ready(bankDetails(shop, "998877665544").reply());
    opened(
        "pharmacy_document",
        "/api/v1/admin/payouts/shops/" + shop + "/bank/" + waiting(shop) + "/proof",
        owner.id(),
        "bank-proof",
        support);
    collected(rider, "100");
    String entry =
        form(
                "/api/v1/admin/riders/" + rider.id() + "/cash-deposits",
                Map.of("amount", "100", "method", "cash"),
                "\u0089PNG\r\n\u001a\n",
                admin.token(),
                "Idempotency-Key",
                "photo")
            .body()
            .at("/data/entryId")
            .asText();
    opened(
        "rider_document",
        "/api/v1/admin/riders/" + rider.id() + "/cash/" + entry + "/photo",
        rider.id(),
        "cash photo " + entry,
        support);
    Login pharmacist = platformStaff("pharmacist");
    ready(registration("/staff/" + pharmacist.id()).reply());
    opened(
        "staff_document",
        "/staff/" + pharmacist.id() + "/registration/proof",
        pharmacist.id(),
        "registration",
        platformStaff("support"));
    assertThat(openedRoutes).as("every route of SENSITIVE_READ").isEqualTo(SENSITIVE_READ);
    // The owner opens the shop's own paper without a row.
    int before = number("select count(*) from health_access_log");
    assertThat(raw("/pharmacies/" + shop + "/documents/gst", owner.token())).isEqualTo(200);
    assertThat(number("select count(*) from health_access_log")).isEqualTo(before);
  }

  /** The admin opens it and leaves one row, and the other person is refused and leaves one. */
  private void opened(String kind, String path, UUID subject, String detail, Login refused)
      throws Exception {
    assertThat(raw(path, admin.token())).as(path).isEqualTo(200);
    SENSITIVE_READ.stream()
        .filter(route -> path.matches(route.substring(4).replaceAll("\\{[^}]+}", "[^/]+")))
        .forEach(openedRoutes::add);
    Map<String, Object> row = lastView(admin);
    assertThat(row.get("kind")).as(path).isEqualTo(kind);
    assertThat(row.get("subject_account_id")).as(path).isEqualTo(subject);
    assertThat(row.get("refused")).isEqualTo(false);
    if (detail != null) {
      assertThat(row.get("detail")).isEqualTo(detail);
    }
    assertThat(row.get("network_address")).isEqualTo("127.0.0.1");
    int before = number("select count(*) from health_access_log where refused");
    assertThat(raw(path, refused.token())).as(path).isEqualTo(403);
    assertThat(number("select count(*) from health_access_log where refused"))
        .as(path)
        .isEqualTo(before + 1);
    assertThat(lastView(refused).get("kind")).as(path).isEqualTo(kind);
  }

  @Test
  void aFullNumberNeedsAReasonAndLeavesARow() throws Exception {
    Login rider = rider();
    jdbc.update(
        "update rider_profile set pan_number = 'ABCDE1234F', account_number = '123456789012',"
            + " aadhaar_number = '123412341234', driving_licence_number = 'KA0120110012345',"
            + " registration_certificate_number = 'KA01AB1234' where account_id = ?",
        rider.id());
    String riders = "/api/v1/admin/riders/" + rider.id();
    Login finance = platformStaff("finance");
    Login support = platformStaff("support");
    JsonNode detail = data(riders, admin);
    assertThat(detail.path("panNumber").asText()).isEqualTo("•••• 234F");
    assertThat(detail.path("accountNumber").asText()).isEqualTo("•••• 9012");
    assertThat(detail.path("drivingLicenceNumber").asText()).isEqualTo("•••• 2345");
    assertThat(detail.path("registrationCertificateNumber").asText()).isEqualTo("•••• 1234");
    Map<String, String> full =
        Map.of(
            "panNumber", "ABCDE1234F",
            "accountNumber", "123456789012",
            "upiId", "launch@upi",
            "aadhaarNumber", "123412341234",
            "drivingLicenceNumber", "KA0120110012345",
            "registrationCertificateNumber", "KA01AB1234");
    for (Map.Entry<String, String> number : full.entrySet()) {
      shown(riders + "/number", number.getKey(), number.getValue(), "rider.number_view", rider);
    }
    Map<String, Object> asked = Map.of("field", "panNumber", "reason", "Bank asked");
    assertThat(call("POST", riders + "/number", asked, finance.token()).status()).isEqualTo(403);
    assertThat(lastView(finance))
        .containsEntry("refused", true)
        .containsEntry("detail", "panNumber");
    assertThat(
            call(
                    "POST",
                    riders + "/number",
                    Map.of("field", "accountNumber", "reason", "Bank asked"),
                    finance.token())
                .status())
        .isEqualTo(200);
    assertThat(call("POST", riders + "/number", asked, support.token()).status()).isEqualTo(403);
    // The caller chose this text, so it is not stored.
    Map<String, Object> odd = Map.of("field", "998877665544", "reason", "Bank asked");
    assertThat(call("POST", riders + "/number", odd, support.token()).status()).isEqualTo(403);
    assertThat(lastView(support)).containsEntry("detail", "unknown field");
    for (Map<String, Object> bad :
        List.<Map<String, Object>>of(
            Map.of("field", "panNumber"),
            Map.of("field", "phone", "reason", "Bank asked"),
            Map.of("reason", "Bank asked"))) {
      assertThat(call("POST", riders + "/number", bad, admin.token()).status()).isEqualTo(400);
    }
    jdbc.update("update rider_profile set pan_number = null where account_id = ?", rider.id());
    assertThat(call("POST", riders + "/number", asked, admin.token()).status()).isEqualTo(404);
    assertThat(
            call(
                    "POST",
                    "/api/v1/admin/riders/" + login("rider").id() + "/number",
                    asked,
                    admin.token())
                .status())
        .isEqualTo(404);

    // The cash-out keeps the bank number of the day it was asked for.
    UUID upi = cashout(rider);
    JsonNode queue = data("/api/v1/admin/rider-cashouts?size=100", finance).path("cashouts");
    for (JsonNode row : queue) {
      if (row.path("id").asText().equals(upi.toString())) {
        assertThat(row.path("upiId").asText()).isEqualTo("la•••@upi");
      }
    }
    UUID bank = cashout(rider);
    byHand(
        "update rider_cashout set payout_kind = 'bank', account_number = '998877665544'"
            + " where id = ?",
        bank);
    String cashouts = "/api/v1/admin/rider-cashouts/";
    shown(cashouts + upi + "/number", null, receiver(rider), "rider.number_view", rider);
    shown(cashouts + bank + "/number", null, "998877665544", "rider.number_view", rider);
    assertThat(call("POST", cashouts + bank + "/number", reason(), support.token()).status())
        .isEqualTo(403);
    assertThat(
            call("POST", cashouts + UUID.randomUUID() + "/number", reason(), admin.token())
                .status())
        .isEqualTo(404);
  }

  @Test
  void staffSeeMaskedPharmacyNumbersAndTheOwnerSeesThemInFull() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    Map<String, String> full =
        Map.of(
            "gstin", "29ABCDE1234F1Z5",
            "pan", "ABCDE1234F",
            "drugLicenceNo", "KA-B21-123456",
            "fssaiNo", "11223344556677",
            "tradeLicenceNo", "TL-2026-000123");
    jdbc.update(
        "update pharmacy set gstin = ?, pan = ?, drug_licence_no = ?, fssai_no = ?,"
            + " trade_licence_no = ? where id = ?",
        full.get("gstin"),
        full.get("pan"),
        full.get("drugLicenceNo"),
        full.get("fssaiNo"),
        full.get("tradeLicenceNo"),
        shop);
    jdbc.update(
        "insert into pharmacy_document (id, pharmacy_id, slot, object_key, content_type)"
            + " values (?, ?, 'gst', 'k', 'image/png')",
        UUID.randomUUID(),
        shop);
    String path = "/pharmacy-owners/" + shop;
    JsonNode own = data("/pharmacy/application", owner);
    for (Map.Entry<String, String> number : full.entrySet()) {
      String masked = "•••• " + number.getValue().substring(number.getValue().length() - 4);
      assertThat(data(path, admin).path(number.getKey()).asText()).isEqualTo(masked);
      assertThat(data("/pharmacy-applications/" + shop, admin).path(number.getKey()).asText())
          .isEqualTo(masked);
      assertThat(own.path(number.getKey()).asText()).isEqualTo(number.getValue());
      shown(path + "/number", number.getKey(), number.getValue(), "pharmacy.number_view", owner);
    }
    // A stored file opens only through the route that writes the row.
    for (String record : List.of(path, "/pharmacy-applications/" + shop)) {
      assertThat(data(record, admin).path("documents").get(0).path("url").asText())
          .isEqualTo("/pharmacies/" + shop + "/documents/gst");
    }
    Map<String, Object> asked = Map.of("field", "pan", "reason", "Bank asked");
    Login support = platformStaff("support");
    assertThat(call("POST", path + "/number", asked, support.token()).status()).isEqualTo(403);
    assertThat(lastView(support))
        .containsEntry("kind", "pharmacy.number_view")
        .containsEntry("detail", "pan");
    assertThat(call("POST", path + "/number", Map.of(), support.token()).status()).isEqualTo(403);
    assertThat(lastView(support)).containsEntry("detail", "unknown field");
    for (Map<String, Object> bad :
        List.<Map<String, Object>>of(
            Map.of("field", "pan"), reason(), Map.of("field", "phone", "reason", "Bank asked"))) {
      assertThat(call("POST", path + "/number", bad, admin.token()).status()).isEqualTo(400);
    }
    jdbc.update("update pharmacy set pan = null where id = ?", shop);
    assertThat(call("POST", path + "/number", asked, admin.token()).status()).isEqualTo(404);
  }

  private void shown(String path, String field, String value, String kind, Login subject) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("field", field);
    body.put("reason", "Bank asked about 123456789012");
    Reply reply = call("POST", path, body, admin.token());
    ready(reply);
    assertThat(reply.body().path("data").path("value").asText()).isEqualTo(value);
    Map<String, Object> row = lastView(admin);
    assertThat(row.get("kind")).isEqualTo(kind);
    assertThat(row.get("subject_account_id")).isEqualTo(subject.id());
    assertThat(row.get("detail")).isEqualTo(field == null ? "cash-out" : field);
    assertThat(row.get("reason")).isEqualTo("Bank asked about •••• 9012");
  }

  // ---- helpers

  private record Sent(String requestId, Reply reply) {}

  private static Map<String, Object> coupon() {
    Map<String, Object> coupon = new LinkedHashMap<>();
    coupon.put("code", code());
    coupon.put("title", "Welcome offer");
    coupon.put("discountType", "pct");
    coupon.put("discountValue", "10.00");
    coupon.put("pharmacyScope", "all");
    coupon.put("pharmacyIds", List.of());
    coupon.put("active", true);
    return coupon;
  }

  private static Map<String, Object> reason() {
    // Every code list has "other". It needs a note, and the plain routes read only the reason.
    return Map.of("reason", "Court order", "reasonCode", "other", "note", "Court order");
  }

  private static String today() {
    LocalDate day = LocalDate.now(INDIA);
    return "?from=" + day + "&to=" + day;
  }

  private JsonNode data(String path, Login person) {
    Reply reply = call("GET", path, null, person.token());
    assertThat(reply.status()).as("%s %s", path, reply.body()).isEqualTo(200);
    return reply.body().path("data");
  }

  private Map<String, Object> lastView(Login person) {
    return jdbc.queryForMap(
        "select * from health_access_log where actor_account_id = ?"
            + " order by viewed_at desc limit 1",
        person.id());
  }

  private JsonNode write(String route, String action, String path, Object body) {
    return write(route, action, path, body, admin);
  }

  private JsonNode write(String route, String action, String path, Object body, Login person) {
    return write(route, 1, action, send(route.split(" ")[0], path, body, person));
  }

  /** The table of AC-2: this route must work and leave exactly these rows. */
  private JsonNode write(String route, int count, String action, Sent sent) {
    assertThat(sent.reply().status()).as("%s %s", route, sent.reply().body()).isBetween(200, 204);
    assertThat(actions(sent)).as(route).isEqualTo(Collections.nCopies(count, action));
    covered.add(route);
    return sent.reply().body().path("data");
  }

  private List<String> actions(Sent sent) {
    return jdbc.queryForList(
        "select action from staff_audit where request_id = ?", String.class, sent.requestId());
  }

  private Sent send(String method, String path, Object body, Login person, String... headers) {
    String id = UUID.randomUUID().toString();
    List<String> all = new ArrayList<>(List.of(headers));
    all.addAll(List.of("X-Request-Id", id));
    return new Sent(id, call(method, path, body, person.token(), all.toArray(String[]::new)));
  }

  private Sent form(String method, String path, Object coupon) throws Exception {
    return multipart(
        method,
        path,
        "\r\n--cut\r\nContent-Disposition: form-data; name=\"coupon\"; filename=\"coupon.json\""
            + "\r\nContent-Type: application/json\r\n\r\n"
            + json.writeValueAsString(coupon)
            + ("POST".equals(method)
                ? "\r\n--cut\r\nContent-Disposition: form-data; name=\"banner\"; filename=\"b.png\""
                    + "\r\nContent-Type: image/png\r\n\r\n\u0089PNG\r\n\u001a\n"
                : ""));
  }

  private Sent registration(String person) throws Exception {
    StringBuilder parts = new StringBuilder();
    Map.of("number", "KA-123456", "council", "Karnataka", "validUntil", "2099-01-01")
        .forEach(
            (name, value) ->
                parts
                    .append("\r\n--cut\r\nContent-Disposition: form-data; name=\"")
                    .append(name)
                    .append("\"\r\n\r\n")
                    .append(value));
    return multipart(
        "POST",
        person + "/registration",
        parts
            + "\r\n--cut\r\nContent-Disposition: form-data; name=\"proof\"; filename=\"p.pdf\""
            + "\r\nContent-Type: application/pdf\r\n\r\n%PDF-1.4");
  }

  private Sent multipart(String method, String path, String parts) throws Exception {
    String id = UUID.randomUUID().toString();
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .header("Content-Type", "multipart/form-data; boundary=cut")
                    .header("Authorization", "Bearer " + admin.token())
                    .header("X-Request-Id", id)
                    .method(
                        method,
                        HttpRequest.BodyPublishers.ofString(
                            parts.substring(2) + "\r\n--cut--\r\n", StandardCharsets.ISO_8859_1))
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    return new Sent(id, new Reply(response.statusCode(), json.readTree(response.body())));
  }

  private int probe(RequestMappingInfo mapping, RequestMethod method, String pattern, String token)
      throws Exception {
    String path =
        pattern.replace("{page}", "1").replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
    if (method == RequestMethod.GET) {
      return raw(path, token);
    }
    boolean form =
        mapping
            .getConsumesCondition()
            .getConsumableMediaTypes()
            .contains(MediaType.MULTIPART_FORM_DATA);
    return form
        ? call(
                method.name(),
                path,
                null,
                token,
                "Content-Type",
                "multipart/form-data; boundary=cut")
            .status()
        : call(method.name(), path, Map.of(), token).status();
  }

  private UUID openRequest(UUID shop) {
    return jdbc.queryForObject(
        "select id from pharmacy_block_request where pharmacy_id = ? and status = 'open'",
        UUID.class,
        shop);
  }

  private UUID upload(UUID customer) {
    UUID id = UUID.randomUUID();
    String key = store.put(UUID.randomUUID(), id.toString(), new byte[] {1}, "application/pdf");
    jdbc.update(
        "insert into prescription_upload (id, account_id, file_name, content_type, object_key,"
            + " status, created_at) values (?, ?, 'rx.pdf', 'application/pdf', ?, 'pending',"
            + " now())",
        id,
        customer,
        key);
    return id;
  }

  private UUID prescriptionOrder(UUID customer) throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    UUID id = placed(customer, null, shop, "PRESCRIPTION_PENDING", stock(shop, 5), 1, "15");
    jdbc.update(
        "update customer_order_line set requires_prescription = true where order_id = ?", id);
    jdbc.update(
        "update customer_order set prescription_upload_id = ? where id = ?", upload(customer), id);
    return id;
  }

  private UUID medicineRequest(UUID customer) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into medicine_request (id, account_id, name, qty, prescription, timing,"
            + " address_line, phone, status, created_at)"
            + " values (?, ?, 'Crocin', 1, 'unsure', 'asap', 'Home', '+919800011122', 'pending',"
            + " now())",
        id,
        customer);
    return id;
  }

  private UUID supportCase(UUID customer) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into support_case (id, ticket_number, opened_by, subject, category, status,"
            + " created_at) values (?, ?, ?, 'Help', 'Other', 'waiting', now())",
        id,
        ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L),
        customer);
    return id;
  }

  private UUID cashout(Login rider) {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into rider_wallet values (?, 0, now()) on conflict do nothing", rider.id());
    jdbc.update(
        "insert into rider_cashout (id, account_id, amount, status, payout_kind, upi_id,"
            + " created_at) values (?, ?, 500, 'requested', 'upi', ?, now())",
        id,
        rider.id(),
        receiver(rider));
    return id;
  }

  private UUID bankChange(Login rider) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into rider_bank_change (id, account_id, state, new_kind, new_upi_id, phone,"
            + " changed_at) values (?, ?, 'waiting', 'upi', 'new@upi', '+919800000001', now())",
        id,
        rider.id());
    return id;
  }
}
