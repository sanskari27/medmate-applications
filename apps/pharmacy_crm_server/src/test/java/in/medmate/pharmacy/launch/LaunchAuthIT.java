package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import in.medmate.pharmacy.application.identity.ports.SmsSender;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class LaunchAuthIT extends LaunchIT {

  @MockitoBean private SmsSender sms;

  private final AtomicReference<String> code = new AtomicReference<>();
  private final AtomicBoolean sentInsideTransaction = new AtomicBoolean();

  @BeforeEach
  void captureCodes() {
    doAnswer(
            call -> {
              code.set(call.getArgument(2));
              sentInsideTransaction.set(
                  TransactionSynchronizationManager.isActualTransactionActive());
              return null;
            })
        .when(sms)
        .send(anyString(), anyString(), anyString());
  }

  private Reply send(String phone, String forwarded) {
    return call(
        "POST",
        "/auth/otp/send",
        Map.of("phone", phone, "accountType", "customer", "purpose", "login"),
        null,
        "X-Forwarded-For",
        forwarded);
  }

  private Reply verify(String phone, String otp) {
    return call(
        "POST",
        "/auth/otp/verify",
        Map.of("phone", phone, "accountType", "customer", "purpose", "login", "code", otp),
        null);
  }

  @Test
  void eachClientBehindTheProxyHasItsOwnSendLimit() {
    assertThat(send(phone(), "203.0.113.71").status()).isEqualTo(200);
    assertThat(send(phone(), "203.0.113.72").status()).isEqualTo(200);
    assertThat(
            jdbc.queryForList(
                "select scope_key from otp_dispatch where scope_key like 'ip:203.0.113.7%'",
                String.class))
        .containsExactlyInAnyOrder("ip:203.0.113.71", "ip:203.0.113.72");
  }

  @Test
  void parallelSendsStopAtTheLimit() throws Exception {
    String phone = phone();
    List<Reply> replies = together(12, () -> send(phone, "203.0.113.80"));
    assertThat(count(replies, 200)).isEqualTo(5);
    assertThat(count(replies, 429)).isEqualTo(7);
  }

  @Test
  void theCodeIsSentAfterTheTransactionEnds() {
    assertThat(send(phone(), "203.0.113.81").status()).isEqualTo(200);
    assertThat(sentInsideTransaction).isFalse();
  }

  @Test
  void aNewCodeWorksAfterFiveWrongOnes() {
    String phone = phone();
    send(phone, "203.0.113.82");
    String wrong = code.get().equals("000000") ? "000001" : "000000";
    for (int at = 0; at < 6; at++) {
      assertThat(verify(phone, wrong).status()).isEqualTo(401);
    }
    assertThat(verify(phone, code.get()).status()).isEqualTo(401);
    send(phone, "203.0.113.82");
    assertThat(verify(phone, code.get()).status()).isEqualTo(200);
  }

  @Test
  void parallelWrongCodesAreAllCounted() throws Exception {
    String phone = phone();
    send(phone, "203.0.113.83");
    String wrong = code.get().equals("000000") ? "000001" : "000000";
    together(30, () -> verify(phone, wrong));
    assertThat(
            jdbc.queryForObject(
                "select attempts from otp_challenge where phone = ?", Integer.class, "+91" + phone))
        .isEqualTo(5);
  }

  @Test
  void parallelPinGuessesStopAtTheLimit() throws Exception {
    String phone = phone();
    Login owner = login("pharmacy", phone);
    pharmacy(owner.id());
    jdbc.update(
        "insert into pin_credential (account_id, pin_hash, updated_at) values (?, ?, now())",
        owner.id(),
        new BCryptPasswordEncoder().encode("7391"));
    Map<String, String> guess = Map.of("phone", phone, "accountType", "pharmacy", "pin", "0000");
    together(40, () -> call("POST", "/auth/pin", guess, null));
    assertThat(failures(owner.id())).isEqualTo(5);
    Map<String, String> right = Map.of("phone", phone, "accountType", "pharmacy", "pin", "7391");
    assertThat(call("POST", "/auth/pin", right, null).status()).isEqualTo(401);

    jdbc.update(
        "update pin_credential set locked_until = now() - interval '1 second' where account_id = ?",
        owner.id());
    call("POST", "/auth/pin", guess, null);
    assertThat(failures(owner.id())).isEqualTo(1);
    assertThat(call("POST", "/auth/pin", right, null).status()).isEqualTo(200);
  }

  @Test
  void replayingAnOldRefreshTokenEndsThatSession() throws Exception {
    Login customer = login("customer");
    String first = refreshToken(customer.id());
    Reply next = call("POST", "/auth/refresh", Map.of("refreshToken", first), null);
    String second = next.body().path("data").path("refreshToken").asText();
    // A second tab that raced the first one is not an attack.
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", first), null).status())
        .isEqualTo(401);
    Reply third = call("POST", "/auth/refresh", Map.of("refreshToken", second), null);
    assertThat(third.status()).isEqualTo(200);

    String other = refreshToken(customer.id());
    jdbc.update(
        "update refresh_session set revoked_at = now() - interval '5 minutes'"
            + " where account_id = ? and revoked",
        customer.id());
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", first), null).status())
        .isEqualTo(401);
    String live = third.body().path("data").path("refreshToken").asText();
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", live), null).status())
        .isEqualTo(401);
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", other), null).status())
        .isEqualTo(200);
  }

  @Test
  void aNewPinSignsOutEveryOtherDevice() throws Exception {
    Login owner = login("pharmacy");
    pharmacy(owner.id());
    String other = refreshToken(owner.id());
    String mine = refreshToken(owner.id());
    assertThat(
            call(
                    "POST",
                    "/auth/pin/set",
                    Map.of("pin", "7391", "refreshToken", mine),
                    owner.token())
                .status())
        .isEqualTo(200);
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", other), null).status())
        .isEqualTo(401);
    assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", mine), null).status())
        .isEqualTo(200);
  }

  /** 01 AC-11: without a token in the settings there is no route, whatever somebody sends. */
  @Test
  void withoutATokenThereIsNoBootstrapRoute() {
    for (String sent : List.of("Bearer ", "Bearer x")) {
      Reply reply =
          call(
              "POST",
              "/auth/admin-bootstrap",
              Map.of("phone", phone()),
              null,
              "Authorization",
              sent);
      assertThat(reply.status()).isEqualTo(404);
      assertThat(reply.body().path("message").asText()).isEqualTo("That address does not exist.");
    }
  }

  private int failures(UUID accountId) {
    return jdbc.queryForObject(
        "select failed_attempts from pin_credential where account_id = ?",
        Integer.class,
        accountId);
  }
}
