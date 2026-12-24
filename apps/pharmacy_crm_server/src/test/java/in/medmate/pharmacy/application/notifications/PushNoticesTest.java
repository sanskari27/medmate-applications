package in.medmate.pharmacy.application.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.messages.SendLog;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.notifications.DevicePushToken;
import in.medmate.pharmacy.persistence.notifications.DevicePushTokenRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class PushNoticesTest {

  private final CustomerProfileService profiles = mock(CustomerProfileService.class);
  private final DevicePushTokenRepository tokens = mock(DevicePushTokenRepository.class);
  private final Fcm fcm = mock(Fcm.class);
  private final SendLog sendLog = mock(SendLog.class);
  private final PushNotices notices =
      new PushNotices(profiles, tokens, fcm, Runnable::run, sendLog);
  private final UUID accountId = UUID.randomUUID();

  @AfterEach
  void clear() {
    MDC.clear();
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void everyDeviceGetsTheMessageAndADeadOneIsForgotten() {
    DevicePushToken broken = device("broken");
    DevicePushToken gone = device("gone");
    DevicePushToken good = device("good");
    Notice notice = notice(Audience.RIDER);
    when(fcm.configured()).thenReturn(true);
    when(tokens.findByAccountIdAndAudience(accountId, "RIDER"))
        .thenReturn(List.of(broken, gone, good));
    when(fcm.send(notice, "broken")).thenThrow(new IllegalStateException("down"));
    when(fcm.send(notice, "gone")).thenReturn(false);
    when(fcm.send(notice, "good")).thenReturn(true);
    notices.send(notice);
    verify(tokens).delete(gone);
    verify(tokens, never()).delete(good);
    verify(tokens, never()).delete(broken);
    verify(sendLog).push(notice, null);
    verify(sendLog).push(notice, "The app is no longer on this phone.");
    verify(sendLog).push(notice, "Firebase did not take the message.");
    verify(profiles, never()).allowsPush(any());
  }

  @Test
  void aCustomerWhoSaidNoGetsNothing() {
    Notice notice = notice(Audience.CUSTOMER);
    notices.send(notice);
    verify(profiles, never()).allowsPush(any());
    when(fcm.configured()).thenReturn(true);
    notices.send(notice);
    verify(tokens, never()).findByAccountIdAndAudience(any(), any());
    when(profiles.allowsPush(accountId)).thenReturn(true);
    notices.send(notice);
    verify(tokens).findByAccountIdAndAudience(accountId, "CUSTOMER");
  }

  @Test
  void theMessageWaitsForTheCommitAndKeepsTheRequestId() {
    List<String> seen = new ArrayList<>();
    when(fcm.configured()).thenReturn(true);
    when(tokens.findByAccountIdAndAudience(accountId, "RIDER"))
        .thenAnswer(
            call -> {
              seen.add(MDC.get("request_id"));
              return List.of();
            });
    MDC.put("request_id", "req-1");
    TransactionSynchronizationManager.initSynchronization();
    notices.send(notice(Audience.RIDER));
    assertThat(seen).isEmpty();
    TransactionSynchronizationManager.getSynchronizations()
        .forEach(TransactionSynchronization::afterCommit);
    assertThat(seen).containsExactly("req-1");
  }

  private DevicePushToken device(String token) {
    return DevicePushToken.create(accountId, "RIDER", "ANDROID", token, Instant.EPOCH);
  }

  private Notice notice(Audience audience) {
    return new Notice(accountId, audience, "order", "Order update", "On the way", "order-1");
  }
}
