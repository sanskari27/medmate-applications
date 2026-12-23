package in.medmate.pharmacy.domain.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

public final class AuthRules {

  public static final int OTP_ATTEMPTS = 5;
  public static final Duration OTP_TTL = Duration.ofMinutes(10);
  public static final int PHONE_SEND_CAP = 5;
  public static final int IP_SEND_CAP = 30;
  public static final int IP_PIN_CAP = 100;
  public static final Duration SEND_WINDOW = Duration.ofMinutes(15);
  public static final int PIN_FAILURES = 5;
  public static final Duration REPLAY_GRACE = Duration.ofSeconds(30);
  public static final Duration PIN_LOCK = Duration.ofMinutes(15);

  public enum Verdict {
    OK,
    EXPIRED,
    TOO_MANY,
    MISMATCH
  }

  AuthRules() {}

  public static String accountType(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    return switch (value) {
      case "admin", "pharmacy", "customer", "rider", "staff", "platform" -> value;
      default -> null;
    };
  }

  public static String purpose(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    return switch (value) {
      case "login", "signup", "pin_reset" -> value;
      default -> null;
    };
  }

  public static boolean fourDigits(String pin) {
    return pin != null && pin.matches("^[0-9]{4}$");
  }

  public static Verdict judge(int attempts, Instant expiresAt, boolean matches, Instant now) {
    if (attempts >= OTP_ATTEMPTS) {
      return Verdict.TOO_MANY;
    }
    if (expiresAt == null || !now.isBefore(expiresAt)) {
      return Verdict.EXPIRED;
    }
    if (!matches) {
      return Verdict.MISMATCH;
    }
    return Verdict.OK;
  }

  /** Two tabs may race on one token, so a replay counts only after a short grace. */
  public static boolean replayed(boolean revoked, Instant revokedAt, Instant now) {
    return revoked && (revokedAt == null || now.isAfter(revokedAt.plus(REPLAY_GRACE)));
  }
}
