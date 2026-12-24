package in.medmate.pharmacy.infrastructure.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.messages.FakeSmtp;
import in.medmate.pharmacy.messages.FakeSmtp.Mood;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpMailSenderTest {

  private static final String FROM = "MedMate <no-reply@example.com>";

  private final FakeSmtp server = new FakeSmtp();
  private final JavaMailSenderImpl smtp = spy(new JavaMailSenderImpl());

  @AfterEach
  void stop() {
    server.close();
  }

  @SuppressWarnings("unchecked")
  private SmtpMailSender sender(String host, String from) {
    smtp.setHost("127.0.0.1");
    smtp.setPort(server.port());
    smtp.setUsername("medmate");
    smtp.setPassword("secret");
    ObjectProvider<JavaMailSender> found = mock(ObjectProvider.class);
    when(found.getIfAvailable()).thenReturn(smtp);
    return new SmtpMailSender(found, host, from);
  }

  @Test
  void anEmailKeepsItsIdForEveryTry() throws Exception { // 20 AC-1
    SmtpMailSender sender = sender("mail.example.com", FROM);
    UUID id = UUID.randomUUID();
    sender.send(id, "asha@shop.in", "Application rejected", "Grüße, आशा\n.dot\nend\n");
    MimeMessage mail = server.to("asha@shop.in").get(0);
    assertThat(mail.getSubject()).isEqualTo("Application rejected");
    assertThat(FakeSmtp.text(mail)).isEqualTo("Grüße, आशा\n.dot\nend\n");
    assertThat(FakeSmtp.header(mail, "From")).isEqualTo(FROM);
    assertThat(mail.getMessageID()).isEqualTo("<" + id + "@pharmacy-crm-server>");
  }

  @Test
  void aFailureSaysWhyWithoutTheAnswerOfTheServer() {
    SmtpMailSender sender = sender("mail.example.com", FROM);
    server.mood = Mood.REFUSES_THE_SIGN_IN;
    refused(sender, "The mail server did not accept the sign-in of MedMate.");
    server.mood = Mood.REFUSES_THE_SENDER;
    refused(sender, "The mail server refused the sender address of MedMate.");
    for (Mood mood : List.of(Mood.REFUSES_THE_RECEIVER, Mood.REFUSES_THE_TEXT)) {
      server.mood = mood;
      refused(sender, "The mail server refused the address or the message.");
    }
    server.mood = Mood.HANGS_UP;
    refused(sender, "The mail server could not be reached.");
    doThrow(new MailParseException("odd")).when(smtp).send(any(MimeMessage.class));
    refused(sender, "The email could not be sent.");
    refused(sender("mail.example.com", "Med Mate <"), "The email has no valid sender or receiver.");
  }

  @Test
  void withoutAHostOrASenderItIsNotSetUp() {
    assertThat(sender("mail.example.com", FROM).configured()).isTrue();
    assertThat(sender(" ", FROM).configured()).isFalse();
    assertThat(sender("mail.example.com", "").configured()).isFalse();
  }

  private static void refused(SmtpMailSender sender, String reason) {
    assertThatThrownBy(() -> sender.send(UUID.randomUUID(), "asha@shop.in", "S", "B"))
        .isInstanceOf(SendFailure.class)
        .hasMessage(reason)
        .hasNoCause();
  }
}
