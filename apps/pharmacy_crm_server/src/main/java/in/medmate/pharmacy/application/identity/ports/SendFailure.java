package in.medmate.pharmacy.application.identity.ports;

/**
 * A provider did not take a message. Staff and the server log read the text, so it never repeats
 * the message, the receiver or the answer of the provider: these can hold a sign-in code.
 */
public class SendFailure extends RuntimeException {

  public SendFailure(String reason) {
    super(reason);
  }
}
