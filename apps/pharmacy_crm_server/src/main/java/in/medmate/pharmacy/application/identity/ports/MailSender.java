package in.medmate.pharmacy.application.identity.ports;

public interface MailSender {

  void send(String to, String subject, String body);
}
