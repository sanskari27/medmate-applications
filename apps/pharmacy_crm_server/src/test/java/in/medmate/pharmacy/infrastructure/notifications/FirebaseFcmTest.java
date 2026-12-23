package in.medmate.pharmacy.infrastructure.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.domain.notifications.Audience;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientResponseException;

class FirebaseFcmTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<String> forms = new ArrayList<>();
  private final List<JsonNode> messages = new ArrayList<>();
  private final List<String> headers = new ArrayList<>();
  private final AtomicInteger status = new AtomicInteger(200);
  private final AtomicInteger lifetime = new AtomicInteger(3600);
  private HttpServer server;
  private String url;
  private KeyPair keys;

  @BeforeEach
  void start() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keys = generator.generateKeyPair();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/token",
        exchange -> {
          forms.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          reply(
              exchange,
              200,
              "{\"access_token\":\"acc-" + forms.size() + "\",\"expires_in\":" + lifetime + "}");
        });
    server.createContext(
        "/v1/projects/medmate-test/messages:send",
        exchange -> {
          headers.add(exchange.getRequestHeaders().getFirst("Authorization"));
          messages.add(JSON.readTree(exchange.getRequestBody().readAllBytes()));
          reply(exchange, status.get(), "{}");
        });
    server.start();
    url = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void signsInOnceAndSendsTheTypeTheAppsRead() throws Exception {
    FirebaseFcm fcm = new FirebaseFcm(credentials(), url);
    assertThat(fcm.configured()).isTrue();
    assertThat(fcm.send(notice("order"), "device-1")).isTrue();
    assertThat(fcm.send(notice("order_available"), "device-2")).isTrue();

    assertThat(forms).hasSize(1);
    String assertion =
        URLDecoder.decode(forms.get(0), StandardCharsets.UTF_8).split("assertion=")[1];
    Claims claims =
        Jwts.parser()
            .verifyWith(keys.getPublic())
            .build()
            .parseSignedClaims(assertion)
            .getPayload();
    assertThat(claims.getIssuer()).isEqualTo("push@medmate-test");
    assertThat(claims.getAudience()).containsExactly(url + "/token");
    assertThat(headers).containsOnly("Bearer acc-1");

    JsonNode first = messages.get(0).path("message");
    assertThat(first.path("token").asText()).isEqualTo("device-1");
    assertThat(first.path("notification").path("title").asText()).isEqualTo("Order update");
    assertThat(first.path("data").path("type").asText()).isEqualTo("order");
    assertThat(first.path("data").path("id").asText()).isEqualTo("order-1");
    assertThat(first.path("android").path("priority").asText()).isEqualTo("HIGH");
    assertThat(first.path("android").has("ttl")).isFalse();
    assertThat(messages.get(1).path("message").path("android").path("ttl").asText())
        .isEqualTo("45s");
  }

  @Test
  void aShortTokenIsRenewedAndFailuresAreSplit() throws Exception {
    lifetime.set(60);
    FirebaseFcm fcm = new FirebaseFcm(credentials(), url);
    fcm.send(notice("order"), "device-1");
    fcm.send(notice("order"), "device-1");
    assertThat(headers).containsExactly("Bearer acc-1", "Bearer acc-2");
    status.set(404);
    assertThat(fcm.send(notice("order"), "gone")).isFalse();
    status.set(503);
    assertThatThrownBy(() -> fcm.send(notice("order"), "device-1"))
        .isInstanceOf(RestClientResponseException.class);
  }

  @Test
  void missingCredentialsSwitchPushOffAndWrongOnesStopTheStart() {
    assertThat(new FirebaseFcm(null).configured()).isFalse();
    assertThat(new FirebaseFcm(" ").configured()).isFalse();
    assertThatThrownBy(() -> new FirebaseFcm("{\"private_key\":\"c2VjcmV0\"}"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("FCM_CREDENTIALS_JSON is not a service account key")
        .hasNoCause();
    assertThatThrownBy(() -> new FirebaseFcm("not json")).isInstanceOf(IllegalStateException.class);
  }

  private String credentials() throws Exception {
    String pem =
        "-----BEGIN PRIVATE KEY-----\n"
            + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded())
            + "\n-----END PRIVATE KEY-----\n";
    return JSON.writeValueAsString(
        Map.of(
            "project_id",
            "medmate-test",
            "client_email",
            "push@medmate-test",
            "token_uri",
            url + "/token",
            "private_key",
            pem));
  }

  private static Notice notice(String type) {
    return new Notice(
        UUID.randomUUID(), Audience.CUSTOMER, type, "Order update", "On the way", "order-1");
  }

  private static void reply(com.sun.net.httpserver.HttpExchange exchange, int code, String body)
      throws java.io.IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(code, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
