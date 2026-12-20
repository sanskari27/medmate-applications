package in.medmate.pharmacy.feature.notifications;

import in.medmate.pharmacy.application.notifications.InboxList;
import in.medmate.pharmacy.application.notifications.PharmacyInboxService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class PharmacyNotificationController {

  private final PharmacyInboxService inbox;

  public PharmacyNotificationController(PharmacyInboxService inbox) {
    this.inbox = inbox;
  }

  @GetMapping("/pharmacy/notifications")
  public ResponseEntity<ApiResponse<InboxList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(inbox.list()));
  }

  @DeleteMapping("/pharmacy/notifications/{id}")
  public ResponseEntity<ApiResponse<Void>> clear(@PathVariable UUID id) {
    inbox.clear(id);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @DeleteMapping("/pharmacy/notifications")
  public ResponseEntity<ApiResponse<Void>> clearAll() {
    inbox.clearAll();
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @GetMapping(
      value = "/pharmacy/notifications/stream",
      produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter stream() {
    return inbox.open();
  }
}
