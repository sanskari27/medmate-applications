package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.application.messages.ChannelWatch;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.messages.OutboxSender;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.messages.FakeSmtp;
import in.medmate.pharmacy.messages.FakeSmtp.Mood;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.ChannelOutageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Due;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.Limit;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** docs/admin-portal/20-communications.md, with a real SMTP conversation. */
@ExtendWith(OutputCaptureExtension.class)
class LaunchMessagesIT extends LaunchIT {

  private static final FakeSmtp SMTP = new FakeSmtp();
  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
  private static final String SEARCH = "/api/v1/admin/messages/search";
  private static final String OWN = "/staff/me/email";

  /** Noon in India, far away from the messages of all other tests. */
  private static final Instant NOON = Instant.parse("2100-01-04T06:30:00Z");

  @DynamicPropertySource
  static void mail(DynamicPropertyRegistry registry) {
    registry.add("spring.mail.host", () -> "127.0.0.1");
    registry.add("spring.mail.port", SMTP::port);
    registry.add("spring.mail.properties.mail.smtp.starttls.required", () -> "false");
    registry.add("app.mail.from", () -> "MedMate <no-reply@medmate.example>");
  }

  @MockitoBean SmsSender sms;
  @MockitoSpyBean SentMessageRepository messages;
  @Autowired AccountRepository accounts;
  @Autowired ChannelOutageRepository outages;
  @Autowired MailSender mail;
  @Autowired Outbox outbox;
  @Autowired StaffAudit audit;
  @Autowired AppClock clock;
  @Autowired LockProvider locks;

  private final AtomicReference<String> code = new AtomicReference<>();
  private final List<SimpleLock> held = new ArrayList<>();
  private Login admin;

  /**
   * The servers of this and of other test classes run the same jobs on the same rows. So this test
   * takes the locks of the jobs, as another server would, and starts without waiting emails.
   */
  @BeforeEach
  void keepTheJobsOff() {
    for (String job : List.of("outboxSender", "channelWatch")) {
      // channelWatch keeps its lock for 10s, which is also Awaitility's default wait.
      await()
          .atMost(Duration.ofSeconds(20))
          .until(
              () ->
                  locks
                      .lock(
                          new LockConfiguration(
                              Instant.now(), job, Duration.ofMinutes(5), Duration.ZERO))
                      .map(held::add)
                      .orElse(false));
    }
    jdbc.update("delete from send_log where state = 'waiting'");
  }

  @AfterEach
  void letTheJobsGo() {
    held.forEach(SimpleLock::unlock);
  }

  @BeforeEach
  void signIn() throws Exception {
    SMTP.mood = Mood.WORKS;
    admin = login("admin");
    when(sms.configured()).thenReturn(true);
    doAnswer(
            call -> {
              code.set(call.getArgument(2));
              return null;
            })
        .when(sms)
        .send(anyString(), anyString(), anyString());
  }

  @AfterEach
  void forgetTheOutage() {
    jdbc.update("delete from channel_outage");
    jdbc.update("delete from send_log where ended_at > '2099-01-01'");
  }

  @AfterAll
  static void stop() {
    SMTP.close();
  }

  // ---- COM-1: the email of a decision

  @Test
  void theOwnerGetsExactlyThePreview() throws Exception { // 20 AC-1
    String address = address("owner");
    UUID shop = waitingShop(address);
    Map<String, String> decision =
        Map.of("decision", "reject", "comment", "The licence <b>ended</b>.\nSend a new one.");
    JsonNode preview = data(post(path(shop, "decision-preview"), decision)).path("email");
    assertThat(preview.path("body").asText()).contains("Care & Co", "The licence <b>ended</b>.");
    assertThat(preview.path("to").asText()).doesNotContain(address).endsWith("@shop.example");
    assertThat(rows(shop)).as("a preview sends nothing").isEmpty();

    assertThat(post(path(shop, "admin-decision"), decision).status()).isEqualTo(200);
    assertThat(post(path(shop, "admin-decision"), decision).status()).isEqualTo(409);
    sender().send();
    await().until(() -> SMTP.to(address).size() == 1);
    assertThat(SMTP.to(address).get(0).getSubject()).isEqualTo(preview.path("subject").asText());
    assertThat(FakeSmtp.text(SMTP.to(address).get(0))).isEqualTo(preview.path("body").asText());

    await().until(() -> "sent".equals(rows(shop).get(0).get("state")));
    Map<String, Object> row = rows(shop).get(0);
    assertThat(row.get("body")).as("the text goes when the email went").isNull();
    assertThat(row.get("subject")).isNull();
    assertThat(actions(shop)).contains("message.sent");
    sender().send();
    assertThat(SMTP.to(address)).hasSize(1);
    assertThat(post(path(shop, "decision-preview"), decision).status()).isEqualTo(409);
    assertThat(post(path(shop, "decision-preview"), Map.of("decision", "reject")).status())
        .isEqualTo(400);
  }

  @Test
  void aPreviewSaysWhenNobodyGetsAnEmail() throws Exception { // 20 COM-1
    UUID shop = waitingShop("no address");
    jdbc.update(
        "update pharmacy set verification_status = 'pending_compliance' where id = ?", shop);
    JsonNode first = data(post(path(shop, "decision-preview"), Map.of("decision", "approve")));
    assertThat(first.path("email").path("to").isNull()).isTrue();
    assertThat(first.path("email").path("body").asText()).contains("passed the first check");

    jdbc.update(
        "update pharmacy set verification_status = 'approved',"
            + " recheck_status = 'pending_compliance' where id = ?",
        shop);
    JsonNode change = data(post(path(shop, "decision-preview"), Map.of("decision", "approve")));
    assertThat(change.path("email").isNull()).isTrue();
    assertThat(post(path(shop, "compliance-decision"), Map.of("decision", "approve")).status())
        .isEqualTo(200);
    assertThat(rows(shop)).isEmpty();
  }

  @Test
  void anEmailIsTriedAgainAndEndsAfterADay(CapturedOutput output) throws Exception { // 20 AC-6
    String address = address("retry");
    UUID shop = waitingShop(address);
    SMTP.mood = Mood.REFUSES_THE_RECEIVER;
    post(path(shop, "admin-decision"), Map.of("decision", "approve"));
    assertThat(rows(shop).get(0).get("body").toString())
        .as("a waiting text is encrypted")
        .doesNotContain("approved");
    sender().send();
    await().until(() -> rows(shop).get(0).get("error") != null);
    Map<String, Object> waiting = rows(shop).get(0);
    assertThat(waiting.get("state")).isEqualTo("waiting");
    assertThat(waiting.get("attempts")).isEqualTo(1);
    assertThat(((Timestamp) waiting.get("next_try_at")).toInstant())
        .isBetween(Instant.now().plusSeconds(60), Instant.now().plusSeconds(180));

    // The server stopped after it took the try. The next one goes on when the time has come.
    jdbc.update("update send_log set next_try_at = now() where record_id = ?", shop.toString());
    SMTP.mood = Mood.WORKS;
    sender().send();
    await().until(() -> SMTP.to(address).size() == 1);

    UUID other = waitingShop(address("never"));
    SMTP.mood = Mood.HANGS_UP;
    post(path(other, "admin-decision"), Map.of("decision", "approve"));
    jdbc.update(
        "update send_log set at = now() - interval '25 hours' where record_id = ?",
        other.toString());
    sender().send();
    await().until(() -> "failed".equals(rows(other).get(0).get("state")));
    assertThat(rows(other).get(0).get("body")).isNull();
    assertThat(actions(other)).contains("message.failed");
    JsonNode found =
        data(call("POST", SEARCH, Map.of("record", other.toString()), admin.token()))
            .path("rows")
            .path(0);
    assertThat(found.path("state").asText()).isEqualTo("failed");
    assertThat(found.path("recordType").asText()).isEqualTo("pharmacy");
    assertThat(found.path("error").asText()).isNotBlank();
    assertThat(output).doesNotContain(address);
  }

  @Test
  void anEmailThatCannotBeReadStopsNoOther() throws Exception { // 20 COM-1, review I1
    UUID broken = waitingShop(address("broken"));
    String address = address("beside");
    UUID beside = waitingShop(address);
    post(path(broken, "admin-decision"), Map.of("decision", "approve"));
    jdbc.update(
        "update send_log set body = 'enc1:AAAA', next_try_at = now() - interval '1 hour'"
            + " where record_id = ?",
        broken.toString());
    post(path(beside, "admin-decision"), Map.of("decision", "approve"));
    assertThat(line(broken).path("state").asText()).as("the search shows it").isEqualTo("waiting");
    assertThat(
            data(call("POST", SEARCH, Map.of("state", "waiting"), admin.token()))
                .path("total")
                .asInt())
        .isPositive();

    sender().send();
    await().until(() -> SMTP.to(address).size() == 1);

    // The text stays, because the data key can be put right. The gaps grow as for every email.
    Map<String, Object> kept = rows(broken).get(0);
    assertThat(kept.get("state")).isEqualTo("waiting");
    assertThat(kept.get("body")).isEqualTo("enc1:AAAA");
    assertThat(kept.get("attempts")).isEqualTo(1);
    assertThat(((Timestamp) kept.get("next_try_at")).toInstant())
        .isBetween(Instant.now().plusSeconds(60), Instant.now().plusSeconds(180));
    assertThat(line(broken).path("error").asText())
        .isEqualTo("The saved text of this email could not be read.");
    // It does not hold up a newer one about the same record.
    String receiver = rows(broken).get(0).get("email").toString();
    mail(receiver, broken, "Newer", Duration.ZERO);
    sender().send();
    assertThat(SMTP.to(receiver)).extracting(mail -> mail.getSubject()).containsExactly("Newer");
    jdbc.update(
        "update send_log set body = 'Right again', next_try_at = now()"
            + " where record_id = ? and state = 'waiting'",
        broken.toString());
    sender().send();
    assertThat(FakeSmtp.text(SMTP.to(receiver).get(1))).contains("Right again");

    UUID lost = mail(address("lost"), UUID.randomUUID(), "S", Duration.ofHours(25));
    jdbc.update("update send_log set body = 'enc1:AAAA' where id = ?", lost);
    sender().send();
    Map<String, Object> end =
        jdbc.queryForMap("select state, error, body from send_log where id = ?", lost);
    assertThat(end.get("state")).isEqualTo("failed");
    assertThat(end.get("error")).isEqualTo("The saved text of this email could not be read.");
    assertThat(end.get("body")).isNull();
  }

  @Test
  void aNewerEmailTakesTheOlderOneAlong() throws Exception { // review Minor 1 and R3
    String address = address("order");
    UUID record = UUID.randomUUID();
    UUID older = mail(address, record, "Older", Duration.ofHours(5));
    jdbc.update("update send_log set next_try_at = now() + interval '3 hours' where id = ?", older);
    UUID newer = mail(address.toUpperCase(), record, "Newer", Duration.ZERO);
    SMTP.mood = Mood.HANGS_UP;
    sender().send();
    sender().send();
    assertThat(attempts(older)).as("tried now, but not in every round").isEqualTo(1);
    assertThat(attempts(newer)).isEqualTo(1);
    // The next try of the newer one is in minutes, not in hours.
    assertThat(
            jdbc.queryForObject(
                "select next_try_at < now() + interval '3 minutes' from send_log where id = ?",
                Boolean.class,
                newer))
        .isTrue();
    // All three are due in the same round, and the older one comes last.
    mail(address, record, "Newest", Duration.ZERO);
    jdbc.update(
        "update send_log set next_try_at = now() - interval '1 minute' where id = ?", newer);
    jdbc.update("update send_log set next_try_at = now() where id = ?", older);
    sender().send();
    assertThat(attempts(older)).as("once in a round").isEqualTo(2);

    SMTP.mood = Mood.WORKS;
    jdbc.update("update send_log set next_try_at = now() where id = ?", newer);
    sender().send();
    assertThat(sentAt(older)).isNotNull().isBeforeOrEqualTo(sentAt(newer));
    assertThat(SMTP.to(address)).hasSize(1);
    assertThat(SMTP.to(address.toUpperCase())).hasSize(1);
  }

  /** The lock of the job ends after 5 minutes. A round with a slow mail server can last longer. */
  @Test
  void twoServersAtOnceSendEachEmailOnce() throws Exception { // fix round 3 F2
    String address = address("two");
    for (int at = 0; at < 30; at++) {
      UUID record = UUID.randomUUID();
      mail(address, record, "Older " + at, Duration.ofMinutes(1));
      mail(address, record, "Newer " + at, Duration.ZERO);
    }
    for (int round = 0; round < 3; round++) {
      together(
          4,
          () -> {
            sender().send();
            return null;
          });
      // An email that waited for its older one has its next try in some minutes.
      jdbc.update("update send_log set next_try_at = now() where state = 'waiting'");
    }
    List<String> subjects = SMTP.to(address).stream().map(mail -> subject(mail)).toList();
    assertThat(subjects).hasSize(60).doesNotHaveDuplicates();
    for (int at = 0; at < 30; at++) {
      assertThat(subjects).containsSubsequence("Older " + at, "Newer " + at);
    }
  }

  /** Each step of {@link #twoServersAtOnceSendEachEmailOnce} that must not depend on luck. */
  @Test
  void anEmailInFlightBelongsToOneServer() { // fix round 3 F2
    String address = address("flight");
    UUID record = UUID.randomUUID();
    UUID older = mail(address, record, "Older", Duration.ofMinutes(1));
    List<Due> read = messages.due(Instant.now(), Instant.now(), Limit.of(50));
    MailSender slow = mock(MailSender.class);
    when(slow.configured()).thenReturn(true);
    doAnswer(
            call -> {
              // The other server read its list before this one took the email.
              doReturn(read).when(messages).due(any(), any(), any());
              sender().send();
              reset(messages);
              // Its next round has a newer email, which takes the older one along.
              mail(address, record, "Newer", Duration.ZERO);
              sender().send();
              // It cannot end the email or put it off either.
              assertThat(end(older)).isZero();
              throw new SendFailure("The mail server could not be reached.");
            })
        .when(slow)
        .send(any(), any(), any(), any());
    new OutboxSender(messages, accounts, slow, audit, transactions, clock).send();
    assertThat(SMTP.to(address)).isEmpty();
    assertThat(attempts(older)).isEqualTo(1);
    // The list from before that try is not good for another one, although nobody has the email now.
    doReturn(read).when(messages).due(any(), any(), any());
    sender().send();
    reset(messages);
    assertThat(SMTP.to(address)).isEmpty();

    jdbc.update("update send_log set next_try_at = now() where record_id = ?", record.toString());
    sender().send();
    assertThat(SMTP.to(address))
        .extracting(mail -> subject(mail))
        .containsExactly("Older", "Newer");

    // A server that stopped in the middle keeps an email for some minutes only.
    UUID left = mail(address("left"), UUID.randomUUID(), "S", Duration.ofMinutes(9));
    jdbc.update("update send_log set busy_until = now() + interval '1 minute' where id = ?", left);
    sender().send();
    assertThat(attempts(left)).isZero();
    jdbc.update("update send_log set busy_until = now() - interval '1 second' where id = ?", left);
    sender().send();
    assertThat(sentAt(left)).isNotNull();
  }

  @Test
  void aNewerEmailDoesNotWaitForEver() { // review Minor 1
    String address = address("not-for-ever");
    UUID record = UUID.randomUUID();
    mail(address, record, "Older", Duration.ofHours(25));
    UUID newer = mail(address, record, "Newer", Duration.ZERO);
    SMTP.mood = Mood.HANGS_UP;
    sender().send();
    SMTP.mood = Mood.WORKS;
    jdbc.update("update send_log set next_try_at = now() where id = ?", newer);
    sender().send();
    assertThat(SMTP.to(address)).extracting(mail -> mail.getSubject()).containsExactly("Newer");
  }

  @Test
  void oneRefusedAddressIsNoFaultOfTheChannel() { // review R1 and R2
    mail(address("fine"), UUID.randomUUID(), "S", Duration.ZERO);
    sender().send();
    SMTP.mood = Mood.REFUSES_THE_RECEIVER;
    UUID refused = mail(address("refused"), UUID.randomUUID(), "S", Duration.ofMinutes(20));
    sender().send();
    assertThat(channel("email").path("stuck").asInt()).isPositive();
    assertThat(channel("email").path("state").asText()).isNotEqualTo("fails");

    // The same email, written before the last success. Now the mail server itself is down.
    SMTP.mood = Mood.HANGS_UP;
    jdbc.update("update send_log set next_try_at = now() where id = ?", refused);
    sender().send();
    assertThat(channel("email").path("state").asText()).isEqualTo("fails");
    SMTP.mood = Mood.WORKS;
    mail(address("again"), UUID.randomUUID(), "S", Duration.ZERO);
    sender().send();
    assertThat(channel("email").path("state").asText()).isNotEqualTo("fails");

    // Nothing leaves at all: an email that is late was never tried.
    jdbc.update(
        "update send_log set ended_at = now() - interval '1 hour' where channel = 'email'"
            + " and state = 'sent' and ended_at > now() - interval '1 hour'");
    UUID late = mail(address("late"), UUID.randomUUID(), "S", Duration.ofMinutes(11));
    assertThat(channel("email").path("state").asText()).isEqualTo("fails");
    jdbc.update("delete from send_log where id = ?", late);
  }

  @Test
  void refusalsOfThreeReceiversAreAFaultOfTheChannel() { // fix round 3 F1
    // Channel state counts ended_at. Earlier tests backdate at, so a 24-hour at filter misses them.
    jdbc.update("delete from send_log where channel = 'email'");
    jdbc.update("delete from channel_outage where channel = 'email'");
    for (int at = 0; at < 20; at++) {
      mail(address("morning"), UUID.randomUUID(), "S", Duration.ZERO);
    }
    sender().send();
    SMTP.mood = Mood.REFUSES_THE_RECEIVER;
    String wrong = address("wrong");
    mail(wrong, UUID.randomUUID(), "S", Duration.ZERO);
    mail(wrong.toUpperCase(), UUID.randomUUID(), "S", Duration.ZERO);
    mail(wrong, UUID.randomUUID(), "S", Duration.ZERO);
    mail(address("second"), UUID.randomUUID(), "S", Duration.ZERO);
    sender().send();
    assertThat(channel("email").path("state").asText()).as("two receivers").isEqualTo("works");
    UUID third = mail(address("third"), UUID.randomUUID(), "S", Duration.ZERO);
    sender().send();
    assertThat(channel("email").path("state").asText()).isEqualTo("fails");

    // Their 24 hours are over, and no email waits any more.
    jdbc.update(
        "update send_log set at = now() - interval '25 hours', next_try_at = now()"
            + " where state = 'waiting'");
    sender().send();
    assertThat(jdbc.queryForObject("select state from send_log where id = ?", String.class, third))
        .isEqualTo("failed");
    assertThat(channel("email").path("stuck").asInt()).isZero();
    assertThat(channel("email").path("state").asText()).isEqualTo("fails");

    SMTP.mood = Mood.WORKS;
    mail(address("again"), UUID.randomUUID(), "S", Duration.ZERO);
    sender().send();
    assertThat(channel("email").path("state").asText()).isNotEqualTo("fails");

    // An email with a code is never tried again, so it has failed at once.
    SMTP.mood = Mood.REFUSES_THE_RECEIVER;
    for (String name : List.of("one", "two", "three")) {
      assertThat(post(OWN, Map.of("email", address(name))).status()).isEqualTo(503);
    }
    await().until(() -> "fails".equals(channel("email").path("state").asText()));
  }

  @Test
  void aRemovedAppIsNoFaultOfTheChannel() { // review R1
    for (String error :
        List.of("The app is no longer on this phone.", "Firebase did not take the message.")) {
      jdbc.update(
          "insert into send_log (id, at, channel, type, state, receiver, error, ended_at)"
              + " values (?, ?, 'push', 'order', 'failed', 'x', ?, ?)",
          UUID.randomUUID(),
          Timestamp.from(NOON),
          error,
          Timestamp.from(NOON));
    }
    var counts = messages.ended("push", NOON, NOON, MessageRules.OWN_FAULTS);
    assertThat(counts.getFailed()).isEqualTo(2);
    assertThat(counts.getFaults()).isEqualTo(1);
  }

  @Test
  void aMailServerThatIsDownReadsAsFailingAtOnce() throws Exception { // 20 COM-3, review C1
    UUID first = waitingShop(address("before"));
    post(path(first, "admin-decision"), Map.of("decision", "approve"));
    sender().send();
    assertThat(channel("email").path("state").asText()).isNotEqualTo("fails");

    UUID shop = waitingShop(address("during"));
    SMTP.mood = Mood.HANGS_UP;
    post(path(shop, "admin-decision"), Map.of("decision", "approve"));
    sender().send();
    JsonNode down = channel("email");
    assertThat(line(shop).path("state").asText()).as("nothing has failed yet").isEqualTo("waiting");
    assertThat(down.path("state").asText()).isEqualTo("fails");
    assertThat(down.path("stuck").asInt()).isPositive();
    assertThat(down.path("oldestWaitingAt").isNull()).isFalse();

    SMTP.mood = Mood.WORKS;
    jdbc.update("update send_log set next_try_at = now() where record_id = ?", shop.toString());
    sender().send();
    assertThat(channel("email").path("state").asText()).isNotEqualTo("fails");
  }

  /** Each deleted row reads the whole table without it. The report has the measured times. */
  @Test
  void theReferenceToAnOlderMessageHasAnIndex() { // review I2
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_indexes where tablename = 'send_log'"
                    + " and indexdef like '%(repeats_id)%'",
                Long.class))
        .isEqualTo(1);
  }

  // ---- COM-2 and COM-3: codes

  @Test
  void threeOfTenFailedCodesAlertEveryAdminOnce() throws Exception { // 20 AC-2
    String address = address("admin");
    jdbc.update("update account set email = ? where id = ?", address, admin.id());
    long alerts = channelAlerts();
    for (int at = 0; at < 10; at++) {
      sms(NOON.minus(Duration.ofMinutes(5)), at < 2, null);
    }
    watch(NOON).check();
    assertThat(channelAlerts()).as("2 of 10 is not more than 20%").isEqualTo(alerts);
    jdbc.update(
        "update send_log set state = 'failed' where id = (select id from send_log"
            + " where ended_at > '2099-01-01' and state = 'sent' limit 1)");
    watch(NOON).check();
    watch(NOON.plusSeconds(60)).check();
    sender().send();
    await().until(() -> SMTP.to(address).size() == 1);
    assertThat(FakeSmtp.text(SMTP.to(address).get(0))).contains("3 of 10", "What to do now");
    assertThat(channelAlerts()).isEqualTo(alerts + 1);
    JsonNode channels = data(call("GET", "/api/v1/admin/channels", null, admin.token()));
    assertThat(channels.path(0).path("failingSince").isNull()).isFalse();
    assertThat(channels.path(0).path("state").asText()).isEqualTo("fails");
    assertThat(channels.path(2).path("state").asText()).isEqualTo("not_set_up");

    // The failures are over, but silence is no proof, and codes from before the alert are none.
    signIns(NOON.minusSeconds(60), 3);
    watch(NOON.plus(Duration.ofMinutes(40))).check();
    // Sign-ins before a failed code are none either.
    Instant half = NOON.plus(Duration.ofMinutes(45));
    signIns(half, 3);
    sms(half.plusSeconds(1), true, null);
    watch(half.plusSeconds(60)).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 1);
    Instant later = NOON.plus(Duration.ofMinutes(70));
    signIns(later.minusSeconds(120), 3);
    watch(later).check();
    watch(later.plusSeconds(60)).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 2);
    sender().send();
    await().until(() -> SMTP.to(address).size() == 2);
    assertThat(SMTP.to(address).get(1).getSubject()).isEqualTo("SMS sign-in codes work again");
  }

  @Test
  void codesThatNobodyUsesAlertOnlyInServiceHours() { // 20 COM-2
    long alerts = channelAlerts();
    Instant midnight = NOON.plus(Duration.ofHours(12));
    sms(midnight.minus(Duration.ofMinutes(20)), false, null);
    watch(midnight).check();
    assertThat(channelAlerts()).isEqualTo(alerts);
    Instant noon = NOON.plus(Duration.ofDays(2));
    sms(noon.minus(Duration.ofMinutes(20)), false, null);
    when(sms.configured()).thenReturn(false);
    watch(noon).check();
    assertThat(channelAlerts()).isEqualTo(alerts);
    when(sms.configured()).thenReturn(true);
    watch(noon).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 1);

    // A few customers in a day are enough, but one is not.
    for (int hours : List.of(1, 3, 6)) {
      assertThat(channelAlerts()).as("after %s hours", hours).isEqualTo(alerts + 1);
      Instant then = noon.plus(Duration.ofHours(hours));
      signIns(then, 1);
      watch(then.plusSeconds(180)).check();
    }
    assertThat(channelAlerts()).isEqualTo(alerts + 2);
  }

  @Test
  void anOutageAlertsAgainWhenItGetsWorseAndOnceADay() { // review R6
    jdbc.update("update account set email = null where account_type = 'admin'");
    jdbc.update("update account set email = ? where id = ?", address("worse"), admin.id());
    sms(NOON.minus(Duration.ofMinutes(20)), false, null);
    watch(NOON).check();
    watch(NOON.plusSeconds(60)).check();
    assertThat(alertMails("channel_down")).isEqualTo(1);

    Instant worse = NOON.plus(Duration.ofHours(2));
    fiveOfTen(worse);
    watch(worse).check();
    watch(worse.plusSeconds(60)).check();
    assertThat(alertMails("channel_down")).as("now codes fail").isEqualTo(2);
    // Back to codes that nobody uses, and then they fail again: no news.
    watch(worse.plus(Duration.ofMinutes(20))).check();
    fiveOfTen(worse.plus(Duration.ofHours(1)));
    watch(worse.plus(Duration.ofHours(1))).check();
    watch(worse.plus(Duration.ofHours(23))).check();
    assertThat(alertMails("channel_down")).isEqualTo(2);
    watch(worse.plus(Duration.ofHours(24))).check();
    watch(worse.plus(Duration.ofHours(25))).check();
    assertThat(alertMails("channel_down")).as("once a day").isEqualTo(3);
    watch(worse.plus(Duration.ofHours(48))).check();
    assertThat(alertMails("channel_down")).isEqualTo(4);
  }

  @Test
  void anOutageNeverEndsAtNight() { // 20 COM-2, review I3
    long alerts = channelAlerts();
    Instant evening = NOON.plus(Duration.ofMinutes(9 * 60 + 50));
    fiveOfTen(evening);
    watch(evening).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 1);
    // 22:20 and 23:40 in India. After 22:15 no code of the service hours is left to count.
    fiveOfTen(evening.plus(Duration.ofMinutes(29)));
    signIns(evening.plus(Duration.ofMinutes(28)), 1);
    watch(evening.plus(Duration.ofMinutes(30))).check();
    signIns(evening.plus(Duration.ofMinutes(100)), 3);
    watch(evening.plus(Duration.ofMinutes(110))).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 1);
    Instant morning = NOON.plus(Duration.ofMinutes(20 * 60 + 10));
    fiveOfTen(morning);
    watch(morning).check();
    watch(morning.plus(Duration.ofMinutes(40))).check();
    assertThat(channelAlerts()).as("0 of 0 is no proof").isEqualTo(alerts + 1);
    signIns(morning.plus(Duration.ofMinutes(70)), 3);
    watch(morning.plus(Duration.ofMinutes(71))).check();
    assertThat(channelAlerts()).isEqualTo(alerts + 2);
  }

  @Test
  void anAlertThatReachedNobodyIsTriedAgain() { // 20 AC-2, review Minor 2
    jdbc.update("update account set email = null where account_type = 'admin'");
    fiveOfTen(NOON);
    watch(NOON).check();
    assertThat(alertMails("channel_down")).isZero();
    assertThat(channel("sms").path("failingSince").isNull()).isFalse();
    assertThat(channel("sms").path("state").asText()).isEqualTo("fails");
    jdbc.update("update account set email = ? where id = ?", address("late"), admin.id());
    watch(NOON.plusSeconds(60)).check();
    watch(NOON.plusSeconds(120)).check();
    assertThat(alertMails("channel_down")).isEqualTo(1);

    // Whoever was never told of the failure does not hear of its end.
    jdbc.update("delete from channel_outage");
    jdbc.update("update account set email = null where account_type = 'admin'");
    watch(NOON.plusSeconds(180)).check();
    signIns(NOON.plus(Duration.ofMinutes(30)), 3);
    jdbc.update("update account set email = ? where id = ?", address("later"), admin.id());
    watch(NOON.plus(Duration.ofMinutes(31))).check();
    assertThat(alertMails("channel_up")).isZero();
  }

  @Test
  void anAlertGoesOnlyToSomebodyWhoIsStillAnAdmin() { // review Minor 7
    String address = address("gone");
    jdbc.update("update account set email = ? where id = ?", address, admin.id());
    fiveOfTen(NOON);
    watch(NOON).check();
    jdbc.update("update account set disabled = true where id = ?", admin.id());
    sender().send();
    Map<String, Object> row =
        jdbc.queryForMap("select state, error, body from send_log where email = ?", address);
    assertThat(row.get("state")).isEqualTo("failed");
    assertThat(row.get("error"))
        .isEqualTo("The receiver is no longer an active admin with this address.");
    assertThat(row.get("body")).isNull();
    assertThat(SMTP.to(address)).isEmpty();
  }

  @Test
  void supportFindsTheFailedCodeButNotTheCode(CapturedOutput output) throws Exception { // 20 AC-3
    String phone = phone();
    doAnswer(
            call -> {
              code.set(call.getArgument(2));
              throw new SendFailure("The SMS provider answered with error 500.");
            })
        .when(sms)
        .send(anyString(), anyString(), anyString());
    assertThat(sendCode(phone).status()).isEqualTo(503);
    String failed = code.get();
    await().until(() -> found(phone).size() == 1);
    JsonNode row = found(phone).path(0);
    assertThat(row.path("state").asText()).isEqualTo("failed");
    assertThat(row.path("type").asText()).isEqualTo("sign_in_code");
    assertThat(row.path("error").asText()).isEqualTo("The SMS provider answered with error 500.");
    assertThat(row.path("receiver").asText()).endsWith(phone.substring(6)).doesNotContain(phone);

    reset(sms);
    when(sms.configured()).thenReturn(true);
    signIn();
    assertThat(sendCode(phone).status()).isEqualTo(200);
    await().until(() -> found(phone).size() == 2);
    assertThat(verify(phone).status()).isEqualTo(200);
    await().until(() -> !found(phone).path(0).path("usedAt").isNull());
    for (String secret : List.of(failed, code.get())) {
      Pattern whole = Pattern.compile("\\b" + secret + "\\b");
      String log =
          jdbc.queryForObject(
              "select string_agg(send_log::text, ' ') from send_log where phone = ?",
              String.class,
              "+91" + phone);
      assertThat(log).isNotBlank().doesNotContainPattern(whole);
      assertThat(output.toString()).doesNotContainPattern(whole);
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from staff_audit where staff_audit::text ~ ?",
                  Long.class,
                  "\\m" + secret + "\\M"))
          .isZero();
    }
    Map<String, String> filters =
        Map.of("phone", phone, "channel", "sms", "state", "failed", "type", "sign_in_code");
    assertThat(data(call("POST", SEARCH, filters, admin.token())).path("total").asInt())
        .isEqualTo(1);
    for (Map<String, String> wrong :
        List.of(
            Map.of("phone", "12"),
            Map.of("channel", "pigeon"),
            Map.of("state", "lost"),
            Map.of("page", "x"))) {
      assertThat(call("POST", SEARCH, wrong, admin.token()).status())
          .as("%s", wrong)
          .isEqualTo(400);
    }
  }

  @Test
  void aSearchForOnePersonLeavesARowWithoutTheNumber() throws Exception { // review Minor 5
    String phone = phone();
    Login customer = login("customer", phone);
    for (String typed : List.of(phone, "nobody-" + phone + "@shop.example")) {
      assertThat(call("POST", SEARCH, Map.of("phone", typed), admin.token()).status())
          .isEqualTo(200);
    }
    call("POST", SEARCH, Map.of("channel", "sms"), admin.token());
    List<Map<String, Object>> left =
        jdbc.queryForList(
            "select record_id, a::text as whole from staff_audit a"
                + " where action = 'message.search' and actor_account_id = ? order by at",
            admin.id());
    assertThat(left)
        .extracting(row -> row.get("record_id"))
        .containsExactly(customer.id().toString(), "unknown");
    assertThat(left.toString()).doesNotContain(phone).contains("phone", "email");
  }

  @Test
  void supportDoesNotSeeThatAMessageIsAboutAPrescription() throws Exception { // review Minor 5
    String phone = phone();
    UUID record = UUID.randomUUID();
    for (String type : List.of("prescription", "medicine_request", "order")) {
      jdbc.update(
          "insert into send_log (id, at, channel, type, state, phone, receiver, record_type,"
              + " record_id, ended_at) values (?, now(), 'push', ?, 'sent', ?, 'x', ?, ?, now())",
          UUID.randomUUID(),
          type,
          "+91" + phone,
          type,
          record.toString());
    }
    String support = platformStaff("support").token();
    JsonNode all = data(call("POST", SEARCH, Map.of("phone", phone), support));
    assertThat(all.path("rows"))
        .extracting(row -> row.path("type").asText())
        .containsExactlyInAnyOrder("care", "care", "order");
    assertThat(all.toString()).doesNotContain("prescription", "medicine_request");
    assertThat(all.path("rows"))
        .filteredOn(row -> "care".equals(row.path("type").asText()))
        .allSatisfy(row -> assertThat(row.path("recordId").isNull()).isTrue());
    // A filter does not tell the two apart either.
    for (String type : List.of("prescription", "medicine_request", "care")) {
      assertThat(
              data(call("POST", SEARCH, Map.of("phone", phone, "type", type), support))
                  .path("total")
                  .asInt())
          .as(type)
          .isEqualTo(2);
    }
    JsonNode whole =
        data(call("POST", SEARCH, Map.of("phone", phone, "type", "prescription"), admin.token()));
    assertThat(whole.path("total").asInt()).isEqualTo(1);
    assertThat(whole.path("rows").path(0).path("recordType").asText()).isEqualTo("prescription");
  }

  @Test
  void aSignInWorksWhenTheSendLogIsBroken() {
    doThrow(new IllegalStateException("down")).when(messages).save(any());
    String phone = phone();
    assertThat(sendCode(phone).status()).isEqualTo(200);
    assertThat(verify(phone).status()).isEqualTo(200);
    reset(messages);
    assertThat(found(phone)).isEmpty();
  }

  @Test
  void rowsGoAfter180Days() {
    sms(NOON, false, null);
    jdbc.update(
        "update send_log set at = now() - interval '181 days' where ended_at > '2099-01-01'");
    sender().purge();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from send_log where ended_at > '2099-01-01'", Long.class))
        .isZero();
  }

  // ---- ACC-14: the address for alerts

  @Test
  void anAddressCountsAfterItsCode() throws Exception { // 01 ACC-14
    String first = address("first");
    assertThat(own().path("email").isNull()).isTrue();
    assertThat(own().path("waiting").isNull()).isTrue();
    assertThat(session().path("emailConfirmed").asBoolean(true)).isFalse();
    assertThat(post(OWN, Map.of("email", first)).status()).isEqualTo(200);
    assertThat(own().path("email").isNull()).isTrue();
    assertThat(own().path("waiting").path("email").asText()).isEqualTo(first);
    assertThat(post(OWN + "/confirm", Map.of("code", "nope")).status()).isEqualTo(400);
    assertThat(post(OWN + "/confirm", Map.of()).status()).isEqualTo(400);
    assertThat(confirm(first).status()).isEqualTo(200);
    assertThat(confirm(first).status()).as("a code works once").isEqualTo(400);
    assertThat(own().path("email").asText()).isEqualTo(first);
    assertThat(session().path("emailConfirmed").asBoolean()).isTrue();
    assertThat(post(OWN, Map.of("email", first)).status()).isEqualTo(400);

    String second = address("second");
    post(OWN, Map.of("email", second));
    assertThat(own().path("email").asText()).as("the old one stays until then").isEqualTo(first);
    jdbc.update(
        "update email_confirmation set expires_at = now() where account_id = ?", admin.id());
    assertThat(own().path("waiting").isNull()).isTrue();
    assertThat(confirm(second).status()).isEqualTo(400);
    post(OWN, Map.of("email", second));
    assertThat(confirm(second).status()).isEqualTo(200);
    sender().send();
    await().until(() -> SMTP.to(first).size() == 2);
    assertThat(FakeSmtp.text(SMTP.to(first).get(1)))
        .contains("no longer to this address")
        .doesNotContain(second);
    assertThat(actions(admin.id())).contains("staff.email_set");

    await().until(() -> rows(admin.id()).size() == 4);
    Matcher last = codeIn(second);
    assertThat(rows(admin.id()).toString()).doesNotContainPattern("\\b" + last.group() + "\\b");
  }

  @Test
  void aCodeThatWasNotSentLeavesTheOlderOneAlive() throws Exception { // 01 ACC-14, review Minor 9
    String first = address("arrived");
    post(OWN, Map.of("email", first));
    SMTP.mood = Mood.HANGS_UP;
    assertThat(post(OWN, Map.of("email", address("lost"))).status()).isEqualTo(503);
    assertThat(own().path("waiting").path("email").asText()).isEqualTo(first);
    assertThat(
            jdbc.queryForList(
                "select concat(after_values ->> 'status', ' ', reason) from staff_audit"
                    + " where action = 'staff.email_set' and record_id = ? order by at",
                String.class,
                admin.id().toString()))
        .containsExactly("waiting ", "failed The mail server could not be reached.");
    SMTP.mood = Mood.WORKS;
    assertThat(confirm(first).status()).isEqualTo(200);
  }

  @Test
  void anAddressIsGuardedAgainstGuessesAndFloods() throws Exception { // 01 ACC-14
    String address = address("guard");
    for (String wrong : List.of("asha", "a@b.co\r\nBcc: c@d.co")) {
      assertThat(post(OWN, Map.of("email", wrong)).status()).isEqualTo(400);
    }
    post(OWN, Map.of("email", address));
    for (int at = 0; at < 5; at++) {
      post(OWN + "/confirm", Map.of("code", "nope"));
    }
    assertThat(confirm(address).status()).as("the right code after five wrong").isEqualTo(400);
    SMTP.mood = Mood.HANGS_UP;
    assertThat(post(OWN, Map.of("email", address)).status()).isEqualTo(503);
    SMTP.mood = Mood.WORKS;
    Reply reply = null;
    for (int at = 0; at < 4; at++) {
      reply = post(OWN, Map.of("email", address));
    }
    assertThat(reply.status()).isEqualTo(429);
    assertThat(call("GET", OWN, null, login("customer").token()).status()).isEqualTo(403);
  }

  // ---- helpers

  /** By hand, so that the lock of the scheduled job does not skip it. */
  private OutboxSender sender() {
    return new OutboxSender(messages, accounts, mail, audit, transactions, clock);
  }

  private ChannelWatch watch(Instant now) {
    return new ChannelWatch(
        messages, outages, sms, outbox, audit, transactions, new AppClock(Clock.fixed(now, INDIA)));
  }

  private static String address(String name) {
    return name + "-" + UUID.randomUUID() + "@shop.example";
  }

  /** An email in the outbox, written so long ago and due now. */
  private UUID mail(String address, UUID record, String subject, Duration ago) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into send_log (id, at, channel, type, state, email, receiver, record_type,"
            + " record_id, subject, body, next_try_at)"
            + " values (?, ?, 'email', 't', 'waiting', ?, 'x', 'pharmacy', ?, ?, 'B', now())",
        id,
        Timestamp.from(Instant.now().minus(ago)),
        address,
        record.toString(),
        subject);
    return id;
  }

  private static String subject(jakarta.mail.internet.MimeMessage mail) {
    return FakeSmtp.header(mail, "Subject");
  }

  private int end(UUID id) {
    return transactions.execute(state -> messages.fail(id, "x", Instant.now()));
  }

  private int attempts(UUID id) {
    return jdbc.queryForObject("select attempts from send_log where id = ?", Integer.class, id);
  }

  private Timestamp sentAt(UUID id) {
    return jdbc.queryForObject(
        "select ended_at from send_log where id = ? and state = 'sent'", Timestamp.class, id);
  }

  private UUID waitingShop(String email) throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    jdbc.update(
        "update pharmacy set verification_status = 'pending_admin', name = 'Care & Co', email = ?"
            + " where id = ?",
        email,
        shop);
    return shop;
  }

  private static String path(UUID shop, String action) {
    return "/pharmacy-applications/" + shop + "/" + action;
  }

  private Reply post(String path, Object body) {
    return call("POST", path, body, admin.token());
  }

  private static JsonNode data(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(200);
    return reply.body().path("data");
  }

  private List<Map<String, Object>> rows(UUID record) {
    return jdbc.queryForList("select * from send_log where record_id = ?", record.toString());
  }

  private List<String> actions(UUID record) {
    return jdbc.queryForList(
        "select action from staff_audit where record_id = ?", String.class, record.toString());
  }

  private long channelAlerts() {
    return jdbc.queryForObject(
        "select count(*) from staff_audit where action = 'channel.alert'", Long.class);
  }

  private void fiveOfTen(Instant now) {
    for (int at = 0; at < 10; at++) {
      sms(now.minusSeconds(60), at < 5, null);
    }
  }

  /** So many people got a code and signed in with it a minute later. */
  private void signIns(Instant sent, int people) {
    for (int at = 0; at < people; at++) {
      sms(sent, false, sent.plusSeconds(60));
    }
  }

  private long alertMails(String type) {
    return jdbc.queryForObject(
        "select count(*) from send_log where type = ? and record_id = 'sms' and phone = ?",
        Long.class,
        type,
        jdbc.queryForObject("select phone from account where id = ?", String.class, admin.id()));
  }

  private JsonNode channel(String name) {
    for (JsonNode channel : data(call("GET", "/api/v1/admin/channels", null, admin.token()))) {
      if (name.equals(channel.path("channel").asText())) {
        return channel;
      }
    }
    throw new IllegalStateException(name);
  }

  private JsonNode line(UUID record) {
    return data(call("POST", SEARCH, Map.of("record", record.toString()), admin.token()))
        .path("rows")
        .path(0);
  }

  private void sms(Instant ended, boolean failed, Instant used) {
    jdbc.update(
        "insert into send_log (id, at, channel, type, state, receiver, ended_at, used_at)"
            + " values (?, ?, 'sms', 'sign_in_code', ?, 'x', ?, ?)",
        UUID.randomUUID(),
        Timestamp.from(ended),
        failed ? "failed" : "sent",
        Timestamp.from(ended),
        used == null ? null : Timestamp.from(used));
  }

  private Reply sendCode(String phone) {
    return call(
        "POST",
        "/auth/otp/send",
        Map.of("phone", phone, "accountType", "customer", "purpose", "login"),
        null,
        "X-Forwarded-For",
        "203.0.113.90");
  }

  private Reply verify(String phone) {
    return call(
        "POST",
        "/auth/otp/verify",
        Map.of("phone", phone, "accountType", "customer", "purpose", "login", "code", code.get()),
        null);
  }

  private JsonNode found(String phone) {
    return data(call("POST", SEARCH, Map.of("phone", phone), admin.token())).path("rows");
  }

  private JsonNode own() {
    return data(call("GET", OWN, null, admin.token()));
  }

  private JsonNode session() throws Exception {
    return data(call(
            "POST", "/auth/refresh", Map.of("refreshToken", refreshToken(admin.id())), null))
        .path("account");
  }

  private Reply confirm(String address) {
    return post(OWN + "/confirm", Map.of("code", codeIn(address).group()));
  }

  private static Matcher codeIn(String address) {
    await().until(() -> !SMTP.to(address).isEmpty());
    List<jakarta.mail.internet.MimeMessage> mails =
        SMTP.to(address).stream()
            .filter(mail -> FakeSmtp.text(mail).contains("Your code is"))
            .toList();
    Matcher digits = Pattern.compile("\\d{6}").matcher(FakeSmtp.text(mails.get(mails.size() - 1)));
    assertThat(digits.find()).isTrue();
    return digits;
  }
}
