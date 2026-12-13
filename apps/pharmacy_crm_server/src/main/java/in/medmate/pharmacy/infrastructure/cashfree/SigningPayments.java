package in.medmate.pharmacy.infrastructure.cashfree;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SigningPayments implements Payments {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final String secret;
  private final String returnUrl;
  private final Crypto crypto;

  @Autowired
  public SigningPayments(
      @Value("${app.cashfree.secret:}") String secret,
      @Value("${app.cashfree.return-url:medmate-pharmacycustomer://payment/return}")
          String returnUrl) {
    this(secret, returnUrl, standard());
  }

  SigningPayments(String secret, String returnUrl, Crypto crypto) {
    this.secret = secret == null ? "" : secret;
    this.returnUrl =
        returnUrl == null || returnUrl.isBlank()
            ? "medmate-pharmacycustomer://payment/return"
            : returnUrl;
    this.crypto = crypto;
  }

  @Override
  public Session open(Charge charge) {
    if (secret.isBlank()) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_METHOD_DISABLED", OrderRules.UNCONFIGURED);
    }
    return new Session(charge.orderId(), "sess-" + charge.orderId());
  }

  @Override
  public void refund(Refund refund) {
    if (secret.isBlank()) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_METHOD_DISABLED", OrderRules.UNCONFIGURED);
    }
    if (refund == null || refund.amount() == null || refund.amount().signum() <= 0) {
      throw ApiException.badRequest(OrderRules.AMOUNT);
    }
  }

  @Override
  public Verified verify(String timestamp, byte[] body, String signature) {
    if (secret.isBlank()
        || timestamp == null
        || timestamp.isBlank()
        || signature == null
        || body == null) {
      return Verified.rejected();
    }
    String expected = sign(timestamp, body);
    if (!MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
      return Verified.rejected();
    }
    try {
      JsonNode node = JSON.readTree(body);
      if (!node.isObject()
          || !node.hasNonNull("orderId")
          || !node.hasNonNull("amount")
          || !node.hasNonNull("status")) {
        return Verified.rejected();
      }
      UUID orderId = UUID.fromString(node.get("orderId").asText());
      BigDecimal amount = new BigDecimal(node.get("amount").asText());
      String status = node.get("status").asText();
      if (!OrderRules.PAID.equals(status) && !OrderRules.FAILED.equals(status)) {
        return Verified.rejected();
      }
      return new Verified(true, orderId, amount, status, digest(body));
    } catch (RuntimeException | java.io.IOException exception) {
      return Verified.rejected();
    }
  }

  @Override
  public String returnTarget(String orderId) {
    String id = orderId == null ? "" : orderId;
    String joiner = returnUrl.contains("?") ? "&" : "?";
    return returnUrl
        + joiner
        + "order_id="
        + java.net.URLEncoder.encode(id, StandardCharsets.UTF_8);
  }

  public String sign(String timestamp, byte[] body) {
    try {
      byte[] stamp = timestamp.getBytes(StandardCharsets.UTF_8);
      byte[] signed = new byte[stamp.length + body.length];
      System.arraycopy(stamp, 0, signed, 0, stamp.length);
      System.arraycopy(body, 0, signed, stamp.length, body.length);
      return Base64.getEncoder()
          .encodeToString(crypto.hmac(secret.getBytes(StandardCharsets.UTF_8), signed));
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("Cashfree signature failed", exception);
    }
  }

  private String digest(byte[] body) {
    try {
      return Base64.getEncoder().encodeToString(crypto.sha256(body));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("Digest failed", exception);
    }
  }

  private static Crypto standard() {
    return new Crypto() {
      @Override
      public byte[] hmac(byte[] key, byte[] payload) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(payload);
      }

      @Override
      public byte[] sha256(byte[] body) throws NoSuchAlgorithmException {
        return MessageDigest.getInstance("SHA-256").digest(body);
      }
    };
  }

  interface Crypto {
    byte[] hmac(byte[] key, byte[] payload) throws GeneralSecurityException;

    byte[] sha256(byte[] body) throws NoSuchAlgorithmException;
  }
}
