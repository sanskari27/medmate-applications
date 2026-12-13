package in.medmate.pharmacy.application.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import in.medmate.pharmacy.domain.care.CareReminder;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.infrastructure.notifications.LoggingFcm;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class PushNoticesTest {

  private static final Instant RUN_AT = Instant.parse("2026-12-13T04:30:00Z");

  private final CustomerProfileService profiles = mock(CustomerProfileService.class);
  private final UUID accountId = UUID.randomUUID();

  @AfterEach
  void clear() {
    MDC.clear();
  }

  @Test
  void missingCredentialDoesNotMarkTheReminderAndOptOutIsSkipped() {
    Notice notice = reminder(accountId);
    when(profiles.allowsPush(accountId)).thenReturn(true);
    PushNotices notices = new PushNotices(profiles, new LoggingFcm(""), job -> job.run());
    CareReminder reminder = CareReminder.queue(accountId, UUID.randomUUID(), RUN_AT);
    assertThatCode(
            () -> {
              if (notices.send(notice)) {
                reminder.markSent(RUN_AT);
              }
            })
        .doesNotThrowAnyException();
    assertThat(reminder.getSentAt()).isNull();

    PushNotices logged = new PushNotices(profiles, new LoggingFcm("{ }"), job -> job.run());
    CareReminder third = CareReminder.queue(accountId, UUID.randomUUID(), RUN_AT);
    if (logged.send(notice)) {
      third.markSent(RUN_AT);
    }
    assertThat(third.getSentAt()).isNull();

    Fcm live = mock(Fcm.class);
    when(live.configured()).thenReturn(true);
    when(profiles.allowsPush(accountId)).thenReturn(false);
    PushNotices opted = new PushNotices(profiles, live, job -> job.run());
    CareReminder second = CareReminder.queue(accountId, UUID.randomUUID(), RUN_AT);
    if (opted.send(notice)) {
      second.markSent(RUN_AT);
    }
    assertThat(second.getSentAt()).isNull();
    verify(live, never()).send(org.mockito.ArgumentMatchers.any());
    verify(live, never()).configured();
  }

  @Test
  void anAcceptedSendCopiesTheLoggingContext() {
    Notice notice = reminder(accountId);
    AtomicReference<String> during = new AtomicReference<>();
    Fcm fcm =
        new Fcm() {
          @Override
          public boolean configured() {
            return true;
          }

          @Override
          public boolean send(Notice sent) {
            during.set(MDC.get("request_id") + "|" + MDC.get("account_id"));
            return true;
          }
        };
    when(profiles.allowsPush(accountId)).thenReturn(true);
    MDC.put("request_id", "req-1");
    MDC.put("account_id", accountId.toString());
    PushNotices notices = new PushNotices(profiles, fcm, job -> job.run());
    assertThat(notices.send(notice)).isTrue();
    assertThat(during.get()).isEqualTo("req-1|" + accountId);
    assertThat(MDC.get("request_id")).isEqualTo("req-1");
  }

  @Test
  void aRiderNoticeSkipsPrivacyAndAFailedSendDoesNotEscape() {
    Fcm fcm = mock(Fcm.class);
    when(fcm.configured()).thenReturn(true);
    when(fcm.send(org.mockito.ArgumentMatchers.any())).thenReturn(true);
    PushNotices notices = new PushNotices(profiles, fcm, job -> job.run());
    Notice rider =
        new Notice(
            accountId, Audience.RIDER, "rider_verification", "You're approved", "ok", "rider-1");
    assertThat(notices.send(rider)).isTrue();
    verify(profiles, never()).allowsPush(accountId);
    verify(fcm).send(rider);

    Fcm failing =
        new Fcm() {
          @Override
          public boolean configured() {
            return true;
          }

          @Override
          public boolean send(Notice sent) {
            throw new IllegalStateException("down");
          }
        };
    when(profiles.allowsPush(accountId)).thenReturn(true);
    PushNotices customer = new PushNotices(profiles, failing, job -> job.run());
    assertThat(customer.send(reminder(accountId))).isFalse();
  }

  private static Notice reminder(UUID accountId) {
    return new Notice(
        accountId,
        Audience.CUSTOMER,
        "care_reminder",
        "Time for your medicine",
        "A dose is due.",
        accountId.toString());
  }
}
