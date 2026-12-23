package in.medmate.pharmacy.application.notifications.ports;

import in.medmate.pharmacy.application.notifications.Notice;

public interface Fcm {

  boolean configured();

  /**
   * Sends to one device and throws when the provider does not accept the message.
   *
   * @return false when the device no longer exists and its token must be forgotten
   */
  boolean send(Notice notice, String token);
}
