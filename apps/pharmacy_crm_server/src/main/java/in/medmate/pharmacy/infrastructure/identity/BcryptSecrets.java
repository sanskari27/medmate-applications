package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class BcryptSecrets implements SecretHasher {

  @FunctionalInterface
  public interface Digests {
    byte[] sha256(byte[] input) throws NoSuchAlgorithmException;
  }

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
  private final SecureRandom random = new SecureRandom();
  private final Digests digests;

  public BcryptSecrets() {
    this(input -> MessageDigest.getInstance("SHA-256").digest(input));
  }

  public BcryptSecrets(Digests digests) {
    this.digests = digests;
  }

  @Override
  public String hash(String raw) {
    return encoder.encode(raw);
  }

  @Override
  public boolean matches(String raw, String hash) {
    return raw != null && hash != null && encoder.matches(raw, hash);
  }

  @Override
  public String sha256(String raw) {
    try {
      return HexFormat.of().formatHex(digests.sha256(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }

  @Override
  public String otpCode() {
    return "%06d".formatted(random.nextInt(1_000_000));
  }

  @Override
  public String refreshToken() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  @Override
  public String random(String alphabet, int length) {
    StringBuilder text = new StringBuilder();
    for (int at = 0; at < length; at++) {
      text.append(alphabet.charAt(random.nextInt(alphabet.length())));
    }
    return text.toString();
  }
}
