package in.medmate.pharmacy_server.notifications;

import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile({"local", "prod", "identity-it"})
public class PushDispatch {

    private static final Logger log = LoggerFactory.getLogger(PushDispatch.class);

    private final PushSender sender;
    private final Executor pushExecutor;

    public PushDispatch(PushSender sender, @Qualifier("pushExecutor") Executor pushExecutor) {
        this.sender = sender;
        this.pushExecutor = pushExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(PushNotice notice) {
        try {
            pushExecutor.execute(() -> sender.send(notice));
        } catch (RuntimeException exception) {
            log.warn("Push was not queued type={}", notice.type(), exception);
        }
    }
}
