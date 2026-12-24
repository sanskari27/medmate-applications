package in.medmate.pharmacy.application.messages;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.domain.messages.SentMessage;
import in.medmate.pharmacy.domain.messages.SentMessage.To;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository.Due;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(OutputCaptureExtension.class)
class OutboxSenderTest {

  private static final Instant NOW = Instant.parse("2026-12-24T06:30:00Z");

  private final SentMessageRepository messages = mock(SentMessageRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final MailSender mail = mock(MailSender.class);
  private final StaffAudit audit = mock(StaffAudit.class);
  private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
  private final AtomicInteger open = new AtomicInteger();
  private final OutboxSender sender =
      new OutboxSender(
          messages,
          accounts,
          mail,
          audit,
          new TransactionTemplate(manager),
          new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  @BeforeEach
  void countTransactions() {
    when(manager.getTransaction(any()))
        .thenAnswer(
            call -> {
              open.incrementAndGet();
              return new SimpleTransactionStatus();
            });
    doAnswer(call -> open.decrementAndGet()).when(manager).commit(any());
  }

  private SentMessage waiting(String address, Instant at) {
    SentMessage row =
        SentMessage.email(
            "application_rejected", new To(null, null, address, "pharmacy", "1"), "S", "B", at);
    when(messages.findById(row.getId())).thenReturn(Optional.of(row));
    when(messages.claim(eq(row.getId()), anyInt(), any(), any(), any())).thenReturn(1);
    return row;
  }

  private static Due due(UUID id) {
    Due due = mock(Due.class);
    when(due.getId()).thenReturn(id);
    when(due.getAt()).thenReturn(NOW);
    return due;
  }

  @Test
  void oneBadRowDoesNotStopTheOthersAndNoTransactionIsOpenDuringTheCall(CapturedOutput output) {
    SentMessage taken = waiting("taken@shop.in", NOW);
    SentMessage bad = waiting("bad@shop.in", NOW);
    SentMessage good = waiting("good@shop.in", NOW);
    // The database did not answer for this one. That is no reason to end it.
    UUID gone = UUID.randomUUID();
    when(messages.findById(gone)).thenThrow(new DataAccessResourceFailureException("down"));
    when(mail.configured()).thenReturn(true);
    List<Due> list = List.of(due(taken.getId()), due(gone), due(bad.getId()), due(good.getId()));
    when(messages.due(any(), any(), any())).thenReturn(list);
    when(messages.claim(eq(taken.getId()), anyInt(), any(), any(), any())).thenReturn(0);
    doThrow(new IllegalStateException("bad@shop.in"))
        .when(mail)
        .send(eq(bad.getId()), any(), any(), any());
    doAnswer(
            call -> {
              assertThat(open).hasValue(0);
              return null;
            })
        .when(mail)
        .send(eq(good.getId()), any(), any(), any());
    sender.send();
    verify(mail, never()).send(eq(taken.getId()), any(), any(), any());
    assertThat(good.getState()).isEqualTo("sent");
    assertThat(bad.getState()).isEqualTo("waiting");
    verify(messages, never()).fail(any(), any(), any());
    assertThat(output).doesNotContain("bad@shop.in");
  }

  @Test
  void anAlertThatAnotherServerEndedIsNotRecordedTwice() {
    SentMessage alert =
        SentMessage.email(
            "channel_down",
            new To(null, "admin", "gone@medmate.in", "channel", "sms"),
            "S",
            "B",
            NOW);
    when(messages.findById(alert.getId())).thenReturn(Optional.of(alert));
    List<Due> list = List.of(due(alert.getId()));
    when(messages.due(any(), any(), any())).thenReturn(list);
    sender.send();
    verify(messages).fail(eq(alert.getId()), any(), eq(NOW));
    verify(audit, never()).system(any());
    verify(mail, never()).send(any(), any(), any(), any());
  }

  @Test
  void withoutAMailAccountAnEmailWaitsADayAndThenFails() {
    SentMessage old = waiting("old@shop.in", NOW.minus(Duration.ofHours(24)));
    List<Due> list = List.of(due(old.getId()));
    when(messages.due(any(), any(), any())).thenReturn(list);
    sender.send();
    verify(mail, never()).send(any(), any(), any(), any());
    assertThat(old.getState()).isEqualTo("failed");
    assertThat(old.getError()).isEqualTo("Email is not set up.");
    verify(audit).system(any());
  }
}
