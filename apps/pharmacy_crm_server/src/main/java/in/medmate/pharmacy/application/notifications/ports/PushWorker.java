package in.medmate.pharmacy.application.notifications.ports;

public interface PushWorker {

  void execute(Runnable job);
}
