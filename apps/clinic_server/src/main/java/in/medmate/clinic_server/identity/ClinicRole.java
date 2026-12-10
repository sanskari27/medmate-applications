package in.medmate.clinic_server.identity;

import java.util.Locale;

public enum ClinicRole {
    OWNER,
    STAFF;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }
}
