package in.medmate.pharmacy_server.riders.live;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Latest fix per rider. The ping path replaces one entry and returns. */
public interface RiderLocationIndex {

    enum Put {
        STORED,
        TOO_SOON
    }

    Put put(RiderFix fix);

    RiderFix get(UUID riderId);

    void remove(UUID riderId);

    void removeAll(Collection<UUID> riderIds);

    Collection<RiderFix> all();

    List<RiderFix> nearby(double latitude, double longitude, double radiusKm, Instant now);
}
