package in.medmate.pharmacy.domain.identity;

import java.util.regex.Pattern;

/** The one check of an email address, for the forms and for sending. */
public final class EmailAddresses {

  /** Without line breaks, names or a second address, so that nothing reaches the mail headers. */
  private static final Pattern ADDRESS =
      Pattern.compile(
          "(?=[^@]{1,64}@)[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(\\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
              + "@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+");

  EmailAddresses() {}

  /** The address without spaces around it, or null when no email can go there. */
  public static String clean(String raw) {
    String address = raw == null ? "" : raw.trim();
    return address.length() <= 254 && ADDRESS.matcher(address).matches() ? address : null;
  }
}
