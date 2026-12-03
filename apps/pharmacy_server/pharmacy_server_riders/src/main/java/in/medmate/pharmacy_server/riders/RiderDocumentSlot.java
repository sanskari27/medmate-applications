package in.medmate.pharmacy_server.riders;

import java.util.Locale;

public enum RiderDocumentSlot {
    AADHAAR,
    PAN,
    DRIVING_LICENCE,
    REGISTRATION_CERTIFICATE,
    INSURANCE;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean required() {
        return this != INSURANCE;
    }

    public static RiderDocumentSlot parse(String raw) {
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
