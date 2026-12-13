package in.medmate.pharmacy.infrastructure.notifications;

import in.medmate.pharmacy.application.notifications.ports.PushWorker;
import org.springframework.stereotype.Component;

@Component
public class VirtualPushWorker implements PushWorker {

  @Override
  public void execute(Runnable job) {
    Thread.startVirtualThread(job);
  }
}
