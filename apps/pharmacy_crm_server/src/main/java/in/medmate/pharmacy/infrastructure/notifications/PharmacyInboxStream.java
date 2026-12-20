package in.medmate.pharmacy.infrastructure.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.notifications.InboxItem;
import in.medmate.pharmacy.application.notifications.ports.InboxStream;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// shortcut: live fanout is in-process, publish events when a second instance must see them
@Component
public class PharmacyInboxStream implements InboxStream {

  private static final long TIMEOUT_MS = 30 * 60 * 1000L;

  private final ObjectMapper json;
  private final ConcurrentHashMap<String, Connection> connections = new ConcurrentHashMap<>();

  public PharmacyInboxStream(ObjectMapper json) {
    this.json = json;
  }

  public SseEmitter open(Principal principal) {
    SseEmitter emitter = createEmitter();
    String id = UUID.randomUUID().toString();
    connections.put(id, new Connection(emitter, principal));
    emitter.onCompletion(() -> connections.remove(id));
    emitter.onTimeout(() -> connections.remove(id));
    emitter.onError(error -> connections.remove(id));
    try {
      emitter.send(SseEmitter.event().comment("ready"));
    } catch (IOException exception) {
      connections.remove(id);
    }
    return emitter;
  }

  SseEmitter createEmitter() {
    return new SseEmitter(TIMEOUT_MS);
  }

  public void heartbeat() {
    for (Map.Entry<String, Connection> entry : connections.entrySet()) {
      try {
        entry.getValue().emitter.send(SseEmitter.event().comment("ping"));
      } catch (IOException | IllegalStateException exception) {
        connections.remove(entry.getKey());
      }
    }
  }

  @Override
  public void created(InboxItem item) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", "notification.created");
    body.put("notification", payload(item));
    send(item.pharmacyId(), item.type(), body);
  }

  @Override
  public void cleared(UUID pharmacyId, List<UUID> ids, boolean all) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", "notification.cleared");
    body.put("all", all);
    body.put("ids", ids.stream().map(UUID::toString).toList());
    send(pharmacyId, null, body);
  }

  private void send(UUID pharmacyId, String noticeType, Map<String, Object> body) {
    String payload;
    try {
      payload = json.writeValueAsString(body);
    } catch (IOException exception) {
      return;
    }
    for (Map.Entry<String, Connection> entry : connections.entrySet()) {
      Connection connection = entry.getValue();
      if (!pharmacyId.equals(connection.principal.pharmacyId())) {
        continue;
      }
      if (noticeType != null && !InboxRules.visible(connection.principal, noticeType)) {
        continue;
      }
      try {
        connection.emitter.send(SseEmitter.event().data(payload));
      } catch (IOException | IllegalStateException exception) {
        connections.remove(entry.getKey());
      }
    }
  }

  private static Map<String, Object> payload(InboxItem item) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("id", item.id().toString());
    row.put("type", item.type());
    row.put("title", item.title());
    row.put("body", item.body());
    row.put("subjectId", item.subjectId());
    row.put("href", item.href());
    row.put("createdAt", item.createdAt().toString());
    return row;
  }

  private record Connection(SseEmitter emitter, Principal principal) {}
}
