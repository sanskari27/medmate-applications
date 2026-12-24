package in.medmate.pharmacy.domain.identity;

import java.util.Locale;

/** The form of a recovery code, for example "3-K7QF9-XWM2P". The first digit is its number. */
public final class RecoveryRules {

  public static final int CODES = 10;

  /** Without letters and digits that look the same on paper. */
  public static final String ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789";

  /** 30 characters to the power of 10, so nobody can guess one, and the tries are limited too. */
  public static final int LENGTH = 10;

  public static final int IP_CAP = 10;

  /** Higher than for one address, so that one stranger cannot use up the tries of an admin. */
  public static final int PHONE_CAP = 30;

  /** The number says which stored hash to compare, so that one try costs one slow comparison. */
  public record Typed(int position, String secret) {}

  RecoveryRules() {}

  public static String shown(int position, String secret) {
    return position + "-" + secret.substring(0, LENGTH / 2) + "-" + secret.substring(LENGTH / 2);
  }

  /** Null when it cannot be a code. Small letters, gaps and dashes do not matter. */
  public static Typed read(String raw) {
    String text = raw == null ? "" : raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    if (!text.matches("[0-9][A-Z0-9]{" + LENGTH + "}")) {
      return null;
    }
    return new Typed(text.charAt(0) - '0', text.substring(1));
  }
}
