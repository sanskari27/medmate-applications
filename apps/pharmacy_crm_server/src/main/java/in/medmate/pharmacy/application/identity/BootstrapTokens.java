package in.medmate.pharmacy.application.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class BootstrapTokens {

  public BootstrapTokens() {}

  public static boolean matches(String expected, String authorization) {
    if (authorization == null || !authorization.startsWith("Bearer ")) {
      return false;
    }
    String presented = authorization.substring("Bearer ".length()).trim();
    if (expected == null || expected.isBlank() || presented.isEmpty()) {
      return false;
    }
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), presented.getBytes(StandardCharsets.UTF_8));
  }
}
