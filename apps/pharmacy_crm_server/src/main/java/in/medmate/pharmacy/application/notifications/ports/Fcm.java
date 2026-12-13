package in.medmate.pharmacy.application.notifications.ports;

import in.medmate.pharmacy.application.notifications.Notice;

public interface Fcm {

  boolean configured();

  /** True only when a provider accepted the message. A log-only adapter returns false. */
  boolean send(Notice notice);
}
