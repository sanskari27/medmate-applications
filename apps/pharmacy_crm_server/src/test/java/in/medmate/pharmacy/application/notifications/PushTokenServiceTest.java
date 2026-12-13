package in.medmate.pharmacy.application.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.notifications.DevicePushToken;
import in.medmate.pharmacy.domain.notifications.PushTokenRules;
import in.medmate.pharmacy.persistence.notifications.DevicePushTokenRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PushTokenServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TOKEN = "12345678901234567890";

  private final DevicePushTokenRepository tokens = mock(DevicePushTokenRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final PushTokenService service = new PushTokenService(tokens, clock);
  private final UUID accountId = UUID.randomUUID();

  @BeforeEach
  void signIn() {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(tokens.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void saveInsertsThenReplacesTheSamePlatform() throws Exception {
    when(tokens.findByAccountIdAndPlatform(accountId, "ANDROID")).thenReturn(Optional.empty());
    service.save(AccountKind.CUSTOMER, JSON.readTree(body("  " + TOKEN + "  ", "android")));
    ArgumentCaptor<DevicePushToken> saved = ArgumentCaptor.forClass(DevicePushToken.class);
    verify(tokens).save(saved.capture());
    DevicePushToken created = saved.getValue();
    assertThat(created.getAccountId()).isEqualTo(accountId);
    assertThat(created.getAudience()).isEqualTo("CUSTOMER");
    assertThat(created.getPlatform()).isEqualTo("ANDROID");
    assertThat(created.getToken()).isEqualTo(TOKEN);

    when(tokens.findByAccountIdAndPlatform(accountId, "ANDROID")).thenReturn(Optional.of(created));
    service.save(
        AccountKind.CUSTOMER, JSON.readTree(body("abcdefghijklmnopqrstuvwxyz", "ANDROID")));
    assertThat(created.getToken()).isEqualTo("abcdefghijklmnopqrstuvwxyz");
    verify(tokens).save(any());
  }

  @Test
  void riderSaveAndDeleteUseTheRiderAudience() throws Exception {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    when(tokens.findByAccountIdAndPlatform(accountId, "IOS")).thenReturn(Optional.empty());
    service.save(AccountKind.RIDER, JSON.readTree(body(TOKEN, "ios")));
    ArgumentCaptor<DevicePushToken> saved = ArgumentCaptor.forClass(DevicePushToken.class);
    verify(tokens).save(saved.capture());
    assertThat(saved.getValue().getAudience()).isEqualTo("RIDER");
    assertThat(saved.getValue().getPlatform()).isEqualTo("IOS");
    service.delete(AccountKind.RIDER, JSON.readTree(body(TOKEN, "ios")));
    verify(tokens)
        .deleteByAccountIdAndAudienceAndPlatformAndToken(accountId, "RIDER", "IOS", TOKEN);
  }

  @Test
  void deleteRemovesTheCustomerRow() throws Exception {
    service.delete(AccountKind.CUSTOMER, JSON.readTree(body(TOKEN, "android")));
    verify(tokens)
        .deleteByAccountIdAndAudienceAndPlatformAndToken(accountId, "CUSTOMER", "ANDROID", TOKEN);
    verify(tokens, never()).save(any());
  }

  @Test
  void wrongKindDisabledAndBadBodyAreRejected() {
    assertThatThrownBy(() -> service.save(AccountKind.RIDER, JSON.readTree(body(TOKEN, "ios"))))
        .hasMessage(PushTokenRules.DENIED);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.save(AccountKind.CUSTOMER, JSON.readTree(body(TOKEN, "ios"))))
        .hasMessage(PushTokenRules.DENIED);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> service.delete(AccountKind.CUSTOMER, null))
        .hasMessage(PushTokenRules.TOKEN_REQUIRED);
  }

  private static String body(String token, String platform) {
    return "{\"token\":\"" + token + "\",\"platform\":\"" + platform + "\"}";
  }
}
