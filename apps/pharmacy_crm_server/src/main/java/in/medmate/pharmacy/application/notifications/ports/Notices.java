package in.medmate.pharmacy.application.notifications.ports;

import in.medmate.pharmacy.application.notifications.Notice;

public interface Notices {

  /** Sends after the caller's commit and in the background. A failure is only logged. */
  void send(Notice notice);
}
