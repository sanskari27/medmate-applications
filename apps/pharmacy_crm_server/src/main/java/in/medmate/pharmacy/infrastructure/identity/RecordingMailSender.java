package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.MailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class RecordingMailSender implements MailSender {

  private static final Logger log = LoggerFactory.getLogger(RecordingMailSender.class);

  @Override
  public void send(String to, String subject, String body) {
    log.info("Recorded mail subject {}", subject);
  }
}
