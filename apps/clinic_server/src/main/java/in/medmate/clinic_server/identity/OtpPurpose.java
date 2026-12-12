package in.medmate.clinic_server.identity;

import java.util.Locale;

public enum OtpPurpose {
    SIGNUP,
    LOGIN;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }
}
