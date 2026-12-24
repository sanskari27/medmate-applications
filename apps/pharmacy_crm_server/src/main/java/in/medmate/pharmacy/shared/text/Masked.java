package in.medmate.pharmacy.shared.text;

/** Hides an identity, bank or phone number, but keeps the end so that people can compare it. */
public final class Masked {

  Masked() {}

  /**
   * The start of the name and the whole handle, such as "ra•••@okaxis". The last characters of a
   * UPI id name only the bank, and many people share it. Never more than half of the name shows.
   */
  public static String upi(String value) {
    int at = value == null ? -1 : value.trim().indexOf('@');
    if (at < 0) {
      return tail(value);
    }
    String text = value.trim();
    return text.substring(0, Math.min(2, at / 2)) + "•••" + text.substring(at);
  }

  /** The last 4 characters. A short value is hidden whole. */
  public static String tail(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String text = value.trim();
    return text.length() < 8 ? "••••" : "•••• " + text.substring(text.length() - 4);
  }
}
