package in.medmate.pharmacy.feature.messages;

import in.medmate.pharmacy.application.messages.MessageReader;
import in.medmate.pharmacy.application.messages.MessageReader.Channel;
import in.medmate.pharmacy.application.messages.MessageReader.Query;
import in.medmate.pharmacy.application.messages.MessageReader.Rows;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MessageController {

  private final MessageReader messages;

  public MessageController(MessageReader messages) {
    this.messages = messages;
  }

  /** A POST, so that no phone number stands in an address. It only writes to the audit log. */
  @PostMapping("/api/v1/admin/messages/search")
  public ResponseEntity<ApiResponse<Rows>> search(@RequestBody Query query) {
    return ResponseEntity.ok(ApiResponse.ok(messages.search(query)));
  }

  @GetMapping("/api/v1/admin/channels")
  public ResponseEntity<ApiResponse<List<Channel>>> channels() {
    return ResponseEntity.ok(ApiResponse.ok(messages.channels()));
  }
}
