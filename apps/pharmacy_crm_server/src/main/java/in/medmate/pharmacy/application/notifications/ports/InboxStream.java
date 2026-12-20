package in.medmate.pharmacy.application.notifications.ports;

import in.medmate.pharmacy.application.notifications.InboxItem;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface InboxStream {

  SseEmitter open(Principal principal);

  void created(InboxItem item);

  void cleared(UUID pharmacyId, List<UUID> ids, boolean all);
}
