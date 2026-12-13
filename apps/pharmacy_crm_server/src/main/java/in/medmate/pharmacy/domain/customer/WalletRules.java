package in.medmate.pharmacy.domain.customer;

import java.util.Locale;
import java.util.Random;
import java.util.UUID;

public final class WalletRules {

  public static final int ORDER = 15;
  public static final int REFERRAL = 100;
  public static final String ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789";
  public static final String CODE = "Enter a referral code";
  public static final String MISSING = "Referral code was not found";
  public static final String OWN = "You cannot use your own referral code";
  public static final String ALREADY = "A referral code is already saved";
  public static final String ORDERED = "Referral codes can only be used before your first order";
  public static final String MUTUAL = "You cannot use each other's referral codes";
  public static final String GRANT = "Wallet credit is order 15 or referral 100";

  WalletRules() {}

  public enum Link {
    MISSING,
    OWN,
    ALREADY,
    ORDERED,
    MUTUAL,
    OK
  }

  public record Snapshot(UUID id, UUID referredBy) {}

  public static int grant(String kind, int amount) {
    if ("order".equals(kind) && amount == ORDER) {
      return ORDER;
    }
    if ("referral".equals(kind) && amount == REFERRAL) {
      return REFERRAL;
    }
    throw new IllegalArgumentException(GRANT);
  }

  public static String code(Random random) {
    StringBuilder out = new StringBuilder(8);
    for (int index = 0; index < 8; index++) {
      out.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
    }
    return out.toString();
  }

  public static String referral(Object value) {
    String text;
    if (value instanceof String raw) {
      text = raw.trim().toUpperCase(Locale.ROOT);
    } else if (value instanceof Number number) {
      text = number.toString().trim().toUpperCase(Locale.ROOT);
    } else {
      throw new Invalid(CODE);
    }
    if (text.length() != 8) {
      throw new Invalid(CODE);
    }
    for (int index = 0; index < text.length(); index++) {
      if (ALPHABET.indexOf(text.charAt(index)) < 0) {
        throw new Invalid(CODE);
      }
    }
    return text;
  }

  public static Link judge(Snapshot mine, Snapshot owner, boolean ordered) {
    if (owner == null) {
      return Link.MISSING;
    }
    if (owner.id().equals(mine.id())) {
      return Link.OWN;
    }
    if (mine.referredBy() != null) {
      return Link.ALREADY;
    }
    if (ordered) {
      return Link.ORDERED;
    }
    if (mine.id().equals(owner.referredBy())) {
      return Link.MUTUAL;
    }
    return Link.OK;
  }
}
