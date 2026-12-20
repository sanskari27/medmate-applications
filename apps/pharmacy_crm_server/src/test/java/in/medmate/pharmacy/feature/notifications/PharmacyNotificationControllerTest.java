package in.medmate.pharmacy.feature.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.notifications.InboxList;
import in.medmate.pharmacy.application.notifications.PharmacyInboxService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class PharmacyNotificationControllerTest {

  private final PharmacyInboxService inbox = mock(PharmacyInboxService.class);
  private final PharmacyNotificationController controller =
      new PharmacyNotificationController(inbox);

  @Test
  void routesDelegateToTheInbox() {
    when(inbox.list()).thenReturn(new InboxList(List.of()));
    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    UUID id = UUID.randomUUID();
    assertThat(controller.clear(id).getBody().success()).isTrue();
    verify(inbox).clear(id);
    assertThat(controller.clearAll().getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(inbox).clearAll();
    SseEmitter emitter = new SseEmitter();
    when(inbox.open()).thenReturn(emitter);
    assertThat(controller.stream()).isSameAs(emitter);
  }
}
