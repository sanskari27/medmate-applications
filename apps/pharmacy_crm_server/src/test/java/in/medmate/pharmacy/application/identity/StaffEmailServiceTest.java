package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** LaunchMessagesIT holds the way that works. */
class StaffEmailServiceTest {

  private final MailSender mail = mock(MailSender.class);
  private final StaffEmailService emails =
      new StaffEmailService(null, null, null, null, mail, null, null, null, null, null);

  @AfterEach
  void signOut() {
    CurrentPrincipal.clear();
  }

  @Test
  void withoutAMailAccountThePersonHearsItAtOnce() { // 01 ACC-14
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.ADMIN, null));
    assertThatThrownBy(() -> emails.ask("asha@shop.in"))
        .hasMessage("Email is not set up yet. No code was sent.");
    verify(mail, never()).send(any(), any(), any(), any());
  }

  @Test
  void aDisabledPersonHasNoPage() {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> emails.ask("asha@shop.in"))
        .hasMessage("This page is for MedMate staff.");
  }
}
