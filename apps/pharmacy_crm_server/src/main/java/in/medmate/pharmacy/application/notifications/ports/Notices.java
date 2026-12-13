package in.medmate.pharmacy.application.notifications.ports;

import in.medmate.pharmacy.application.notifications.Notice;

public interface Notices {

  /**
   * @return true when the notice is accepted for delivery after the caller's commit
   */
  boolean send(Notice notice);
}
