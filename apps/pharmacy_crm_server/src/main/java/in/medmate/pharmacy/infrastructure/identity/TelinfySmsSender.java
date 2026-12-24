package in.medmate.pharmacy.infrastructure.identity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import in.medmate.pharmacy.application.identity.ports.SmsSender;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;

@Component
@Primary
public class TelinfySmsSender implements SmsSender {

  static final String BASE_URL = "https://hub.telinfy.com/unified/developer/api/v1";
  private static final String SENDER = "MEDMTE";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Set<String> FAILED = Set.of("failed", "failure", "error", "false");

  private static final Duration WAIT = Duration.ofSeconds(2);
  private static final int LONGEST = 16_384;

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
  public boolean configured() {
    return client != null;
  }

  @Override
  public void send(String phone, String purpose, String code) {
    if (client == null) {
      recording.send(phone, purpose, code);
      return;
    }
    Template template = template(purpose, code);
    if (refused(
        answer(client, new Outbound(SENDER, template.text(), national(phone), template.id())))) {
      throw new SendFailure("The SMS provider refused the message.");
    }
  }

  /** The cause is left out, because the answer of a provider can repeat the code. */
  private static byte[] answer(RestClient client, Outbound message) {
    try {
      return client
          .post()
          .uri("/sms/send")
          .body(message)
          .exchange((request, response) -> text(response), false);
    } catch (RestClientException silent) {
      throw new SendFailure("The SMS provider did not answer.");
    }
  }

  /**
   * After a good status the SMS counts as sent, whatever happens to the text of the answer. So a
   * strange header is not looked at, and of a slow or endless text only what has arrived counts.
   */
  private static byte[] text(ConvertibleClientHttpResponse response) throws IOException {
    HttpStatusCode status = response.getStatusCode();
    // Also read after an error, because only that frees the connection.
    ByteArrayOutputStream arrived = new ByteArrayOutputStream();
    CompletableFuture<Void> end =
        CompletableFuture.runAsync(() -> read(response, arrived), Thread::startVirtualThread);
    if (status.isError()) {
      throw new SendFailure("The SMS provider answered with error " + status.value() + ".");
    }
    end.completeOnTimeout(null, WAIT.toMillis(), TimeUnit.MILLISECONDS).join();
    return arrived.toByteArray();
  }

  /** Closes only the stream. To close the response would first read all the rest of it. */
  private static void read(ConvertibleClientHttpResponse response, ByteArrayOutputStream text) {
    long end = System.nanoTime() + WAIT.toNanos();
    try (InputStream body = response.getBody()) {
      for (int next = body.read();
          next >= 0 && text.size() < LONGEST && System.nanoTime() < end;
          next = body.read()) {
        text.write(next);
      }
    } catch (IOException | RuntimeException broken) {
      // What came so far is judged. A cut text is no valid JSON, and that means sent.
    }
  }

  /**
   * A provider can answer "200 OK" and still say in the text that it failed. Only a clear no
   * counts. The real answers of Telinfy are not documented here, so an unknown one means sent.
   */
  private static boolean refused(byte[] answer) {
    try {
      JsonNode node = JSON.readTree(answer);
      return "false".equalsIgnoreCase(node.path("success").asText())
          || FAILED.contains(node.path("status").asText().toLowerCase(Locale.ROOT));
    } catch (IOException noJson) {
      return false;
    }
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
