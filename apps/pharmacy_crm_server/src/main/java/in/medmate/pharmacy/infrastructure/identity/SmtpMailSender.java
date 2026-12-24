package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.MailSender;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.domain.messages.MessageRules;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import java.util.UUID;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Plain text emails through the mail account in {@code spring.mail}. */
@Component
public class SmtpMailSender implements MailSender {

  private static final Logger log = LoggerFactory.getLogger(SmtpMailSender.class);

  private final JavaMailSender smtp;
  private final String from;

  public SmtpMailSender(
      ObjectProvider<JavaMailSender> smtp,
      @Value("${spring.mail.host:}") String host,
      @Value("${app.mail.from:}") String from) {
    this.smtp = host.isBlank() || from.isBlank() ? null : smtp.getIfAvailable();
    this.from = from.trim();
    if (this.smtp == null) {
      log.warn("Mail settings are absent; emails wait in the send log and then fail");
    }
  }

  @Override
  public boolean configured() {
    return smtp != null;
  }

  @Override
  public void send(UUID id, String to, String subject, String body) {
    MimeMessage message = smtp.createMimeMessage();
    try {
      MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
      helper.setFrom(from);
      helper.setTo(to);
      helper.setSubject(subject);
      helper.setText(body);
      message.setHeader("Message-ID", "<" + id + "@pharmacy-crm-server>");
      smtp.send(message);
    } catch (MessagingException wrong) {
      throw new SendFailure("The email has no valid sender or receiver.");
    } catch (MailAuthenticationException refused) {
      throw new SendFailure("The mail server did not accept the sign-in of MedMate.");
    } catch (MailSendException failed) {
      throw new SendFailure(reason(failed));
    } catch (MailException failed) {
      throw new SendFailure("The email could not be sent.");
    }
  }

  private static String reason(MailSendException failed) {
    for (Exception problem : failed.getMessageExceptions()) {
      if (problem instanceof SMTPSendFailedException refused
          && refused.getCommand().startsWith("MAIL")) {
        return "The mail server refused the sender address of MedMate.";
      }
      if (problem instanceof SendFailedException) {
        return MessageRules.REFUSED;
      }
    }
    return "The mail server could not be reached.";
  }
}
