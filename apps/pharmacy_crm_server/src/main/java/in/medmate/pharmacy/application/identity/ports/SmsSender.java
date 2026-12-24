package in.medmate.pharmacy.application.identity.ports;

public interface SmsSender {

  /** False when codes stay in the memory of this server. */
  boolean configured();

  /** Throws {@link SendFailure} when the provider does not take the message. */
  void send(String phone, String purpose, String code);
}
