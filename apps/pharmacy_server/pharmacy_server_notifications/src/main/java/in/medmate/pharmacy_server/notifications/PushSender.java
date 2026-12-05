package in.medmate.pharmacy_server.notifications;

import in.medmate.pharmacy_server.notifications.store.PushTokenStore;
import in.medmate.pharmacy_server.shared.push.PushAudience;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod", "identity-it"})
public class PushSender {

    private static final Logger log = LoggerFactory.getLogger(PushSender.class);

    private final PushTokenStore tokens;
    private final FcmClient fcm;

    public PushSender(PushTokenStore tokens, FcmClient fcm) {
        this.tokens = tokens;
        this.fcm = fcm;
    }

    public void send(PushNotice notice) {
        if (notice == null) {
            return;
        }
        if (notice.audience() == PushAudience.CUSTOMER) {
            if (notice.accountId() == null || !tokens.customerNotifications(notice.accountId())) {
                return;
            }
            deliver(notice.accountId(), "CUSTOMER", notice);
            return;
        }
        if (notice.audience() == PushAudience.RIDER) {
            if (notice.accountId() == null) {
                return;
            }
            deliver(notice.accountId(), "RIDER", notice);
            return;
        }
        for (UUID accountId : tokens.onlineRiderIds()) {
            deliver(accountId, "RIDER", notice);
        }
    }

    private void deliver(UUID accountId, String audience, PushNotice notice) {
        List<String> registered = tokens.tokens(accountId, audience);
        for (String token : registered) {
            try {
                if ("order_available".equals(notice.type()) || !notice.data().isEmpty()) {
                    fcm.send(
                            token,
                            notice.title(),
                            notice.body(),
                            notice.type(),
                            notice.subjectId(),
                            notice.data(),
                            "order_available".equals(notice.type()));
                } else {
                    fcm.send(token, notice.title(), notice.body(), notice.type(), notice.subjectId());
                }
            } catch (StalePushToken stale) {
                tokens.deleteToken(token);
            } catch (RuntimeException exception) {
                log.warn("Push failed type={} id={}", notice.type(), notice.subjectId(), exception);
            }
        }
    }
}
