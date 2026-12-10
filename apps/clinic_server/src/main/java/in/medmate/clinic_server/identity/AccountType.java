package in.medmate.clinic_server.identity;

import java.util.Locale;

public enum AccountType {
    ADMIN,
    CLINIC;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static AccountType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
