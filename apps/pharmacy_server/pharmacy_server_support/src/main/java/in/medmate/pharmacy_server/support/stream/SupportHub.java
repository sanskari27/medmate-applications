package in.medmate.pharmacy_server.support.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.support.access.SupportAccess;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

public final class SupportHub {

    private final ObjectMapper json;
    private final ConcurrentHashMap<String, Connection> connections = new ConcurrentHashMap<>();

    public SupportHub(ObjectMapper json) {
        this.json = json;
    }

    public void register(WebSocketSession session, AccountPrincipal principal) {
        connections.put(session.getId(), new Connection(session, principal));
    }

    public void unregister(WebSocketSession session) {
        connections.remove(session.getId());
    }

    public void caseUpdated(UUID caseId, UUID pharmacyId, UUID openedBy) {
        send("case.updated", caseId, pharmacyId, openedBy);
    }

    public void messageCreated(UUID caseId, UUID pharmacyId, UUID openedBy) {
        send("message.created", caseId, pharmacyId, openedBy);
    }

    private void send(String type, UUID caseId, UUID pharmacyId, UUID openedBy) {
        String payload;
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("type", type);
            body.put("caseId", caseId.toString());
            body.put("pharmacyId", pharmacyId == null ? null : pharmacyId.toString());
            body.put("openedBy", openedBy == null ? null : openedBy.toString());
            payload = json.writeValueAsString(body);
        } catch (IOException exception) {
            return;
        }
        for (Connection connection : connections.values()) {
            if (!SupportAccess.readCase(connection.principal, pharmacyId, openedBy)) {
                continue;
            }
            try {
                connection.session.sendMessage(new TextMessage(payload));
            } catch (IOException | IllegalStateException exception) {
                connections.remove(connection.session.getId());
            }
        }
    }

    private record Connection(WebSocketSession session, AccountPrincipal principal) {}
}
