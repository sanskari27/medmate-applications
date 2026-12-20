package in.medmate.pharmacy.infrastructure.notifications;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PharmacyInboxHeartbeat {

  private final PharmacyInboxStream stream;

  public PharmacyInboxHeartbeat(PharmacyInboxStream stream) {
    this.stream = stream;
  }

  @Scheduled(fixedDelay = 15_000, initialDelay = 15_000)
  public void ping() {
    stream.heartbeat();
  }
}
