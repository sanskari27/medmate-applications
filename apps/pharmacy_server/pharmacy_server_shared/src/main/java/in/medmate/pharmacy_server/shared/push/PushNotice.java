package in.medmate.pharmacy_server.shared.push;

import java.util.Map;
import java.util.UUID;

/** A push to send after the surrounding transaction commits. */
public record PushNotice(
        UUID accountId,
        PushAudience audience,
        String title,
        String body,
        String type,
        String subjectId,
        Map<String, String> data) {

    public PushNotice {
        data = data == null ? Map.of() : Map.copyOf(data);
    }

    public PushNotice(UUID accountId, PushAudience audience, String title, String body, String type, String subjectId) {
        this(accountId, audience, title, body, type, subjectId, Map.of());
    }
}
