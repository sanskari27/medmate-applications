package in.medmate.pharmacy.application.identity.ports;

import java.util.UUID;

public interface MailSender {

  /** False until the owner has set up a mail account. */
  boolean configured();

  /**
   * Returns when the mail server has taken the message, and throws {@link SendFailure} when not.
   *
   * @param id stays the same for every try, so that a mail program can recognise a second copy
   */
  void send(UUID id, String to, String subject, String body);
}
