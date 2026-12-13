package in.medmate.pharmacy.infrastructure.notifications;

import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LoggingFcm implements Fcm {

  private static final Logger log = LoggerFactory.getLogger(LoggingFcm.class);

  private final String credentials;
  private final AtomicBoolean loggedSkip = new AtomicBoolean();

  // shortcut: no Firebase Admin SDK, swap this adapter when a delivery client is allowed
  public LoggingFcm(@Value("${app.fcm.credentials-json:}") String credentials) {
    this.credentials = credentials == null ? "" : credentials.trim();
    if (this.credentials.isBlank()) {
      logSkip();
    }
  }

  @Override
  public boolean configured() {
    if (credentials.isBlank()) {
      logSkip();
      return false;
    }
    return true;
  }

  @Override
  public boolean send(Notice notice) {
    if (credentials.isBlank()) {
      logSkip();
      return false;
    }
    log.info("push not sent type={} id={}", notice.type(), notice.subjectId());
    return false;
  }

  private void logSkip() {
    if (loggedSkip.compareAndSet(false, true)) {
      log.info("FCM credentials are absent; push skipped");
    }
  }
}
