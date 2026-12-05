package in.medmate.pharmacy_server.riders.live;

import java.time.Instant;
import java.util.UUID;

/** Latest location for one rider. Replaced in place; never a history row. */
public record RiderFix(
        UUID riderId,
        double latitude,
        double longitude,
        Double accuracy,
        Double speed,
        Double heading,
        Instant recordedAt) {}
