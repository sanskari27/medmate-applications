package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.notifications.ports.PushWorker;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.notifications.DevicePushToken;
import in.medmate.pharmacy.persistence.notifications.DevicePushTokenRepository;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class PushNotices implements Notices {

  private static final Logger log = LoggerFactory.getLogger(PushNotices.class);

  private final CustomerProfileService profiles;
  private final DevicePushTokenRepository tokens;
  private final Fcm fcm;
  private final PushWorker worker;

  public PushNotices(
      CustomerProfileService profiles,
      DevicePushTokenRepository tokens,
      Fcm fcm,
      PushWorker worker) {
    this.profiles = profiles;
    this.tokens = tokens;
    this.fcm = fcm;
    this.worker = worker;
  }

  @Override
  public void send(Notice notice) {
    if (!fcm.configured()) {
      return;
    }
    Map<String, String> context = MDC.getCopyOfContextMap();
    Runnable job = () -> worker.execute(() -> deliver(notice, context));
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              job.run();
            }
          });
      return;
    }
    job.run();
  }

  /** Runs on its own thread, so the context of the request is copied in. */
  private void deliver(Notice notice, Map<String, String> context) {
    if (context != null) {
      MDC.setContextMap(context);
    }
    try {
      if (notice.audience() == Audience.CUSTOMER && !profiles.allowsPush(notice.accountId())) {
        return;
      }
      for (DevicePushToken device :
          tokens.findByAccountIdAndAudience(notice.accountId(), notice.audience().name())) {
        deliver(notice, device);
      }
    } finally {
      MDC.clear();
    }
  }

  private void deliver(Notice notice, DevicePushToken device) {
    try {
      if (!fcm.send(notice, device.getToken())) {
        tokens.delete(device);
      }
    } catch (RuntimeException exception) {
      log.warn("Push failed type={} id={}", notice.type(), notice.subjectId(), exception);
    }
  }
}
