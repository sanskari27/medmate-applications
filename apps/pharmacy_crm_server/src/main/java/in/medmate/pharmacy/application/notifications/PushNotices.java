package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.notifications.ports.PushWorker;
import in.medmate.pharmacy.domain.notifications.Audience;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

@Service
public class PushNotices implements Notices {

  private static final Logger log = LoggerFactory.getLogger(PushNotices.class);

  private final CustomerProfileService profiles;
  private final Fcm fcm;
  private final PushWorker worker;

  public PushNotices(CustomerProfileService profiles, Fcm fcm, PushWorker worker) {
    this.profiles = profiles;
    this.fcm = fcm;
    this.worker = worker;
  }

  @Override
  public boolean send(Notice notice) {
    if (notice.audience() == Audience.CUSTOMER && !profiles.allowsPush(notice.accountId())) {
      return false;
    }
    if (!fcm.configured()) {
      return false;
    }
    boolean[] accepted = {false};
    run(capture(), () -> accepted[0] = deliver(notice));
    return accepted[0];
  }

  private boolean deliver(Notice notice) {
    try {
      return fcm.send(notice);
    } catch (RuntimeException ex) {
      log.warn("Push failed type={} id={}", notice.type(), notice.subjectId(), ex);
      return false;
    }
  }

  private static Map<String, String> capture() {
    Map<String, String> context = new HashMap<>();
    context.put("request_id", MDC.get("request_id"));
    context.put("account_id", MDC.get("account_id"));
    return context;
  }

  private static void run(Map<String, String> context, Runnable job) {
    String previousRequest = MDC.get("request_id");
    String previousAccount = MDC.get("account_id");
    put("request_id", context.get("request_id"));
    put("account_id", context.get("account_id"));
    try {
      job.run();
    } finally {
      put("request_id", previousRequest);
      put("account_id", previousAccount);
    }
  }

  private static void put(String key, String value) {
    if (value == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, value);
    }
  }
}
