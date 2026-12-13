package in.medmate.pharmacy.domain.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PushTokenRulesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TOKEN = "12345678901234567890";

  @Test
  void acceptsIosAndAndroidAndRejectsTheRest() throws Exception {
    new PushTokenRules();
    assertThat(PushTokenRules.prepare(JSON.readTree(body("  " + TOKEN + "  ", " android "))))
        .isEqualTo(new PushTokenRules.Prepared(TOKEN, "ANDROID"));
    assertThat(PushTokenRules.prepare(JSON.readTree(body(TOKEN, "ios"))).platform())
        .isEqualTo("IOS");
    assertThat(PushTokenRules.prepare(JSON.readTree(body("a".repeat(4096), "IOS"))).token())
        .hasSize(4096);
    assertThatThrownBy(() -> PushTokenRules.prepare(null))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(NullNode.getInstance()))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree("[]")))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree("{}")))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree("{\"token\":null}")))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree("{\"token\":20}")))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree(body("short", "ios"))))
        .hasMessage(PushTokenRules.TOKEN_INVALID);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree(body("a".repeat(4097), "ios"))))
        .hasMessage(PushTokenRules.TOKEN_INVALID);
    assertThatThrownBy(
            () -> PushTokenRules.prepare(JSON.readTree(body("1234567890 123456789", "ios"))))
        .hasMessage(PushTokenRules.TOKEN_INVALID);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree("{\"token\":\"" + TOKEN + "\"}")))
        .hasMessage(PushTokenRules.PLATFORM_REQUIRED);
    assertThatThrownBy(
            () ->
                PushTokenRules.prepare(
                    JSON.readTree("{\"token\":\"" + TOKEN + "\",\"platform\":null}")))
        .hasMessage(PushTokenRules.PLATFORM_REQUIRED);
    assertThatThrownBy(
            () ->
                PushTokenRules.prepare(
                    JSON.readTree("{\"token\":\"" + TOKEN + "\",\"platform\":1}")))
        .hasMessage(PushTokenRules.PLATFORM_REQUIRED);
    assertThatThrownBy(() -> PushTokenRules.prepare(JSON.readTree(body(TOKEN, "web"))))
        .hasMessage(PushTokenRules.PLATFORM_UNKNOWN);
  }

  @Test
  void allowsOnlyTheRouteKind() {
    UUID id = UUID.randomUUID();
    assertThat(PushTokenRules.allowed(null, AccountKind.CUSTOMER)).isFalse();
    assertThat(PushTokenRules.allowed(person(id, AccountKind.CUSTOMER, true), AccountKind.CUSTOMER))
        .isFalse();
    assertThat(PushTokenRules.allowed(person(id, AccountKind.RIDER, false), AccountKind.CUSTOMER))
        .isFalse();
    assertThat(
            PushTokenRules.allowed(person(id, AccountKind.CUSTOMER, false), AccountKind.CUSTOMER))
        .isTrue();
    assertThat(PushTokenRules.allowed(person(id, AccountKind.RIDER, false), AccountKind.RIDER))
        .isTrue();
  }

  private static Principal person(UUID id, AccountKind kind, boolean disabled) {
    return new Principal(id, kind, null, disabled, false, null, List.of(), List.of());
  }

  private static String body(String token, String platform) {
    return "{\"token\":\"" + token + "\",\"platform\":\"" + platform + "\"}";
  }
}
