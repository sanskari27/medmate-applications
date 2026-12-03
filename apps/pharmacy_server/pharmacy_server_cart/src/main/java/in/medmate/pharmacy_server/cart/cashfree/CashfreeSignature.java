package in.medmate.pharmacy_server.cart.cashfree;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Cashfree signs `timestamp + raw body` with HMAC-SHA256 and Base64. */
public final class CashfreeSignature {

    private CashfreeSignature() {}

    public static boolean matches(String secret, String timestamp, byte[] body, String signature) {
        if (secret == null || secret.isBlank() || timestamp == null || timestamp.isBlank() || signature == null) {
            return false;
        }
        byte[] payload = body == null ? new byte[0] : body;
        String expected = sign(secret, timestamp, payload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }

    public static String sign(String secret, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] prefix = timestamp.getBytes(StandardCharsets.UTF_8);
            byte[] message = new byte[prefix.length + body.length];
            System.arraycopy(prefix, 0, message, 0, prefix.length);
            System.arraycopy(body, 0, message, prefix.length, body.length);
            return Base64.getEncoder().encodeToString(mac.doFinal(message));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is not available", exception);
        }
    }
}
