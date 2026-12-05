package in.medmate.pharmacy_server.notifications;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Used when no FCM service-account JSON is configured. */
public final class LoggingFcmClient implements FcmClient {

    private static final Logger log = LoggerFactory.getLogger(LoggingFcmClient.class);

    @Override
    public void send(String token, String title, String body, String type, String subjectId) {
        send(token, title, body, type, subjectId, Map.of(), false);
    }

    @Override
    public void send(
            String token,
            String title,
            String body,
            String type,
            String subjectId,
            Map<String, String> data,
            boolean highPriority) {
        log.info("Push not sent (FCM is off) type={} id={} title={}", type, subjectId, title);
    }
}
