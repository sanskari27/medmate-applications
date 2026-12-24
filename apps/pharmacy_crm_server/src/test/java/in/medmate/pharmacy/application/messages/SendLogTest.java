package in.medmate.pharmacy.application.messages;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.OutboundNotes;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class SendLogTest {

  private static final String PHONE = "+919800011122";

  private final SentMessageRepository messages = mock(SentMessageRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final List<Runnable> jobs = new ArrayList<>();
  private final SendLog log =
      new SendLog(messages, accounts, jobs::add, new AppClock("Asia/Kolkata"));
  private final SmsSender sms = mock(SmsSender.class);
  private final OutboundNotes notes = new OutboundNotes(sms, log);

  @Test
  void theSignInDoesNotWaitForTheRowOrFailWithIt(CapturedOutput output) {
    when(sms.configured()).thenReturn(true);
    when(messages.save(any())).thenThrow(new IllegalStateException("row with " + PHONE));
    notes.otp(PHONE, "customer", "login", "482913");
    notes.otpUsed(PHONE, "customer", "login");
    verify(messages, never()).save(any());
    assertThat(jobs).hasSize(2);
    assertThatCode(() -> jobs.get(0).run()).doesNotThrowAnyException();
    assertThat(output).contains("IllegalStateException").doesNotContain("98000");
  }

  @Test
  void theAnswerOfTheProviderDecidesAndTheCodeStaysOut(CapturedOutput output) {
    when(sms.configured()).thenReturn(true);
    notes.otp(PHONE, "customer", "login", "482913");
    doThrow(new SendFailure("The SMS provider answered with error 500."))
        .when(sms)
        .send(PHONE, "signup", "482913");
    doThrow(new IllegalStateException("482913 is your code"))
        .when(sms)
        .send(PHONE, "pin_reset", "482913");
    for (String purpose : List.of("signup", "pin_reset")) {
      assertThatThrownBy(() -> notes.otp(PHONE, "customer", purpose, "482913"))
          .hasMessage("OTP could not be sent.")
          .hasNoCause();
    }
    when(sms.configured()).thenReturn(false);
    notes.otp(PHONE, "customer", "login", "482913");
    assertThat(rows())
        .extracting(SentMessage::getState, SentMessage::getError)
        .containsExactly(
            tuple("sent", null),
            tuple("failed", "The SMS provider answered with error 500."),
            tuple("failed", "The SMS could not be sent."),
            tuple("failed", "SMS is not set up."));
    assertThat(output).contains("SMS provider answered").doesNotContain("482913", PHONE);
  }

  @Test
  void aPushMessagePointsToItsRecord() {
    for (String type : List.of("order", "order_available", "rider_verification")) {
      log.push(
          new Notice(UUID.randomUUID(), Audience.RIDER, type, "Title", "Body", "subject-1"), null);
    }
    assertThat(rows())
        .allSatisfy(
            row -> {
              assertThat(row.getChannel()).isEqualTo("push");
              assertThat(row.getAccountType()).isEqualTo("rider");
              assertThat(row.getRecordType()).isNotBlank();
              assertThat(row.getSubject()).isNull();
            });
  }

  private List<SentMessage> rows() {
    jobs.forEach(Runnable::run);
    jobs.clear();
    ArgumentCaptor<SentMessage> saved = ArgumentCaptor.forClass(SentMessage.class);
    verify(messages, atLeastOnce()).save(saved.capture());
    return saved.getAllValues();
  }
}
