package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.application.messages.SendLog;
import in.medmate.pharmacy.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Sends sign-in codes. Emails go through the outbox. */
@Component
public class OutboundNotes {

  private static final Logger log = LoggerFactory.getLogger(OutboundNotes.class);

  private final SmsSender sms;
  private final SendLog sendLog;

  public OutboundNotes(SmsSender sms, SendLog sendLog) {
    this.sms = sms;
    this.sendLog = sendLog;
  }

  /** The answer of the provider decides. The row in the send log is written in the background. */
  public void otp(String phone, String accountType, String purpose, String code) {
    try {
      sms.send(phone, purpose, code);
    } catch (RuntimeException exception) {
      String reason =
          exception instanceof SendFailure ? exception.getMessage() : "The SMS could not be sent.";
      // Not the exception itself: it could quote the message, and the message holds the code.
      log.warn(
          "Sign-in code was not sent problem={} reason={}",
          exception.getClass().getSimpleName(),
          reason);
      sendLog.code(phone, accountType, purpose, reason);
      throw ApiException.unavailable("OTP could not be sent.");
    }
    sendLog.code(phone, accountType, purpose, sms.configured() ? null : "SMS is not set up.");
  }

  public void otpUsed(String phone, String accountType, String purpose) {
    sendLog.codeUsed(phone, accountType, purpose);
  }
}
