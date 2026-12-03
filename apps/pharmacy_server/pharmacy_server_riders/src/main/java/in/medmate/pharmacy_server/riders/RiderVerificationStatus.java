package in.medmate.pharmacy_server.riders;

import java.util.Locale;

public enum RiderVerificationStatus {
    INCOMPLETE,
    PENDING,
    APPROVED,
    REJECTED;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RiderVerificationStatus parse(String raw) {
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
