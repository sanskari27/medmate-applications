package in.medmate.pharmacy.infrastructure.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import in.medmate.pharmacy.application.identity.ports.SendFailure;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class TelinfySmsSenderTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void blankKeyKeepsTheCodeLocally() {
    RecordingSmsSender recording = new RecordingSmsSender();
    TelinfySmsSender sender = new TelinfySmsSender("  ", recording);
    sender.send("+919876543210", "login", "482913");
    assertThat(recording.lastCode("+919876543210", "login")).isEqualTo("482913");
    TelinfySmsSender absent = new TelinfySmsSender(null, recording);
    absent.send("+919876543210", "signup", "159264");
    assertThat(recording.lastCode("+919876543210", "signup")).isEqualTo("159264");
    assertThat(absent.configured()).isFalse();
    assertThat(recording.configured()).isFalse();
    assertThat(new TelinfySmsSender("test-key", recording).configured()).isTrue();
  }

  @Test
  void onlyAClearNoInTheAnswerIsAFailure() throws Exception { // 20 COM-3
    for (String answer :
        List.of("{\"status\":\"FAILED\"}", "{\"success\":false}", "{\"status\":\"error\"}")) {
      assertThatThrownBy(() -> answered(answer))
          .as(answer)
          .isInstanceOf(SendFailure.class)
          .hasMessage("The SMS provider refused the message.");
    }
    for (String answer : List.of("", "ok", "{}", "{\"success\":true}", "[1]")) {
      answered(answer);
    }
    HttpServer gone = server(200, "", new ArrayList<>());
    gone.start();
    gone.stop(0);
    assertThatThrownBy(
            () ->
                new TelinfySmsSender("test-key", baseUrl(gone))
                    .send("+919876543210", "login", "482913"))
        .hasMessage("The SMS provider did not answer.")
        .hasNoCause();
  }

  /** The SMS has left. A person who waits for the code must not see an error. */
  @Test
  void anAnswerThatCannotBeReadIsNoFailure() throws Exception { // 20 COM-3
    byte[] no = "{\"status\":\"failed\"}".getBytes(StandardCharsets.UTF_8);
    for (String type : List.of("json", "text/plain;charset=nowhere", "application/octet-stream")) {
      answered(type, 0, body -> body.write("fine".getBytes(StandardCharsets.UTF_8)));
      assertThatThrownBy(() -> answered(type, 0, body -> body.write(no)))
          .as("a clear no counts with every header: " + type)
          .hasMessage("The SMS provider refused the message.");
    }
    answered("application/json", 500, body -> body.write(no, 0, 5));
    answered("application/json", 0, body -> body.write(new byte[100_000]));
  }

  @Test
  void aSlowAnswerDoesNotHoldASignInUp() throws Exception { // 20 COM-3
    for (long gap : List.of(100L, 20_000L)) {
      long start = System.nanoTime();
      answered(
          "application/json",
          0,
          body -> {
            for (int at = 0; at < 30; at++) {
              body.write(' ');
              body.flush();
              pause(gap);
            }
          });
      assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }
  }

  @Test
  void aClearNoCountsAlsoWhenTheConnectionStaysOpen() { // 20 COM-3, review R5
    assertThatThrownBy(
            () ->
                answered(
                    "application/json",
                    0,
                    body -> {
                      body.write("{\"status\":\"failed\"}".getBytes(StandardCharsets.UTF_8));
                      body.flush();
                      pause(20_000);
                    }))
        .hasMessage("The SMS provider refused the message.");
  }

  private static void pause(long millis) throws IOException {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException stopped) {
      throw new IOException(stopped);
    }
  }

  private interface Body {
    void write(OutputStream body) throws IOException;
  }

  /** A length of 0 sends the body in chunks. A longer one than the body cuts the connection. */
  private static void answered(String type, long length, Body body) throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    ExecutorService threads = Executors.newCachedThreadPool();
    server.setExecutor(threads);
    server.createContext(
        "/sms/send",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          exchange.getResponseHeaders().set("Content-Type", type);
          exchange.sendResponseHeaders(200, length);
          body.write(exchange.getResponseBody());
          exchange.close();
        });
    server.start();
    try {
      new TelinfySmsSender("test-key", baseUrl(server)).send("+919876543210", "login", "482913");
    } finally {
      // The slow server goes on for a moment, so that the reader ends by itself.
      server.stop(1);
      threads.shutdownNow();
    }
  }

  private static void answered(String answer) throws IOException {
    HttpServer server = server(200, answer, new ArrayList<>());
    server.start();
    try {
      new TelinfySmsSender("test-key", baseUrl(server)).send("+919876543210", "login", "482913");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void sendsTheApprovedTemplateForEachPurpose() throws Exception {
    List<Captured> captured = new ArrayList<>();
    HttpServer server = server(200, "{\"status\":\"Success\"}", captured);
    server.start();
    try {
      TelinfySmsSender sender = new TelinfySmsSender("test-key", baseUrl(server) + "/");
      sender.send("+919876543210", "login", "482913");
      sender.send("+919876543210", "signup", "159264");
      sender.send("+919876543210", "pin_reset", "703815");
      assertThat(captured).hasSize(3);
      assertThat(captured)
          .allSatisfy(message -> assertThat(message.apiKey()).isEqualTo("test-key"));
      assertMessage(
          captured.get(0),
          "1777179371662098726",
          "482913 is your MedMate login OTP, valid for 10 minutes. Never share this OTP with anyone, including MedMate staff. - MedMate India Technology Pvt Ltd");
      assertMessage(
          captured.get(1),
          "1777179371651147672",
          "159264 is your OTP to create your MedMate account. It is valid for 10 minutes. Do not share this OTP with anyone. - MedMate India Technology Pvt Ltd");
      assertMessage(
          captured.get(2),
          "1777179371668989529",
          "703815 is your OTP to reset your MedMate account password. Valid for 10 minutes. If you did not request this, please ignore this message. - MedMate India Technology Pvt Ltd");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void rejectsAFailedDeliveryAndANonIndianNumber() throws Exception {
    HttpServer server = server(500, "482913", new ArrayList<>());
    server.start();
    try {
      TelinfySmsSender sender = new TelinfySmsSender("test-key", baseUrl(server));
      assertThatThrownBy(() -> sender.send("+919876543210", "login", "482913"))
          .isInstanceOf(SendFailure.class)
          .hasMessage("The SMS provider answered with error 500.")
          .hasNoCause();
      assertThatThrownBy(() -> sender.send("9876543210", "login", "482913"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> sender.send(null, "login", "482913"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> sender.send("+91123", "login", "482913"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> sender.send("+919876543210", "nope", "482913"))
          .isInstanceOf(IllegalArgumentException.class);
    } finally {
      server.stop(0);
    }
  }

  private static void assertMessage(Captured captured, String templateId, String text)
      throws Exception {
    JsonNode body = JSON.readTree(captured.body());
    assertThat(body.get("Sender_Name").asText()).isEqualTo("MEDMTE");
    assertThat(body.get("mobile_Number").asText()).isEqualTo("9876543210");
    assertThat(body.get("template_id").asText()).isEqualTo(templateId);
    assertThat(body.get("SMS_Message").asText()).isEqualTo(text);
  }

  private static String baseUrl(HttpServer server) {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private static HttpServer server(int status, String answer, List<Captured> captured)
      throws IOException {
    HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    http.createContext(
        "/sms/send",
        exchange -> {
          String body =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          synchronized (captured) {
            captured.add(new Captured(exchange.getRequestHeaders().getFirst("x-api-key"), body));
          }
          byte[] response = answer.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(status, response.length);
          try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
          }
        });
    return http;
  }

  private record Captured(String apiKey, String body) {}
}
