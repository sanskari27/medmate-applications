package in.medmate.pharmacy.infrastructure.identity;

import com.fasterxml.jackson.annotation.JsonProperty;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@Primary
public class TelinfySmsSender implements SmsSender {

  static final String BASE_URL = "https://hub.telinfy.com/unified/developer/api/v1";
  private static final String SENDER = "MEDMTE";

  private final RestClient client;
  private final RecordingSmsSender recording;

  @Autowired
  public TelinfySmsSender(
      @Value("${app.sms.api-key:}") String apiKey, RecordingSmsSender recording) {
    this.recording = recording;
    String key = apiKey == null ? "" : apiKey.trim();
    this.client = key.isEmpty() ? null : client(key, BASE_URL);
  }

  TelinfySmsSender(String apiKey, String baseUrl) {
    this.recording = null;
    this.client = client(apiKey, baseUrl);
  }

  @Override
  public void send(String phone, String purpose, String code) {
    if (client == null) {
      recording.send(phone, purpose, code);
      return;
    }
    Template template = template(purpose, code);
    client
        .post()
        .uri("/sms/send")
        .body(new Outbound(SENDER, template.text(), national(phone), template.id()))
        .retrieve()
        .toBodilessEntity();
  }

  private static RestClient client(String apiKey, String baseUrl) {
    String root = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
    http.setConnectTimeout(Duration.ofSeconds(3));
    http.setReadTimeout(Duration.ofSeconds(8));
    return RestClient.builder()
        .requestFactory(http)
        .baseUrl(root)
        .defaultHeader("x-api-key", apiKey)
        .build();
  }

  private static String national(String phone) {
    if (phone != null && phone.startsWith("+91") && phone.length() == 13) {
      return phone.substring(3);
    }
    throw new IllegalArgumentException("OTP phone is not an Indian mobile number");
  }

  private static Template template(String purpose, String code) {
    return switch (purpose) {
      case "login" ->
          new Template(
              "1777179371662098726",
              code
                  + " is your MedMate login OTP, valid for 10 minutes. Never share this OTP with anyone, including MedMate staff. - MedMate India Technology Pvt Ltd");
      case "signup" ->
          new Template(
              "1777179371651147672",
              code
                  + " is your OTP to create your MedMate account. It is valid for 10 minutes. Do not share this OTP with anyone. - MedMate India Technology Pvt Ltd");
      case "pin_reset" ->
          new Template(
              "1777179371668989529",
              code
                  + " is your OTP to reset your MedMate account password. Valid for 10 minutes. If you did not request this, please ignore this message. - MedMate India Technology Pvt Ltd");
      default -> throw new IllegalArgumentException("OTP purpose has no SMS template");
    };
  }

  private record Template(String id, String text) {}

  public record Outbound(
      @JsonProperty("Sender_Name") String senderName,
      @JsonProperty("SMS_Message") String smsMessage,
      @JsonProperty("mobile_Number") String mobileNumber,
      @JsonProperty("template_id") String templateId) {}
}
