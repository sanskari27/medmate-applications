package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import in.medmate.pharmacy.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class OutboundNotes {

  private static final Logger log = LoggerFactory.getLogger(OutboundNotes.class);

  private final SmsSender sms;
  private final MailSender mail;

  public OutboundNotes(SmsSender sms, MailSender mail) {
    this.sms = sms;
    this.mail = mail;
  }

  public void otp(String phone, String purpose, String code) {
    try {
      sms.send(phone, purpose, code);
    } catch (RuntimeException exception) {
      log.warn("OTP delivery failed", exception);
      throw ApiException.unavailable("OTP could not be sent.");
    }
  }

  public void mail(String email, String subject, String body) {
    if (email == null || email.isBlank()) {
      return;
    }
    try {
      mail.send(email, subject, body);
    } catch (RuntimeException exception) {
      log.warn("Application mail was not sent", exception);
    }
  }
}
