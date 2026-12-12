package in.medmate.clinic_server.identity;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Emails {

    private static final Pattern ADDRESS = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private Emails() {}

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (!ADDRESS.matcher(value).matches()) {
            return null;
        }
        return value;
    }
}
