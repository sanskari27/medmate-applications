package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.identity.IdentityCommits;
import in.medmate.pharmacy.application.identity.PharmacistRegistrations;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.RefreshSession;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** docs/admin-portal/01-access-and-roles.md: who gets in, and who does not any more. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "app.security.bootstrap-token=it-bootstrap-token")
class LaunchAccessIT extends LaunchIT {

  private static final int ROUNDS = 25;
  private static final Duration DAY = Duration.ofHours(24);
  private static final String CHROME =
      "Mozilla/5.0 (Windows NT 10.0; Win64) AppleWebKit/537.36 Chrome/143.0 Safari/537.36";
  private static final Map<String, Object> LEFT = Map.of("reasonCode", "left");
  private static final Map<String, Object> MISUSE =
      Map.of("reasonCode", "misuse", "note", "Exports at night");
  private static final Map<String, Object> WHY = Map.of("reason", "Back from leave");
  private static final AtomicInteger ADDRESS = new AtomicInteger();

  @MockitoBean private SmsSender sms;
  @Autowired private Approvals approvals;
  @Autowired private PharmacistRegistrations registrations;
  @Autowired private IdentityCommits commits;
  @Autowired private RefreshSessionRepository sessions;
  @Autowired private AccountRepository accounts;
  @Autowired private SecretHasher secrets;

  private final Map<String, String> codes = new ConcurrentHashMap<>();
  private final List<UUID> away = new ArrayList<>();

  /** This test alone has these admins, so "the last one" and "the only one" mean them. */
  @BeforeEach
  void onlyTheAdminsOfThisTest() {
    away.addAll(
        jdbc.queryForList(
            "update account set disabled = true where account_type = 'admin' and not disabled"
                + " returning id",
            UUID.class));
    jdbc.update("delete from otp_dispatch where scope_key like 'bootstrap:%'");
    doAnswer(call -> codes.put(call.getArgument(0), call.getArgument(2)))
        .when(sms)
        .send(anyString(), anyString(), anyString());
  }

  @AfterEach
  void bringTheOthersBack() {
    jdbc.update("update account set disabled = true where account_type = 'admin'");
    away.forEach(id -> jdbc.update("update account set disabled = false where id = ?", id));
    jdbc.update(
        "update approval_request set state = 'expired', decided_at = now(), decided_by = null"
            + " where state = 'waiting'");
  }

  // ---- who is there

  @Test
  void thePagesShowEveryPersonOfMedMateWithoutTheFullNumber() throws Exception {
    Login admin = admin();
    String phone = phone();
    JsonNode created = data(post("/staff", person(phone, "support", "sales"), admin));
    String id = created.path("person").path("id").asText();
    assertThat(created.path("person").path("state").asText()).isEqualTo("invited");
    assertThat(created.path("person").path("createdBy").asText()).isEqualTo("Launch");
    assertThat(created.path("person").path("roles").toString())
        .isEqualTo("[\"sales\",\"support\"]");
    assertThat(created.path("emailConfirmed").asBoolean()).isFalse();
    assertThat(created.has("recoveryCodes")).isFalse();
    assertThat(created.toString()).doesNotContain(phone).contains(phone.substring(6));

    // The email has the steps, and neither a code nor a link nor the full number.
    String mail =
        text("select type from send_log where record_id = ? and type = 'staff_welcome'", id);
    assertThat(mail).isEqualTo("staff_welcome");

    assertThat(ids(list("?role=support&size=100", admin))).contains(id);
    assertThat(ids(list("?role=finance&size=100", admin))).doesNotContain(id);
    assertThat(ids(list("?state=invited&size=100", admin))).contains(id);
    // Together with a role, because other tests leave more active people than one page holds.
    assertThat(ids(list("?state=active&role=admin&size=100", admin)))
        .contains(admin.id().toString());
    assertThat(ids(list("?state=active&role=support&size=100", admin))).doesNotContain(id);
    assertThat(ids(list("?role=admin&size=100", admin))).doesNotContain(id);
    assertThat(list("?page=1000", admin).path("rows")).isEmpty();
    for (String wrong : List.of("?state=gone", "?role=boss", "?page=x")) {
      assertThat(get("/staff" + wrong, admin).status()).as(wrong).isEqualTo(400);
    }

    // After the first sign-in the person is active, and the page names the device.
    String token = signIn(phone);
    JsonNode seen = data(get("/staff/" + id, admin));
    assertThat(seen.path("person").path("state").asText()).isEqualTo("active");
    assertThat(seen.path("person").path("lastSignInAt").asText()).isNotBlank();
    assertThat(seen.path("devices")).hasSize(1);
    assertThat(seen.path("devices").get(0).path("name").asText()).isEqualTo("Chrome on Windows");
    assertThat(data(get("/staff/me/email", new Login(null, token))).path("proposed").asText())
        .endsWith("@medmate.example");
    // A session from before this release says that nothing is known.
    refreshToken(UUID.fromString(id));
    JsonNode older = data(get("/staff/" + id, admin)).path("devices").get(1);
    assertThat(older.path("name").isNull()).isTrue();
    assertThat(older.path("signedInAt").isNull()).isTrue();

    // A person finds the own device in the list. No device names an id.
    refreshToken(admin.id());
    JsonNode devices = data(get("/staff/" + admin.id(), admin)).path("devices");
    assertThat(devices).hasSize(2);
    assertThat(devices.findValuesAsText("current")).containsExactlyInAnyOrder("true", "false");
    assertThat(devices.get(0).size()).isEqualTo(3);
    assertThat(data(get("/staff/" + id, admin)).path("devices").findValuesAsText("current"))
        .containsOnly("false");

    // Compliance reads it, and only with a reason the number.
    Login compliance = platformStaff("compliance");
    assertThat(data(get("/staff/" + id, compliance)).path("work").path("cases")).isEmpty();
    assertThat(post("/staff/" + id + "/phone", Map.of(), compliance).status()).isEqualTo(400);
    assertThat(data(post("/staff/" + id + "/phone", WHY, compliance)).path("value").asText())
        .isEqualTo("+91" + phone);
    assertThat(
            number(
                "select count(*) from health_access_log where kind = 'staff.number_view'"
                    + " and record_id = ? and actor_account_id = ?",
                id,
                compliance.id()))
        .isEqualTo(1);
    assertThat(post("/staff/" + id + "/disable", LEFT, compliance).status()).isEqualTo(403);
    assertThat(get("/staff/" + id, platformStaff("support")).status()).isEqualTo(403);
    assertThat(get("/staff/" + login("customer").id(), admin).status()).isEqualTo(404);
    assertThat(get("/staff/nobody", admin).status()).isEqualTo(400);
  }

  @Test
  void aNewPersonNeedsANumberANameAnAddressAndARole() throws Exception { // 01 ACC-2
    Login admin = admin();
    Map<String, Object> whole = person(phone(), "support");
    for (String field : List.of("phone", "displayName", "email", "subtypes")) {
      Map<String, Object> without = new java.util.HashMap<>(whole);
      without.remove(field);
      assertThat(post("/staff", without, admin).status()).as(field).isEqualTo(400);
    }
    ready(post("/staff", whole, admin));
    assertThat(refused(post("/staff", whole, admin))).contains("belongs to a MedMate account");
    // The number of an admin is taken too, and a request for it is refused before anybody waits.
    assertThat(refused(post("/staff", person(national(admin), "support"), admin)))
        .contains("belongs to a MedMate account");
    assertThat(refused(post("/staff/admins", newAdmin(national(admin)), admin)))
        .contains("belongs to a MedMate account");

    // Two requests for one number at the same moment make one account.
    Map<String, Object> twice = person(phone(), "support");
    List<Reply> replies = together(4, () -> post("/staff", twice, admin));
    assertThat(count(replies, 201)).isEqualTo(1);
    assertThat(count(replies, 409)).isEqualTo(3);

    jdbc.update(
        "insert into otp_dispatch (scope_key, window_started, send_count) values (?, now(), 30)"
            + " on conflict (scope_key) do update set send_count = 30, window_started = now()",
        "invite:" + admin.id());
    assertThat(post("/staff", person(phone(), "support"), admin).status()).isEqualTo(429);
  }

  @Test
  void rolesCountFromTheNextRequestAndNeedAReason() throws Exception { // 01 ACC-3
    Login admin = admin();
    Login person = platformStaff("support");
    String path = "/staff/" + person.id();
    assertThat(get("/api/v1/admin/payouts", person).status()).isEqualTo(403);
    Map<String, Object> roles = Map.of("subtypes", List.of("finance"));
    assertThat(call("PATCH", path, roles, admin.token()).status()).isEqualTo(400);
    ready(
        call(
            "PATCH",
            path,
            Map.of("subtypes", List.of("finance"), "reason", "New job", "displayName", "Asha"),
            admin.token()));
    assertThat(get("/api/v1/admin/payouts", person).status()).isEqualTo(200);
    assertThat(
            text(
                "select reason from staff_audit where record_id = ? and action = 'staff.roles'",
                person.id().toString()))
        .isEqualTo("New job");
    assertThat(call("PATCH", path, Map.of("subtypes", List.of()), admin.token()).status())
        .isEqualTo(400);
    assertThat(call("PATCH", path, Map.of("displayName", " "), admin.token()).status())
        .isEqualTo(400);
    assertThat(call("PATCH", "/staff/" + login("rider").id(), Map.of(), admin.token()).status())
        .isEqualTo(404);

    // 01 ACC-12: an admin can be a pharmacist too, and another admin says so.
    Login other = admin();
    Map<String, Object> pharmacist =
        Map.of("subtypes", List.of("pharmacist"), "reason", "Is a pharmacist");
    assertThat(call("PATCH", "/staff/" + admin.id(), pharmacist, admin.token()).status())
        .isEqualTo(400);
    ready(call("PATCH", "/staff/" + other.id(), pharmacist, admin.token()));
    assertThat(
            call(
                    "PATCH",
                    "/staff/" + other.id(),
                    Map.of("subtypes", List.of("finance"), "reason", "No"),
                    admin.token())
                .status())
        .isEqualTo(400);
    ready(
        call(
            "PATCH",
            "/staff/" + other.id(),
            Map.of("subtypes", List.of(), "reason", "Not any more"),
            admin.token()));
  }

  // ---- the end of an access

  @Test
  void aDisabledPersonIsOutAtTheNextRequestAndStaysOutAfterEnable() throws Exception { // ACC-4, 5
    Login admin = admin();
    String phone = phone();
    JsonNode session = null;
    data(post("/staff", person(phone, "support"), admin));
    session = session(phone);
    Login person =
        new Login(
            UUID.fromString(session.path("account").path("id").asText()),
            session.path("accessToken").asText());
    String refresh = session.path("refreshToken").asText();
    // 01 AC-7: three cases, and one sheet that only its owner can open.
    List<UUID> cases = List.of(supportCase(), supportCase(), supportCase());
    for (UUID one : cases) {
      ready(post("/api/v1/support/cases/" + one + "/claim", null, person));
    }
    UUID sheet = sheet(person.id(), "Opening stock");
    sheet(admin.id(), "Opening stock");
    UUID long_ = sheet(person.id(), "x".repeat(80));
    sheet(admin.id(), "x".repeat(80));
    UUID free = sheet(person.id(), "Only one");

    String path = "/staff/" + person.id();
    JsonNode work = data(get(path, admin)).path("work");
    assertThat(work.path("cases")).hasSize(3);
    assertThat(work.path("sheets")).hasSize(3);
    assertThat(post(path + "/disable", Map.of(), admin).status()).isEqualTo(400);
    assertThat(post(path + "/disable", Map.of("reasonCode", "other"), admin).status())
        .isEqualTo(400);
    assertThat(post(path + "/enable", WHY, admin).status()).isEqualTo(409);
    JsonNode after = data(post(path + "/disable", LEFT, admin));
    assertThat(after.path("person").path("state").asText()).isEqualTo("disabled");
    assertThat(after.path("devices")).isEmpty();
    assertThat(after.path("work").path("cases")).isEmpty();
    for (UUID one : cases) {
      assertThat(text("select status from support_case where id = ?", one)).isEqualTo("waiting");
      assertThat(
              number("select count(*) from support_case where id = ? and assignee_id is null", one))
          .isEqualTo(1);
    }
    assertThat(
            jdbc.queryForList(
                "select distinct owner_account_id from prep_list where id in (?, ?, ?)",
                UUID.class,
                sheet,
                long_,
                free))
        .containsExactly(admin.id());
    assertThat(text("select name from prep_list where id = ?", free)).isEqualTo("Only one");
    assertThat(text("select name from prep_list where id = ?", sheet))
        .startsWith("Opening stock (");

    assertOut(person, refresh, phone);
    assertThat(refused(post(path + "/disable", LEFT, admin))).contains("disabled already");
    assertThat(post(path + "/enable", Map.of(), admin).status()).isEqualTo(400);
    ready(post(path + "/enable", WHY, admin));
    // Nothing from before works again. A new code does.
    assertThat(get("/session", person).status()).isEqualTo(401);
    assertThat(refresh(refresh).status()).isEqualTo(401);
    assertThat(get("/session", new Login(null, signIn(phone))).status()).isEqualTo(200);
    assertThat(post("/staff/" + UUID.randomUUID() + "/disable", LEFT, admin).status())
        .isEqualTo(404);
    assertThat(post("/staff/" + login("rider").id() + "/enable", WHY, admin).status())
        .isEqualTo(404);
  }

  /** People who are signed in when this release starts have a token without the new number. */
  @Test
  void aSessionFromBeforeTheReleaseGoesOn() throws Exception {
    Login admin = admin();
    assertThat(get("/session", admin).status()).isEqualTo(200);
    Login customer = login("customer");
    String old = refreshToken(customer.id());
    JsonNode next = data(refresh(old));
    assertThat(next.path("account").path("id").asText()).isEqualTo(customer.id().toString());
    assertThat(refresh(next.path("refreshToken").asText()).status()).isEqualTo(200);
  }

  @Test
  void endingAllSessionsSignsOutEveryDevice() throws Exception { // 01 ACC-8
    Login admin = admin();
    Login person = platformStaff("support");
    String other = refreshToken(person.id());
    String path = "/staff/" + person.id() + "/sessions/end";
    assertThat(post(path, Map.of(), admin).status()).isEqualTo(400);
    ready(post(path, Map.of("reason", "Lost phone"), admin));
    assertThat(get("/session", person).status()).isEqualTo(401);
    assertThat(refresh(other).status()).isEqualTo(401);
    // The account is still active, and an admin can do it for the own account.
    assertThat(text("select disabled::text from account where id = ?", person.id()))
        .isEqualTo("false");
    ready(post("/staff/" + admin.id() + "/sessions/end", WHY, admin));
    assertThat(get("/session", admin).status()).isEqualTo(401);
  }

  @Test
  void signOutEndsTheDeviceAlsoWithAReplacedToken() throws Exception { // 01, browser sign-out
    Login person = platformStaff("support");
    String first = refreshToken(person.id());
    String second = data(refresh(first)).path("refreshToken").asText();
    assertThat(signOut(first).status()).isEqualTo(200);
    assertThat(refresh(second).status()).isEqualTo(401);
    assertThat(signOut(second).status()).isEqualTo(401);
  }

  // ---- admins

  @Test
  void twoAdminsMustAgreeToRemoveOne() throws Exception { // 01 AC-5
    Login one = admin();
    Login two = admin();
    String path = "/staff/" + two.id();
    assertThat(post(path + "/disable", LEFT, one).status()).isEqualTo(400);
    JsonNode receipt = data(post(path + "/removal-request", MISUSE, one));
    String request = receipt.path("id").asText();
    assertThat(get("/session", two).status()).isEqualTo(200);
    assertThat(data(get(path, one)).path("removalId").asText()).isEqualTo(request);
    JsonNode sheet = data(get("/api/v1/admin/approvals/" + request, two)).path("sheet");
    assertThat(sheet.toString()).contains("Misuse").doesNotContain(national(two));
    // The asker cannot approve it. The person concerned can agree to leave.
    assertThat(approve(request, one).status()).isEqualTo(403);
    ready(approve(request, two));
    assertThat(get("/session", two).status()).isEqualTo(401);
    assertThat(
            text(
                "select reason_code from staff_audit where record_id = ? and action ="
                    + " 'admin.disable'",
                two.id().toString()))
        .isEqualTo("misuse");
    assertThat(mails("admin_changed", two)).isEqualTo(1);
    assertThat(refused(post(path + "/removal-request", LEFT, one))).contains("disabled already");
    assertThat(post("/staff/" + UUID.randomUUID() + "/removal-request", LEFT, one).status())
        .isEqualTo(404);

    // The alert goes only to people who can still act, so the one who left gets an own message.
    assertThat(
            text(
                "select email from send_log where type = 'admin_removed' and record_id = ?",
                two.id().toString()))
        .isEqualTo("admin-" + two.id() + "@medmate.example");
  }

  /** A disabled admin would be a second voice in reserve, so this needs two people like ACC-6. */
  @Test
  void enablingAnAdminNeedsASecondOne() throws Exception { // 01 ACC-5, rule 5
    Login one = admin();
    Login two = admin();
    Login gone = admin();
    String phone = national(gone);
    String old = refreshToken(gone.id());
    jdbc.update("update account set disabled = true where id = ?", gone.id());
    String path = "/staff/" + gone.id();
    Reply alone = post(path + "/enable", WHY, one);
    assertThat(alone.status()).isEqualTo(400);
    assertThat(alone.body().path("message").asText()).contains("Another admin must agree");
    assertThat(post(path + "/enable-request", Map.of(), one).status()).isEqualTo(400);
    assertThat(refused(post("/staff/" + two.id() + "/enable-request", WHY, one)))
        .contains("not disabled");
    assertThat(
            post("/staff/" + platformStaff("support").id() + "/enable-request", WHY, one).status())
        .isEqualTo(404);

    // One admin stops the other and wants the removed one as the third voice.
    ready(post("/staff/" + two.id() + "/suspend", MISUSE, one));
    JsonNode receipt = data(post(path + "/enable-request", WHY, one));
    String request = receipt.path("id").asText();
    assertThat(receipt.path("runsAt").isNull()).isTrue();
    assertThat(approve(request, one).status()).isEqualTo(403);
    approvals.tick();
    assertThat(send(phone).status()).isEqualTo(200);
    assertThat(codes).doesNotContainKey("+91" + phone);
    assertThat(data(get(path, one)).path("person").path("state").asText()).isEqualTo("disabled");
    assertThat(data(get(path, one)).path("enableId").asText()).isEqualTo(request);
    assertThat(refused(post(path + "/enable-request", WHY, one))).contains("already waits");

    hoursLater(two, 24);
    Login back = new Login(two.id(), signIn(national(two)));
    JsonNode sheet = data(get("/api/v1/admin/approvals/" + request, back)).path("sheet");
    assertThat(sheet.toString()).contains("Compare the number").doesNotContain(phone);
    ready(approve(request, back));
    assertThat(data(get(path, one)).path("person").path("state").asText()).isEqualTo("active");
    assertThat(data(get(path, one)).path("enableId").isNull()).isTrue();
    // Nothing from before works again. A new code does.
    assertThat(get("/session", gone).status()).isEqualTo(401);
    assertThat(refresh(old).status()).isEqualTo(401);
    assertThat(get("/session", new Login(null, signIn(phone))).status()).isEqualTo(200);
    assertThat(mails("admin_changed", gone)).isEqualTo(3);
    assertThat(
            text(
                "select reason from staff_audit where approval_id = ?::uuid and action ="
                    + " 'approval.request'",
                request))
        .isEqualTo("Back from leave");
  }

  @Test
  void theOnlyAdminWaitsADayToEnableAnother() throws Exception { // 01 ACC-5, One admin only
    Login only = admin();
    Login gone = admin();
    jdbc.update("update account set disabled = true where id = ?", gone.id());
    JsonNode receipt = data(post("/staff/" + gone.id() + "/enable-request", WHY, only));
    assertThat(receipt.path("runsAt").asText()).isNotBlank();
    approvals.tick();
    assertThat(stateOf(gone)).isEqualTo("disabled");
    dayLater(receipt.path("id").asText());
    approvals.tick();
    assertThat(stateOf(gone)).isEqualTo("active");
    assertThat(
            text(
                "select mark from staff_audit where action = 'admin.enable' and record_id = ?",
                gone.id().toString()))
        .contains("single_admin");
  }

  // ---- an admin who never signed in

  /** The number can be wrong, and then nobody would ever come to approve something. */
  @Test
  void anAdminWhoNeverSignedInDoesNotCount() throws Exception { // 01, One admin only
    Login only = admin();
    UUID invited = invited();
    JsonNode receipt = data(post("/staff/admins", newAdmin(phone()), only));
    assertThat(receipt.path("runsAt").asText()).isNotBlank();
    // The job removes too, and there is no signed-in person then.
    String removal =
        data(post("/staff/" + invited + "/removal-request", LEFT, only)).path("id").asText();
    dayLater(removal);
    approvals.tick();
    assertThat(text("select state from approval_request where id = ?::uuid", removal))
        .isEqualTo("approved");
    assertThat(text("select disabled::text from account where id = ?", invited)).isEqualTo("true");
  }

  @Test
  void oneAdminWithdrawsAnAdminWhoNeverSignedIn() throws Exception { // 01 ACC-7
    Login one = admin();
    Login two = admin();
    UUID wrong = invited();
    String path = "/staff/" + wrong;
    assertThat(post(path + "/disable", Map.of(), one).status()).isEqualTo(400);
    ready(post(path + "/disable", LEFT, one));
    assertThat(data(get(path, one)).path("person").path("state").asText()).isEqualTo("disabled");
    assertThat(
            number(
                "select count(*) from staff_audit where action = 'admin.disable' and record_id = ?"
                    + " and actor_account_id = ? and reason_code = 'left'",
                wrong.toString(),
                one.id()))
        .isEqualTo(1);
    assertThat(mails("admin_changed", new Login(wrong, null))).isEqualTo(2);
    // The account never had a confirmed address.
    assertThat(mails("admin_removed", new Login(wrong, null))).isZero();
    // It comes back only with a second person.
    assertThat(post(path + "/enable", WHY, one).status()).isEqualTo(400);

    // Somebody who has signed in is an admin like the others, also a moment ago.
    UUID used = invited();
    Account account = accounts.findById(used).orElseThrow();
    Reply late =
        meanwhile(
            () -> commits.issue(account, null, Instant.now(), null),
            () -> post("/staff/" + used + "/disable", LEFT, two));
    assertThat(late.status()).isEqualTo(400);
    assertThat(stateOf(new Login(used, null))).isEqualTo("active");
  }

  /** From the first sign-in on there are two admins, so the wait of one alone is over. */
  @Test
  void theFirstSignInOfASecondAdminStopsTheAutomaticRun() throws Exception { // 01, One admin only
    Login only = admin();
    UUID invited = invited();
    String phone = phone();
    JsonNode receipt = data(post("/staff/admins", newAdmin(phone), only));
    String request = receipt.path("id").asText();
    assertThat(receipt.path("runsAt").asText()).isNotBlank();
    Login second = new Login(invited, signIn(national(new Login(invited, null))));
    // Only now: the real job runs beside this test.
    dayLater(request);
    approvals.tick();
    assertThat(accountsWith(phone)).isZero();
    JsonNode waiting = data(get("/api/v1/admin/approvals/" + request, second)).path("request");
    assertThat(waiting.path("state").asText()).isEqualTo("waiting");
    assertThat(waiting.path("runsAt").isNull()).isTrue();
    assertThat(approve(request, only).status()).isEqualTo(403);
    ready(approve(request, second));
    assertThat(accountsWith(phone)).isEqualTo(1);
  }

  /** The job must not decide on what was true a moment before the first sign-in. */
  @Test
  void aFirstSignInBesideTheJobComesFirst() throws Exception { // fix round 2, n2
    Login only = admin();
    UUID invited = invited();
    Account account = accounts.findById(invited).orElseThrow();
    String removal =
        data(post("/staff/" + invited + "/removal-request", LEFT, only)).path("id").asText();
    meanwhile(
        () -> {
          commits.issue(account, null, Instant.now(), null);
          // In a transaction of its own, so that the job waits only for the admins.
          CompletableFuture.runAsync(() -> dayLater(removal)).join();
        },
        () -> {
          approvals.tick();
          return null;
        });
    assertThat(stateOf(new Login(invited, null))).isEqualTo("active");
    assertThat(text("select state from approval_request where id = ?::uuid", removal))
        .isEqualTo("waiting");
  }

  @Test
  void theLastActiveAdminStays() throws Exception { // 01 AC-6
    Login only = admin();
    assertThat(refused(post("/staff/" + only.id() + "/removal-request", LEFT, only)))
        .contains("last active admin");
    // Somebody who never signed in, and a suspended admin, do not count.
    Login invited = admin();
    jdbc.update("update account set invited = true where id = ?", invited.id());
    Login suspended = admin();
    ready(post("/staff/" + suspended.id() + "/suspend", MISUSE, only));
    assertThat(refused(post("/staff/" + only.id() + "/removal-request", LEFT, only)))
        .contains("last active admin");
    jdbc.update("update account set invited = false where id = ?", invited.id());
    assertThat(post("/staff/" + only.id() + "/removal-request", LEFT, only).status())
        .isEqualTo(400);
  }

  /** The rule is checked when the request runs, not only when it was made. */
  @Test
  void aRemovalThatBecameTheLastAdminIsRefused() throws Exception { // 01 AC-6
    Login one = admin();
    Login two = admin();
    Login three = admin();
    String request =
        data(post("/staff/" + two.id() + "/removal-request", LEFT, one)).path("id").asText();
    jdbc.update("update account set disabled = true where id in (?, ?)", one.id(), three.id());
    assertThat(refused(approve(request, two))).contains("last active admin");
    assertThat(get("/session", two).status()).isEqualTo(200);
    assertThat(text("select state from approval_request where id = ?::uuid", request))
        .isEqualTo("failed");
  }

  /** An admin agrees to what the request says. Somebody else was faster here. */
  @Test
  void aRequestAboutAnAdminFailsWhenThePersonChanged() throws Exception {
    Login one = admin();
    Login two = admin();
    Login gone = admin();
    String path = "/staff/" + gone.id();
    String changed = "This changed. Prepare it again.";
    String removal = data(post(path + "/removal-request", LEFT, one)).path("id").asText();
    jdbc.update("update account set disabled = true where id = ?", gone.id());
    assertThat(refused(approve(removal, two))).isEqualTo(changed);

    String back = data(post(path + "/enable-request", WHY, one)).path("id").asText();
    jdbc.update("update account set disabled = false where id = ?", gone.id());
    assertThat(refused(approve(back, two))).isEqualTo(changed);
  }

  @Test
  void aSecondAdminOfTheOnlyAdminComesAfterADay() throws Exception { // 01 AC-9
    Login only = admin();
    String phone = phone();
    JsonNode receipt = data(post("/staff/admins", newAdmin(phone), only));
    String request = receipt.path("id").asText();
    assertThat(receipt.path("runsAt").asText()).isNotBlank();
    JsonNode detail = data(get("/api/v1/admin/approvals/" + request, only));
    assertThat(detail.toString()).doesNotContain(phone).contains(phone.substring(6));
    String asked = "/staff/requests/" + request + "/phone";
    assertThat(post(asked, Map.of(), only).status()).isEqualTo(400);
    assertThat(data(post(asked, WHY, only)).path("value").asText()).isEqualTo("+91" + phone);
    assertThat(post("/staff/requests/" + UUID.randomUUID() + "/phone", WHY, only).status())
        .isEqualTo(404);
    approvals.tick();
    assertThat(accountsWith(phone)).isZero();
    jdbc.update(
        "update approval_request set asked_at = now() - interval '24 hours' where id = ?::uuid",
        request);
    approvals.tick();
    assertThat(accountsWith(phone)).isEqualTo(1);
    assertThat(
            text(
                "select mark from staff_audit where action = 'admin.create' and approval_id ="
                    + " ?::uuid",
                request))
        .contains("single_admin");
    assertThat(get("/session", new Login(null, signIn(phone))).status()).isEqualTo(200);
  }

  @Test
  void aNewAdminNeedsASecondOneAndTheNumberCanBeTakenMeanwhile() throws Exception { // ACC-6
    Login one = admin();
    Login two = admin();
    String phone = phone();
    String request = data(post("/staff/admins", newAdmin(phone), one)).path("id").asText();
    ready(approve(request, two));
    assertThat(accountsWith(phone)).isEqualTo(1);

    String taken = phone();
    String late = data(post("/staff/admins", newAdmin(taken), one)).path("id").asText();
    ready(post("/staff", person(taken, "support"), one));
    assertThat(approve(late, two).status()).isEqualTo(409);
    // Staff and admins cannot share a number, also when both arrive in the same moment.
    assertThat(accountsWith(taken)).isEqualTo(1);
  }

  /** An admin could add a second account on another phone, ask with it and approve. */
  @Test
  void theOnlyAdminWaitsWithTheRequestOfANewAccount() throws Exception { // fix round 2, ruling R
    Login only = admin();
    // Somebody who never signed in is nobody who could decide.
    invited();
    String phone = phone();
    data(post("/staff", person(phone, "finance"), only));
    String request = payoutRequest(new Login(null, signIn(phone)));
    JsonNode held = held(request, only);
    assertThat(Instant.parse(held.path("until").asText()))
        .isBetween(Instant.now().plus(Duration.ofHours(23)), Instant.now().plus(DAY));
    assertThat(held.path("why").asText()).contains("No other admin can decide this request");
    assertThat(refused(approve(request, only))).contains("No other admin can decide");
    assertThat(text("select state from approval_request where id = ?::uuid", request))
        .isEqualTo("waiting");
    // With a second admin, that one decides, and only a week makes the first one free.
    Login second = admin();
    assertThat(held(request, only).path("why").asText())
        .contains("For 7 days another admin decides its requests: Launch.");
    assertThat(refused(approve(request, only))).contains("For 7 days another admin");
    assertThat(held(request, second).isNull()).isTrue();
    ready(approve(request, second));
    assertThat(held(request, only).isNull()).isTrue();
  }

  /** Add an account, wait a day, suspend the other admin, approve. */
  @Test
  void aSuspensionOpensNoWayAroundTheOtherAdmin() throws Exception { // fix round 2, ruling R
    Login one = admin();
    Login two = admin();
    Login helper = platformStaff("finance");
    gaveAccess(one, helper, "staff.create", 25);
    String request = payoutRequest(helper);
    assertThat(refused(approve(request, one))).contains("its requests: Launch.");
    ready(post("/staff/" + two.id() + "/suspend", MISUSE, one));
    assertThat(refused(approve(request, one)))
        .contains("Launch is suspended now and can decide after ");
    // The page looks again when the suspension ends, and not only after the week.
    assertThat(Instant.parse(held(request, one).path("until").asText()))
        .isEqualTo(accounts.findById(two.id()).orElseThrow().getSuspendedUntil());
    // Without the suspension the other one decides as before.
    hoursLater(two, 24);
    assertThat(refused(approve(request, one))).contains("its requests: Launch.");
    Login back = new Login(two.id(), signIn(national(two)));
    ready(approve(request, back));
  }

  /** Two owners set up the staff together: one adds the account, the other one gives it a role. */
  @Test
  void whenEveryAdminIsHeldBackThePageSaysTheWayOut() throws Exception { // fix round 3, n5
    Login anna = admin();
    Login bela = admin();
    jdbc.update("update account set display_name = 'Anna' where id = ?", anna.id());
    jdbc.update("update account set display_name = 'Bela' where id = ?", bela.id());
    Login helper = platformStaff("finance");
    gaveAccess(anna, helper, "staff.create", 30);
    gaveAccess(bela, helper, "staff.roles", 6 * 24);
    String request = payoutRequest(helper);
    String nobody = "nobody can decide this request now. Reject it and ask for the same thing";
    assertThat(refused(approve(request, anna)))
        .contains(nobody)
        .contains("Then another admin can approve it: Bela.");
    assertThat(refused(approve(request, bela))).contains(nobody).contains("approve it: Anna.");
    // Bela is free first, and then the page names Bela again.
    assertThat(Instant.parse(held(request, anna).path("until").asText()))
        .isBefore(Instant.now().plus(DAY));

    // A third admin who can decide is the only one who is named.
    Login third = admin();
    jdbc.update("update account set display_name = 'Chitra' where id = ?", third.id());
    assertThat(refused(approve(request, anna)))
        .contains("For 7 days another admin decides its requests: Chitra.")
        .doesNotContain("Bela");
    retire(third);

    // The way out works.
    ready(post("/api/v1/admin/approvals/" + request + "/reject", WHY, anna));
    String payment = text("select target_id from approval_request where id = ?::uuid", request);
    String own =
        data(post("/api/v1/admin/payouts/payments/" + payment + "/approval", WHY, anna))
            .path("id")
            .asText();
    ready(approve(own, bela));
  }

  @Test
  void theWeekCountsFromEachWayToGiveAccess() throws Exception { // fix round 2, ruling R
    Login one = admin();
    Login two = admin();
    jdbc.update("update account set display_name = null where id = ?", two.id());
    for (String action : List.of("staff.create", "staff.enable", "staff.roles")) {
      Login helper = platformStaff("finance");
      gaveAccess(one, helper, action, 6 * 24 + 23);
      String request = payoutRequest(helper);
      assertThat(refused(approve(request, one))).as(action).contains("an admin without a name");
      ready(approve(request, two));
    }
    // Suspended for longer than the rest of the week: then the week is over first.
    Login late = platformStaff("finance");
    gaveAccess(one, late, "staff.roles", 6 * 24 + 23);
    String request = payoutRequest(late);
    ready(post("/staff/" + two.id() + "/suspend", MISUSE, one));
    assertThat(Instant.parse(held(request, one).path("until").asText()))
        .isBefore(Instant.now().plus(Duration.ofHours(2)));

    Login older = platformStaff("finance");
    gaveAccess(one, older, "staff.create", 7 * 24 + 1);
    ready(approve(payoutRequest(older), one));

    // An admin who asks is no other admin who could decide, so nobody waits a week for nobody.
    Login alone = admin();
    retire(one, two);
    Login asks = admin();
    gaveAccess(alone, asks, "staff.roles", 25);
    ready(approve(payoutRequest(asks), alone));
  }

  /** One admin alone lets staff in, so the others must hear of it. */
  @Test
  void everyAdminHearsWhoLetsSomebodyIn() throws Exception { // fix round 2, ruling R
    Login one = admin();
    admin();
    jdbc.update("update account set display_name = 'Asha' where id = ?", one.id());
    JsonNode created = data(post("/staff", person(phone(), "support", "sales"), one));
    Login person = new Login(UUID.fromString(created.path("person").path("id").asText()), null);
    assertThat(mails("staff_access", person)).isEqualTo(2);
    String path = "/staff/" + person.id();
    String name = created.path("person").path("displayName").asText();
    // Fewer roles and a new name give nobody anything.
    ready(
        call("PATCH", path, Map.of("subtypes", List.of("support"), "reason", "Less"), one.token()));
    ready(call("PATCH", path, Map.of("displayName", name), one.token()));
    assertThat(mails("staff_access", person)).isEqualTo(2);
    ready(
        call(
            "PATCH",
            path,
            Map.of("subtypes", List.of("support", "finance"), "reason", "More"),
            one.token()));
    assertThat(mails("staff_access", person)).isEqualTo(4);
    ready(post(path + "/disable", LEFT, one));
    ready(post(path + "/enable", WHY, one));
    assertThat(mails("staff_access", person)).isEqualTo(6);
  }

  /** The check at the door is not enough: the access can end while the request is on its way. */
  @Test
  void anAdminWhoWasStoppedMeanwhileDecidesNothing() throws Exception { // rule 5
    Login one = admin();
    Login two = admin();
    Login three = admin();
    Login four = admin();
    ready(post("/staff/" + four.id() + "/suspend", MISUSE, three));
    String request = data(post("/staff/admins", newAdmin(phone()), one)).path("id").asText();
    Reply late = meanwhile(() -> stop(two), () -> approve(request, two));
    assertThat(late.status()).isEqualTo(401);
    assertThat(text("select state from approval_request where id = ?::uuid", request))
        .isEqualTo("waiting");
    Reply asked =
        meanwhile(
            () -> stop(one), () -> post("/staff/" + three.id() + "/removal-request", MISUSE, one));
    assertThat(asked.status()).isEqualTo(401);
    jdbc.update("update account set disabled = true where id = ?", two.id());
    Reply enabled =
        meanwhile(
            () -> stop(three), () -> post("/staff/" + two.id() + "/enable-request", WHY, three));
    assertThat(enabled.status()).isEqualTo(401);
    jdbc.update("update account set suspended_until = null where id = ?", three.id());
    Reply lifted =
        meanwhile(
            () -> stop(three), () -> post("/staff/" + four.id() + "/suspend/lift", WHY, three));
    assertThat(lifted.status()).isEqualTo(401);
  }

  /** Like the suspension by somebody else, with the same lock. */
  private void stop(Login person) {
    accounts.lockAdmins();
    jdbc.update(
        "update account set suspended_until = now() + interval '1 day' where id = ?", person.id());
  }

  // ---- urgent removal

  /** Taking it back gives nobody more power, so the admin who suspended can do it alone. */
  @Test
  void onlyTheAdminWhoSuspendedEndsItEarly() throws Exception { // rule 5, fix round 1, I5
    Login one = admin();
    Login two = admin();
    Login three = admin();
    String path = "/staff/" + two.id() + "/suspend";
    assertThat(refused(post(path + "/lift", WHY, one))).contains("not suspended");
    ready(post(path, MISUSE, one));
    assertThat(post(path + "/lift", Map.of(), one).status()).isEqualTo(400);
    assertThat(post(path + "/lift", WHY, three).status()).isEqualTo(403);
    assertThat(post(path + "/lift", WHY, two).status()).isEqualTo(401);
    JsonNode person = data(post(path + "/lift", WHY, one));
    assertThat(person.path("person").path("state").asText()).isEqualTo("active");
    assertThat(person.path("suspension").isNull()).isTrue();
    // Sessions from before stay ended.
    assertThat(get("/session", two).status()).isEqualTo(401);
    assertThat(get("/session", new Login(null, signIn(national(two)))).status()).isEqualTo(200);
    assertThat(mails("admin_suspension_lifted", two)).isEqualTo(3);
    assertThat(
            text(
                "select reason from staff_audit where record_id = ? and action ="
                    + " 'admin.suspend_lift'",
                two.id().toString()))
        .isEqualTo("Back from leave");
    // The 7 days go on, and a confirmation that comes too late does nothing.
    assertThat(refused(post(path, MISUSE, one))).contains("less than 7 days ago");
    assertThat(refused(post(path + "/confirm", null, three))).contains("not suspended");
  }

  @Test
  void aSuspensionEndsAfterADayWithoutASecondVoice() throws Exception { // 01 AC-10
    Login one = admin();
    Login two = admin();
    String phone = national(two);
    String refresh = refreshToken(two.id());
    String path = "/staff/" + two.id();
    assertThat(post(path + "/suspend", Map.of(), one).status()).isEqualTo(400);
    assertThat(post("/staff/" + one.id() + "/suspend", MISUSE, one).status()).isEqualTo(400);
    assertThat(post("/staff/" + platformStaff("support").id() + "/suspend", MISUSE, one).status())
        .isEqualTo(404);
    JsonNode person = data(post(path + "/suspend", MISUSE, one));
    assertThat(person.path("person").path("state").asText()).isEqualTo("suspended");
    assertThat(person.path("suspension").path("byId").asText()).isEqualTo(one.id().toString());
    assertThat(person.path("suspension").path("reason").asText()).contains("Misuse");
    // Both admins hear of it, the suspended one too.
    assertThat(mails("admin_suspended", two)).isEqualTo(2);
    assertOut(two, refresh, phone);
    assertThat(refused(post(path + "/suspend", MISUSE, one))).contains("no access already");
    assertThat(post(path + "/suspend/confirm", null, one).status()).isEqualTo(403);

    // Two admins are there, so the exception for a single admin does not start.
    JsonNode receipt = data(post("/staff/admins", newAdmin(phone()), one));
    assertThat(receipt.path("runsAt").isNull()).isTrue();

    hoursLater(two, 24);
    assertThat(get("/session", two).status()).isEqualTo(401);
    assertThat(refresh(refresh).status()).isEqualTo(401);
    assertThat(get("/session", new Login(null, signIn(phone))).status()).isEqualTo(200);
    assertThat(refused(post(path + "/suspend/confirm", null, one))).contains("not suspended");

    // The same admin cannot do it again within a week. Another one can, and so can this one later.
    assertThat(refused(post(path + "/suspend", MISUSE, one))).contains("less than 7 days ago");
    // fix round 2, web N3 and N4: the page knows it before somebody presses the button.
    JsonNode page = data(get(path, one));
    assertThat(Instant.parse(page.path("suspendAgainAt").asText()))
        .isBetween(
            Instant.now().plus(DAY.multipliedBy(5)), Instant.now().plus(DAY.multipliedBy(7)));
    assertThat(Instant.parse(page.path("suspendUntil").asText()))
        .isBetween(Instant.now().plus(Duration.ofHours(23)), Instant.now().plus(DAY));
    assertThat(data(get(path, admin())).path("suspendAgainAt").isNull()).isTrue();
    jdbc.update(
        "update admin_suspension set suspended_at = suspended_at - interval '6 days 1 hour'"
            + " where account_id = ?",
        two.id());
    ready(post(path + "/suspend", MISUSE, one));
  }

  @Test
  void aThirdAdminMakesTheSuspensionFinal() throws Exception { // 01, urgent removal
    Login one = admin();
    Login two = admin();
    Login three = admin();
    String path = "/staff/" + two.id();
    ready(post(path + "/suspend", MISUSE, one));
    // The suspended person can neither confirm nor strike back.
    assertThat(post("/staff/" + one.id() + "/suspend", MISUSE, two).status()).isEqualTo(401);
    JsonNode person = data(post(path + "/suspend/confirm", null, three));
    assertThat(person.path("person").path("state").asText()).isEqualTo("disabled");
    assertThat(mails("admin_removed", two)).isEqualTo(1);
    assertThat(
            text(
                "select mark from staff_audit where record_id = ? and action = 'admin.disable'",
                two.id().toString()))
        .contains("urgent");
    hoursLater(two, 48);
    assertThat(send(national(two)).status()).isEqualTo(200);
    assertThat(codes).doesNotContainKey("+91" + national(two));
  }

  // ---- the person who controls the server

  @Test
  void theBootstrapRouteOpensOnlyWhileNoAdminCanSignIn() throws Exception { // 01 AC-11
    Login only = admin();
    String phone = national(only);
    String refresh = refreshToken(only.id());
    assertThat(refused(bootstrap(phone(), null))).contains("this route is closed");
    assertThat(bootstrapWith("Bearer wrong", phone, null).status()).isEqualTo(401);
    assertThat(bootstrapWith(null, phone, null).status()).isEqualTo(401);

    jdbc.update("update account set disabled = true where id = ?", only.id());
    assertThat(bootstrap("12", null).status()).isEqualTo(400);
    assertThat(bootstrap(phone, "open").status()).isEqualTo(400);
    // The number of a member of staff would mix two kinds of account.
    assertThat(refused(bootstrap(national(platformStaff("support")), null)))
        .contains("staff account");
    JsonNode result = data(bootstrap(phone, "enable"));
    assertThat(result.path("result").asText()).isEqualTo("enabled");
    assertThat(result.path("created").asBoolean()).isFalse();
    assertThat(refresh(refresh).status()).isEqualTo(401);
    assertThat(
            number(
                "select count(*) from staff_audit where record_id = ? and action = 'staff.enable'"
                    + " and actor_account_id is null",
                only.id().toString()))
        .isEqualTo(1);
    assertThat(mails("admin_changed", only)).isEqualTo(1);
    Login back = new Login(only.id(), signIn(phone));
    assertThat(get("/session", back).status()).isEqualTo(200);
    assertThat(refused(bootstrap(phone, null))).contains("this route is closed");

    // A wrong number at the first try must not close the route for the owner.
    jdbc.update("delete from otp_dispatch where scope_key like 'bootstrap:%'");
    jdbc.update("update account set disabled = true where id = ?", only.id());
    String typo = phone();
    assertThat(data(bootstrap(typo, null)).path("result").asText()).isEqualTo("created");
    assertThat(data(bootstrap(typo, null)).path("result").asText()).isEqualTo("unchanged");
    String right = phone();
    assertThat(data(bootstrap(right, null)).path("created").asBoolean()).isTrue();
    signIn(right);
    assertThat(refused(bootstrap(phone(), null))).contains("this route is closed");
  }

  @Test
  void theServerPersonIsTheSecondVoiceOfTwoAdmins() throws Exception { // 01, urgent removal
    Login one = admin();
    Login two = admin();
    assertThat(bootstrap(phone(), "confirm_suspension").status()).isEqualTo(404);
    assertThat(refused(bootstrap(national(two), "confirm_suspension"))).contains("not suspended");
    ready(post("/staff/" + two.id() + "/suspend", MISUSE, one));
    jdbc.update("update account set disabled = true where id = ?", one.id());
    assertThat(refused(bootstrap(national(two), "confirm_suspension")))
        .contains("last active admin");
    jdbc.update("update account set disabled = false where id = ?", one.id());
    assertThat(data(bootstrap(national(two), "confirm_suspension")).path("result").asText())
        .isEqualTo("removed");
    assertThat(text("select disabled::text from account where id = ?", two.id())).isEqualTo("true");
  }

  @Test
  void triesOfTheBootstrapRouteAreLimited() {
    for (int at = 0; at < 10; at++) {
      assertThat(bootstrapWith("Bearer wrong", phone(), null).status()).isEqualTo(401);
    }
    // The right token does not help either, so nobody can go on guessing.
    assertThat(bootstrap(phone(), null).status()).isEqualTo(429);
  }

  // ---- recovery codes

  @Test
  void aRecoveryCodeWorksOnceAndEveryAdminHearsOfIt(CapturedOutput log) throws Exception { // AC-12
    Login admin = admin();
    Login other = admin();
    assertThat(data(get("/staff/me/recovery-codes", admin)).path("left").asInt()).isZero();
    JsonNode fresh = data(post("/staff/me/recovery-codes", null, admin)).path("codes");
    assertThat(fresh).hasSize(10);
    assertThat(data(get("/staff/me/recovery-codes", admin)).path("left").asInt()).isEqualTo(10);
    // Nobody makes a way in quietly: every admin gets an email.
    assertThat(mails("recovery_codes_created", admin)).isEqualTo(2);
    assertThat(data(get("/staff/" + admin.id(), other)).path("recoveryCodes").asInt())
        .isEqualTo(10);
    String code = fresh.get(3).asText();
    // As somebody types it from paper.
    JsonNode session =
        data(recover(national(admin), code.toLowerCase(java.util.Locale.ROOT).replace('-', ' ')));
    Login inside = new Login(admin.id(), session.path("accessToken").asText());
    assertThat(get("/staff", inside).status()).isEqualTo(200);
    assertThat(recover(national(admin), code).status()).isEqualTo(401);
    assertThat(mails("recovery_code_used", admin)).isEqualTo(2);
    assertThat(
            text(
                "select after_values ->> 'codesLeft' from staff_audit where record_id = ?"
                    + " and action = 'admin.recovery_used'",
                admin.id().toString()))
        .isEqualTo("9");
    assertThat(get("/staff/me/recovery-codes", platformStaff("support")).status()).isEqualTo(403);

    // New codes end the old ones, and a disabled account has none.
    String unused = fresh.get(4).asText();
    String newer =
        data(post("/staff/me/recovery-codes", null, inside)).path("codes").get(0).asText();
    assertThat(recover(national(admin), unused).status()).isEqualTo(401);
    ready(post("/staff/" + admin.id() + "/suspend", MISUSE, other));
    assertThat(recover(national(admin), newer).status()).isEqualTo(401);
    hoursLater(admin, 24);
    // A suspension of 24 hours keeps the codes, because the person can come back.
    ready(recover(national(admin), newer));

    // No code is stored or logged as it is.
    for (JsonNode one : fresh) {
      String secret = one.asText().substring(2).replace("-", "");
      assertThat(log.getAll()).doesNotContain(one.asText()).doesNotContain(secret);
      for (String table :
          List.of("staff_audit", "send_log", "recovery_code", "health_access_log")) {
        assertThat(
                number(
                    "select count(*) from " + table + " t where t::text like ? or t::text like ?",
                    "%" + one.asText() + "%",
                    "%" + secret + "%"))
            .as(table)
            .isZero();
      }
    }
  }

  /** Whoever used a lost phone can have made codes for later. */
  @Test
  void endingTheSessionsOfAnotherAdminEndsTheCodesToo() throws Exception { // 01 ACC-8, ACC-13
    Login admin = admin();
    Login other = admin();
    JsonNode fresh = data(post("/staff/me/recovery-codes", null, admin)).path("codes");
    // For the own account they stay, because after a lost phone the next code is the way in.
    ready(post("/staff/" + admin.id() + "/sessions/end", WHY, admin));
    ready(recover(national(admin), fresh.get(0).asText()));
    ready(post("/staff/" + admin.id() + "/sessions/end", WHY, other));
    assertThat(recover(national(admin), fresh.get(1).asText()).status()).isEqualTo(401);
    assertThat(
            text(
                "select before_values ->> 'codesLeft' from staff_audit where record_id = ?"
                    + " and action = 'staff.sessions_end' and actor_account_id = ?",
                admin.id().toString(),
                other.id()))
        .isEqualTo("9");
  }

  /** Again and again it would be a suspension without its limits. */
  @Test
  void oneAdminEndsTheSessionsOfAnotherOnlyTwiceADay() throws Exception { // fix round 2, N1
    Login one = admin();
    Login two = admin();
    Login three = admin();
    String path = "/staff/" + two.id() + "/sessions/end";
    String phone = national(two);
    // Whoever has used up the codes gets new ones, so the way back in is open.
    for (int at = 0; at < 5; at++) {
      assertThat(send(phone).status()).isEqualTo(200);
    }
    assertThat(send(phone).status()).isEqualTo(429);
    for (int round = 1; round <= 2; round++) {
      Login in = new Login(two.id(), refreshed(two));
      ready(post(path, WHY, one));
      assertThat(get("/session", in).status()).isEqualTo(401);
      // The person hears of it too.
      assertThat(mails("admin_sessions_ended", two)).isEqualTo(3 * round);
      assertThat(get("/session", new Login(null, signIn(phone))).status()).isEqualTo(200);
    }
    assertThat(refused(post(path, WHY, one))).contains("twice within 24 hours", "Suspend now");
    assertThat(mails("admin_sessions_ended", two)).isEqualTo(6);
    // Each admin has an own count. The own account and staff have none.
    ready(post(path, WHY, three));
    Login staff = platformStaff("support");
    for (int at = 0; at < 3; at++) {
      ready(post("/staff/" + staff.id() + "/sessions/end", WHY, one));
    }
    assertThat(mails("admin_sessions_ended", staff)).isZero();
  }

  /** A stranger types a wrong code until nothing works any more, and learns nothing. */
  @Test
  void aStrangerLearnsNothingFromAWrongCode() throws Exception { // fix round 2
    Login person = platformStaff("support");
    Login stopped = platformStaff("support");
    String staff = national(person);
    String nobody = phone();
    for (String phone : List.of(staff, national(stopped), nobody)) {
      assertThat(send(phone).status()).isEqualTo(200);
    }
    jdbc.update("update account set disabled = true where id = ?", stopped.id());
    String right = codes.get("+91" + staff);
    Reply expected = verify(nobody, "000000");
    assertThat(expected.status()).isEqualTo(401);
    for (int at = 0; at < 6; at++) {
      assertThat(verify(staff, "000000").body().path("message"))
          .isEqualTo(expected.body().path("message"));
    }
    assertThat(verify(staff, right).body().path("message"))
        .isEqualTo(expected.body().path("message"));
    Reply out = verify(national(stopped), codes.get("+91" + national(stopped)));
    assertThat(out.body().path("message")).isEqualTo(expected.body().path("message"));
    // A new code works again.
    assertThat(get("/session", new Login(null, signIn(staff))).status()).isEqualTo(200);
  }

  /** The sixth try in 15 minutes is refused for everybody or for nobody. */
  @Test
  void aStrangerLearnsNothingFromACodeRequest() throws Exception { // fix round 1, minor 8
    String staff = national(platformStaff("support"));
    String customer = national(login("customer"));
    for (String phone : List.of(staff, customer, phone())) {
      for (int at = 0; at < 5; at++) {
        assertThat(send(phone).status()).as(phone).isEqualTo(200);
      }
      assertThat(send(phone).status()).isEqualTo(429);
    }
    assertThat(codes).containsKey("+91" + staff).doesNotContainKey("+91" + customer);
    // The customer notices nothing of it.
    Map<String, String> own =
        Map.of("phone", customer, "accountType", "customer", "purpose", "login");
    assertThat(call("POST", "/auth/otp/send", own, null).status()).isEqualTo(200);
    assertThat(codes).containsKey("+91" + customer);
  }

  @Test
  void aStrangerLearnsNothingFromTheRecoveryAnswer() throws Exception { // 01 ACC-13
    Login admin = admin();
    ready(post("/staff/me/recovery-codes", null, admin));
    String wrong = "0-AAAAA-AAAAA";
    JsonNode real = recover(national(admin), wrong).body();
    JsonNode nobody = recover(phone(), wrong).body();
    JsonNode staff = recover(national(platformStaff("support")), wrong).body();
    assertThat(real.path("message")).isEqualTo(nobody.path("message"));
    assertThat(real.path("code")).isEqualTo(nobody.path("code"));
    assertThat(staff.path("message")).isEqualTo(nobody.path("message"));
    String from = address();
    for (int at = 0; at < 10; at++) {
      assertThat(recover(phone(), wrong, from).status()).isEqualTo(401);
    }
    assertThat(recover(phone(), wrong, from).status()).isEqualTo(429);
  }

  // ---- two at the same moment

  @Test
  void twoAdminsAgainstEachOtherLeaveOne() throws Exception { // 01 AC-6
    for (int round = 0; round < ROUNDS; round++) {
      Login one = admin();
      Login two = admin();
      List<Reply> replies =
          race(
              () -> post("/staff/" + two.id() + "/suspend", MISUSE, one),
              () -> post("/staff/" + one.id() + "/suspend", MISUSE, two));
      assertThat(count(replies, 200)).as("round %s", round).isEqualTo(1);
      assertThat(active(one, two)).isEqualTo(1);
      retire(one, two);
    }
    for (int round = 0; round < ROUNDS; round++) {
      Login one = admin();
      Login two = admin();
      String first =
          data(post("/staff/" + two.id() + "/removal-request", LEFT, one)).path("id").asText();
      String second =
          data(post("/staff/" + one.id() + "/removal-request", LEFT, two)).path("id").asText();
      List<Reply> replies = race(() -> approve(first, two), () -> approve(second, one));
      assertThat(active(one, two)).as("round %s %s", round, replies).isEqualTo(1);
      retire(one, two);
    }
  }

  @Test
  void oneRecoveryCodeLetsOneRequestIn() throws Exception { // 01 AC-12
    Login admin = admin();
    JsonNode fresh = data(post("/staff/me/recovery-codes", null, admin)).path("codes");
    // The limit for one number is 30 tries.
    for (int at = 0; at < 7; at++) {
      String code = fresh.get(at).asText();
      List<Reply> replies = together(4, () -> recover(national(admin), code));
      assertThat(count(replies, 200)).isEqualTo(1);
      assertThat(count(replies, 401)).isEqualTo(3);
    }
  }

  @Test
  void aDisableBesideARefreshLeavesNoSession() throws Exception { // 01 ACC-4
    Login admin = admin();
    for (int round = 0; round < ROUNDS; round++) {
      Login person = platformStaff("support");
      String token = refreshToken(person.id());
      List<Reply> replies =
          race(() -> refresh(token), () -> post("/staff/" + person.id() + "/disable", LEFT, admin));
      assertThat(replies.get(1).status()).isEqualTo(200);
      assertNothingWorks(person, replies.get(0), round);
      // Also not after the account is enabled again.
      ready(post("/staff/" + person.id() + "/enable", WHY, admin));
      assertNothingWorks(person, replies.get(0), round);
    }
  }

  @Test
  void aDisableBesideASignInLeavesNoSession() throws Exception { // 01 ACC-4
    Login admin = admin();
    for (int round = 0; round < ROUNDS; round++) {
      Login person = platformStaff("support");
      String phone = national(person);
      ready(send(phone));
      String code = codes.get("+91" + phone);
      List<Reply> replies =
          race(
              () -> verify(phone, code),
              () -> post("/staff/" + person.id() + "/disable", LEFT, admin));
      assertThat(replies.get(1).status()).isEqualTo(200);
      assertNothingWorks(person, replies.get(0), round);
    }
  }

  @Test
  void aSignOutBesideARefreshLeavesNoSession() throws Exception { // 01, browser sign-out
    for (int round = 0; round < ROUNDS; round++) {
      Login person = login("customer");
      String token = refreshToken(person.id());
      List<Reply> replies = race(() -> refresh(token), () -> signOut(token));
      assertThat(replies.get(1).status()).isEqualTo(200);
      if (replies.get(0).status() == 200) {
        String next = replies.get(0).body().path("data").path("refreshToken").asText();
        assertThat(refresh(next).status()).as("round %s", round).isEqualTo(401);
      }
    }
  }

  /**
   * The same race with the worst timing: the second one comes just before the first one commits.
   */
  @Test
  void aSignOutThatWaitsForARefreshEndsTheNewSession() throws Exception { // 01, browser sign-out
    Login person = login("customer");
    String token = refreshToken(person.id());
    RefreshSession old = sessions.findById(secrets.sha256(token)).orElseThrow();
    Account account = accounts.findById(person.id()).orElseThrow();
    AtomicReference<String> next = new AtomicReference<>();
    Reply out =
        meanwhile(
            () -> next.set(commits.renew(old, account, Instant.now()).refreshToken()),
            () -> signOut(token));
    assertThat(out.status()).isEqualTo(200);
    assertThat(refresh(next.get()).status()).isEqualTo(401);

    String second = refreshToken(person.id());
    UUID family = sessions.findById(secrets.sha256(second)).orElseThrow().getFamilyId();
    Reply late = meanwhile(() -> commits.signOut(family, Instant.now()), () -> refresh(second));
    assertThat(late.status()).isEqualTo(401);
  }

  /** A thief who uses an old token ends the device, also when a refresh is open at that moment. */
  @Test
  void aReplayThatWaitsForARefreshEndsTheNewSession() throws Exception { // fix round 1, minor 9
    Login person = login("customer");
    String first = refreshToken(person.id());
    String second = data(refresh(first)).path("refreshToken").asText();
    jdbc.update(
        "update refresh_session set revoked_at = now() - interval '1 hour' where token_hash = ?",
        secrets.sha256(first));
    RefreshSession open = sessions.findById(secrets.sha256(second)).orElseThrow();
    Account account = accounts.findById(person.id()).orElseThrow();
    AtomicReference<String> next = new AtomicReference<>();
    Reply replay =
        meanwhile(
            () -> next.set(commits.renew(open, account, Instant.now()).refreshToken()),
            () -> refresh(first));
    assertThat(replay.status()).isEqualTo(401);
    assertThat(refresh(next.get()).status()).isEqualTo(401);
  }

  /** Runs the second job while the transaction of the first one is still open. */
  private Reply meanwhile(Runnable first, Callable<Reply> second) throws Exception {
    try (ExecutorService other = Executors.newSingleThreadExecutor()) {
      Future<Reply> reply =
          transactions.execute(
              state -> {
                first.run();
                Future<Reply> started = other.submit(second);
                try {
                  started.get(700, TimeUnit.MILLISECONDS);
                } catch (TimeoutException waits) {
                  return started;
                } catch (Exception exception) {
                  throw new IllegalStateException(exception);
                }
                throw new IllegalStateException("The second one did not wait");
              });
      return reply.get(10, TimeUnit.SECONDS);
    }
  }

  /** A case must not stay with somebody who left. */
  @Test
  void aDisableBesideAClaimLeavesNoCaseBehind() throws Exception { // 01 AC-7
    Login admin = admin();
    for (int round = 0; round < ROUNDS; round++) {
      Login person = platformStaff("support");
      UUID one = supportCase();
      race(
          () -> post("/api/v1/support/cases/" + one + "/claim", null, person),
          () -> post("/staff/" + person.id() + "/disable", LEFT, admin));
      assertThat(number("select count(*) from support_case where assignee_id = ?", person.id()))
          .as("round %s", round)
          .isZero();
    }
  }

  // ---- pharmacists

  @Test
  void aPharmacistIsRegisteredWithAProof() throws Exception { // 01 ACC-12
    Login admin = admin();
    Login person = platformStaff("pharmacist");
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    String path = "/staff/" + person.id() + "/registration";
    byte[] pdf = "%PDF-1.4 proof".getBytes(StandardCharsets.UTF_8);
    assertThat(registrations.registered(person.id())).isFalse();
    assertThat(raw(path + "/proof", admin.token())).isEqualTo(404);
    assertThat(register(path, "", "Karnataka", today.plusYears(1) + "", pdf, admin)).isEqualTo(400);
    assertThat(register(path, "KA-123456", null, today.plusYears(1) + "", pdf, admin))
        .isEqualTo(400);
    assertThat(register(path, "x".repeat(41), "Karnataka", today + "", pdf, admin)).isEqualTo(400);
    assertThat(register(path, "KA-123456", "Karnataka", null, pdf, admin)).isEqualTo(400);
    assertThat(register(path, "KA-123456", "Karnataka", today.minusDays(1) + "", pdf, admin))
        .isEqualTo(400);
    assertThat(register(path, "KA-123456", "Karnataka", today + "", null, admin)).isEqualTo(400);
    assertThat(
            register(
                path,
                "KA-123456",
                "Karnataka",
                today + "",
                "<html>".getBytes(StandardCharsets.UTF_8),
                admin))
        .isEqualTo(400);
    assertThat(
            register(
                "/staff/" + platformStaff("support").id() + "/registration",
                "KA-123456",
                "Karnataka",
                today + "",
                pdf,
                admin))
        .isEqualTo(400);
    assertThat(
            register(
                "/staff/" + login("rider").id() + "/registration",
                "KA-123456",
                "Karnataka",
                today + "",
                pdf,
                admin))
        .isEqualTo(404);

    assertThat(register(path, "KA-123456", "Karnataka", today.plusDays(30) + "", pdf, admin))
        .isEqualTo(200);
    JsonNode seen = data(get("/staff/" + person.id(), admin));
    assertThat(seen.path("registration").path("state").asText()).isEqualTo("ends_soon");
    assertThat(seen.path("registration").path("number").asText()).isEqualTo("KA-123456");
    assertThat(seen.path("person").path("registration").path("state").asText())
        .isEqualTo("ends_soon");
    assertThat(registrations.registered(person.id())).isTrue();
    // Somebody who may not enter decides nothing either.
    jdbc.update("update account set disabled = true where id = ?", person.id());
    assertThat(registrations.registered(person.id())).isFalse();
    jdbc.update("update account set disabled = false where id = ?", person.id());
    assertThat(raw(path + "/proof", admin.token())).isEqualTo(200);
    assertThat(raw(path + "/proof", person.token())).isEqualTo(403);
    assertThat(
            number(
                "select count(*) from health_access_log where kind = 'staff_document'"
                    + " and record_id = ? and actor_account_id = ?",
                person.id().toString(),
                admin.id()))
        .isPositive();

    // The date can change without a new file, and a new file takes the place of the old one.
    assertThat(register(path, "KA-123456", "Karnataka", today.plusYears(2) + "", null, admin))
        .isEqualTo(200);
    assertThat(
            data(get("/staff/" + person.id(), admin)).path("registration").path("state").asText())
        .isEqualTo("valid");
    String old =
        text("select proof_key from pharmacist_registration where account_id = ?", person.id());
    assertThat(register(path, "KA-123456", "Karnataka", today.plusYears(2) + "", pdf, admin))
        .isEqualTo(200);
    assertThat(
            text("select proof_key from pharmacist_registration where account_id = ?", person.id()))
        .isNotEqualTo(old);
    jdbc.update(
        "update pharmacist_registration set valid_until = ? where account_id = ?",
        today.minusDays(1),
        person.id());
    assertThat(registrations.registered(person.id())).isFalse();
    assertThat(
            data(get("/staff/" + person.id(), admin)).path("registration").path("state").asText())
        .isEqualTo("ended");
    jdbc.update("delete from staff_subtype where account_id = ?", person.id());
    assertThat(registrations.registered(person.id())).isFalse();
  }

  // ---- helpers

  /** An admin with a confirmed address, because alerts go nowhere without one. */
  private Login admin() throws Exception {
    Login admin = login("admin");
    jdbc.update(
        "update account set email = ? where id = ?",
        "admin-" + admin.id() + "@medmate.example",
        admin.id());
    return admin;
  }

  /** Added in the portal, and the person has not signed in yet. */
  private UUID invited() throws Exception {
    UUID id = login("admin").id();
    jdbc.update("update account set invited = true where id = ?", id);
    return id;
  }

  /** As the audit log keeps it, but some hours ago. Nobody can change the time of a real row. */
  private void gaveAccess(Login admin, Login person, String action, int hours) {
    jdbc.update(
        "insert into staff_audit (id, at, actor_account_id, actor_roles, action, record_type,"
            + " record_id) values (gen_random_uuid(), now() - ? * interval '1 hour', ?, 'admin', ?,"
            + " 'staff', ?)",
        hours,
        admin.id(),
        action,
        person.id().toString());
  }

  private JsonNode held(String request, Login admin) throws Exception {
    return data(get("/api/v1/admin/approvals/" + request, admin)).path("held");
  }

  private String refreshed(Login person) throws Exception {
    return data(refresh(refreshToken(person.id()))).path("accessToken").asText();
  }

  private String stateOf(Login person) {
    return accounts.findById(person.id()).orElseThrow().state(Instant.now());
  }

  private void dayLater(String request) {
    jdbc.update(
        "update approval_request set asked_at = asked_at - interval '24 hours' where id = ?::uuid",
        request);
  }

  /** More than one person can pay alone. */
  private String payoutRequest(Login finance) throws Exception {
    UUID shop = paidShop();
    earned(shop, "6000");
    return prepare(shop, finance).path("approval").path("id").asText();
  }

  private void retire(Login... people) {
    for (Login person : people) {
      jdbc.update("update account set disabled = true where id = ?", person.id());
    }
  }

  private int active(Login one, Login two) {
    return number(
        "select count(*) from account where id in (?, ?) and not disabled"
            + " and (suspended_until is null or suspended_until < now())",
        one.id(),
        two.id());
  }

  private static Map<String, Object> person(String phone, String... roles) {
    return Map.of(
        "phone",
        phone,
        "displayName",
        "Asha",
        "email",
        "asha-" + phone + "@medmate.example",
        "subtypes",
        List.of(roles));
  }

  private static Map<String, Object> newAdmin(String phone) {
    return Map.of(
        "phone",
        phone,
        "displayName",
        "Ravi",
        "email",
        "ravi-" + phone + "@medmate.example",
        "reason",
        "Second admin");
  }

  private String national(Login person) {
    return text("select phone from account where id = ?", person.id()).substring(3);
  }

  private int accountsWith(String phone) {
    return number("select count(*) from account where phone = ?", "+91" + phone);
  }

  /** One row for each admin who gets the alert. */
  private int mails(String type, Login person) {
    return number(
        "select count(*) from send_log where type = ? and record_id = ?",
        type,
        person.id().toString());
  }

  private void hoursLater(Login person, int hours) {
    jdbc.update(
        "update account set suspended_until = suspended_until - make_interval(hours => ?)"
            + " where id = ?",
        hours,
        person.id());
    jdbc.update(
        "update admin_suspension set suspended_at = suspended_at - make_interval(hours => ?),"
            + " until = until - make_interval(hours => ?) where account_id = ?",
        hours,
        hours,
        person.id());
  }

  /** No way in is left: not the open page, not the refresh, not a new code. */
  private void assertOut(Login person, String refresh, String phone) {
    assertThat(get("/session", person).status()).isEqualTo(401);
    assertThat(refresh(refresh).status()).isEqualTo(401);
    codes.remove("+91" + phone);
    // The answer is the same as for everybody, and no code leaves.
    assertThat(send(phone).status()).isEqualTo(200);
    assertThat(codes).doesNotContainKey("+91" + phone);
  }

  private void assertNothingWorks(Login person, Reply entered, int round) {
    assertThat(
            number(
                "select count(*) from refresh_session where account_id = ? and not revoked",
                person.id()))
        .as("round %s", round)
        .isZero();
    assertThat(get("/session", person).status()).isEqualTo(401);
    if (entered.status() == 200) {
      JsonNode session = entered.body().path("data");
      assertThat(refresh(session.path("refreshToken").asText()).status()).isEqualTo(401);
      assertThat(get("/session", new Login(null, session.path("accessToken").asText())).status())
          .isEqualTo(401);
    }
  }

  /** The answers come back in the order of the two jobs. */
  private List<Reply> race(Callable<Reply> one, Callable<Reply> two) throws Exception {
    Map<Integer, Reply> replies = new ConcurrentHashMap<>();
    AtomicInteger next = new AtomicInteger();
    together(
        2,
        () -> {
          int at = next.getAndIncrement();
          Reply reply = (at == 0 ? one : two).call();
          replies.put(at, reply);
          return reply;
        });
    return List.of(replies.get(0), replies.get(1));
  }

  private UUID supportCase() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into support_case (id, ticket_number, opened_by, subject, category, status,"
            + " created_at) values (?, nextval('support_ticket_seq'), ?, 'Refund', 'Orders',"
            + " 'waiting', now())",
        id,
        customer());
    return id;
  }

  private UUID customer() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into account (id, phone, account_type, disabled, created_at)"
            + " values (?, ?, 'customer', false, now())",
        id,
        "+91" + phone());
    return id;
  }

  private UUID sheet(UUID owner, String name) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into prep_list (id, owner_account_id, name, name_key, created_at,"
            + " updated_at) values (?, ?, ?, lower(?), now(), now())",
        id,
        owner,
        name,
        name);
    return id;
  }

  private int register(
      String path, String number, String council, String until, byte[] proof, Login admin)
      throws Exception {
    java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
    Map<String, String> fields = new java.util.LinkedHashMap<>();
    fields.put("number", number);
    fields.put("council", council);
    fields.put("validUntil", until);
    for (Map.Entry<String, String> field : fields.entrySet()) {
      if (field.getValue() != null) {
        body.writeBytes(
            ("--b\r\nContent-Disposition: form-data; name=\""
                    + field.getKey()
                    + "\"\r\n\r\n"
                    + field.getValue()
                    + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
      }
    }
    if (proof != null) {
      body.writeBytes(
          ("--b\r\nContent-Disposition: form-data; name=\"proof\"; filename=\"proof.pdf\"\r\n"
                  + "Content-Type: application/pdf\r\n\r\n")
              .getBytes(StandardCharsets.UTF_8));
      body.writeBytes(proof);
      body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }
    body.writeBytes("--b--\r\n".getBytes(StandardCharsets.UTF_8));
    return HttpClient.newHttpClient()
        .send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + admin.token())
                .header("Content-Type", "multipart/form-data; boundary=b")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build(),
            HttpResponse.BodyHandlers.discarding())
        .statusCode();
  }

  private JsonNode session(String phone) {
    ready(send(phone));
    return data(verify(phone, codes.get("+91" + phone)));
  }

  private String signIn(String phone) {
    return session(phone).path("accessToken").asText();
  }

  private Reply send(String phone) {
    return call(
        "POST",
        "/auth/otp/send",
        Map.of("phone", phone, "accountType", "platform", "purpose", "login"),
        null,
        "X-Forwarded-For",
        address());
  }

  private Reply verify(String phone, String code) {
    return call(
        "POST",
        "/auth/otp/verify",
        Map.of("phone", phone, "accountType", "platform", "purpose", "login", "code", code),
        null,
        "User-Agent",
        CHROME);
  }

  private Reply recover(String phone, String code) {
    return recover(phone, code, address());
  }

  private Reply recover(String phone, String code, String from) {
    return call(
        "POST",
        "/auth/recovery",
        Map.of("phone", phone, "code", code),
        null,
        "X-Forwarded-For",
        from);
  }

  /** Every caller has its own address, because the limits count by address. */
  private static String address() {
    int at = ADDRESS.incrementAndGet();
    return "198.51." + at / 250 + "." + (at % 250 + 1);
  }

  private Reply bootstrap(String phone, String action) {
    return bootstrapWith("Bearer it-bootstrap-token", phone, action);
  }

  private Reply bootstrapWith(String authorization, String phone, String action) {
    Map<String, Object> body =
        action == null ? Map.of("phone", phone) : Map.of("phone", phone, "action", action);
    return authorization == null
        ? call("POST", "/auth/admin-bootstrap", body, null)
        : call("POST", "/auth/admin-bootstrap", body, null, "Authorization", authorization);
  }

  private Reply refresh(String token) {
    return call("POST", "/auth/refresh", Map.of("refreshToken", token), null);
  }

  private Reply signOut(String token) {
    return call("POST", "/auth/sign-out", Map.of("refreshToken", token), null);
  }

  private Reply approve(String request, Login person) {
    return post("/api/v1/admin/approvals/" + request + "/approve", null, person);
  }

  private Reply get(String path, Login person) {
    return call("GET", path, null, person.token());
  }

  private Reply post(String path, Object body, Login person) {
    return call("POST", path, body, person.token());
  }

  private JsonNode list(String query, Login person) {
    return data(get("/staff" + query, person));
  }

  private static List<String> ids(JsonNode page) {
    return page.path("rows").findValuesAsText("id");
  }

  private static JsonNode data(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isBetween(200, 202);
    return reply.body().path("data");
  }

  private static String refused(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(409);
    return reply.body().path("message").asText();
  }
}
