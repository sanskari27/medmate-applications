package in.medmate.pharmacy_server.notifications;

import java.util.Map;

public interface FcmClient {

    void send(String token, String title, String body, String type, String subjectId);

    void send(
            String token,
            String title,
            String body,
            String type,
            String subjectId,
            Map<String, String> data,
            boolean highPriority);
}
