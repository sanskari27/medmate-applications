package in.medmate.pharmacy.infrastructure.notifications;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Fcm;
import io.jsonwebtoken.Jwts;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Push messages through the Firebase HTTP v1 API, signed in with a service account. */
@Component
public class FirebaseFcm implements Fcm {

  private static final Logger log = LoggerFactory.getLogger(FirebaseFcm.class);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
  private static final String OFFER = "order_available";

  private final Account account;
  private final String apiUrl;
  private final RestClient client;
  private String access;
  private Instant accessUntil = Instant.EPOCH;

  @Autowired
  public FirebaseFcm(@Value("${app.fcm.credentials-json:}") String credentials) {
    this(credentials, "https://fcm.googleapis.com");
  }

  FirebaseFcm(String credentials, String apiUrl) {
    this.account = credentials == null || credentials.isBlank() ? null : read(credentials);
    this.apiUrl = apiUrl;
    SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
    http.setConnectTimeout(Duration.ofSeconds(3));
    http.setReadTimeout(Duration.ofSeconds(8));
    this.client = RestClient.builder().requestFactory(http).build();
    if (account == null) {
      log.warn("FCM credentials are absent; no push message will be sent");
    }
  }

  @Override
  public boolean configured() {
    return account != null;
  }

  @Override
  public boolean send(Notice notice, String token) {
    try {
      client
          .post()
          .uri(apiUrl + "/v1/projects/" + account.project() + "/messages:send")
          .header("Authorization", "Bearer " + access())
          .contentType(MediaType.APPLICATION_JSON)
          .body(message(notice, token))
          .retrieve()
          .toBodilessEntity();
      return true;
    } catch (HttpClientErrorException.NotFound gone) {
      return false;
    }
  }

  private static Map<String, Object> message(Notice notice, String token) {
    Map<String, Object> android = new HashMap<>(Map.of("priority", "HIGH"));
    if (OFFER.equals(notice.type())) {
      // A rider has 45 seconds to answer, so a late offer is only noise.
      android.put("ttl", "45s");
    }
    return Map.of(
        "message",
        Map.of(
            "token",
            token,
            "notification",
            Map.of("title", notice.title(), "body", notice.body()),
            "data",
            Map.of("type", notice.type(), "id", notice.subjectId()),
            "android",
            android,
            "apns",
            Map.of("headers", Map.of("apns-priority", "10"))));
  }

  private synchronized String access() {
    Instant now = Instant.now();
    if (now.isBefore(accessUntil)) {
      return access;
    }
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
    form.add("assertion", assertion(now));
    JsonNode reply =
        client
            .post()
            .uri(account.tokenUri())
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(JsonNode.class);
    access = reply.path("access_token").asText();
    accessUntil = now.plusSeconds(reply.path("expires_in").asLong() - 60);
    return access;
  }

  private String assertion(Instant now) {
    return Jwts.builder()
        .issuer(account.email())
        .claim("scope", SCOPE)
        .claim("aud", account.tokenUri())
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(3600)))
        .signWith(account.key(), Jwts.SIG.RS256)
        .compact();
  }

  /** Fails the start, because a wrong key would otherwise only show as missing messages. */
  private static Account read(String credentials) {
    try {
      JsonNode node = JSON.readTree(credentials);
      String pem =
          node.path("private_key")
              .asText()
              .replaceAll("-----[A-Z ]+-----", "")
              .replaceAll("\\s", "");
      return new Account(
          node.required("project_id").asText(),
          node.required("client_email").asText(),
          node.required("token_uri").asText(),
          KeyFactory.getInstance("RSA")
              .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem))));
    } catch (GeneralSecurityException | JsonProcessingException | IllegalArgumentException wrong) {
      // The cause is left out, because it can quote the key.
      throw new IllegalStateException("FCM_CREDENTIALS_JSON is not a service account key");
    }
  }

  private record Account(String project, String email, String tokenUri, PrivateKey key) {}
}
