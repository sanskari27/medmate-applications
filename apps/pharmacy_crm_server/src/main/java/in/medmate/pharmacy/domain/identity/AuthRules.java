package in.medmate.pharmacy.domain.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

public final class AuthRules {

  public static final int OTP_ATTEMPTS = 5;
  public static final Duration OTP_TTL = Duration.ofMinutes(10);
  public static final int PHONE_SEND_CAP = 5;
  public static final int IP_SEND_CAP = 30;
  public static final Duration SEND_WINDOW = Duration.ofMinutes(15);
  public static final int PIN_FAILURES = 5;
  public static final Duration PIN_LOCK = Duration.ofMinutes(15);

  public enum Verdict {
    OK,
    EXPIRED,
    TOO_MANY,
    MISMATCH
  }

  public record Window(Instant started, int count) {}

  public record Admitted(Window window, boolean allowed) {}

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

  public static int carriedAttempts(Integer attempts, Instant expiresAt, Instant now) {
    if (attempts == null || expiresAt == null || !now.isBefore(expiresAt)) {
      return 0;
    }
    return attempts;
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

  public static Admitted admit(Window current, Instant now, int cap) {
    if (current == null || !now.isBefore(current.started().plus(SEND_WINDOW))) {
      return new Admitted(new Window(now, 1), true);
    }
    if (current.count() >= cap) {
      return new Admitted(current, false);
    }
    return new Admitted(new Window(current.started(), current.count() + 1), true);
  }

  public static boolean pinLocked(Instant lockedUntil, Instant now) {
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  public static Instant lockUntil(int failures, Instant now) {
    if (failures >= PIN_FAILURES) {
      return now.plus(PIN_LOCK);
    }
    return null;
  }
}
