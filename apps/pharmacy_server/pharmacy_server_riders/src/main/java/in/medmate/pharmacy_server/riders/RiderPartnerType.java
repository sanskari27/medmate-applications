package in.medmate.pharmacy_server.riders;

import java.util.Locale;

public enum RiderPartnerType {
    DELIVERY_PARTNER,
    MEDMATE_EMPLOYEE;

    public String wire() {
        return name();
    }

    public static RiderPartnerType parse(String raw) {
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
