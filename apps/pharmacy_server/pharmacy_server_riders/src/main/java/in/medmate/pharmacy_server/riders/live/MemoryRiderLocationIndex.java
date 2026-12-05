package in.medmate.pharmacy_server.riders.live;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MemoryRiderLocationIndex implements RiderLocationIndex {

    private final ConcurrentHashMap<UUID, RiderFix> fixes = new ConcurrentHashMap<>();

    @Override
    public Put put(RiderFix fix) {
        RiderFix[] stored = new RiderFix[1];
        fixes.compute(fix.riderId(), (id, previous) -> {
            if (previous != null && RiderLocationRules.tooSoon(previous.recordedAt(), fix.recordedAt())) {
                stored[0] = previous;
                return previous;
            }
            stored[0] = fix;
            return fix;
        });
        return stored[0] == fix ? Put.STORED : Put.TOO_SOON;
    }

    @Override
    public RiderFix get(UUID riderId) {
        return fixes.get(riderId);
    }

    @Override
    public void remove(UUID riderId) {
        fixes.remove(riderId);
    }

    @Override
    public void removeAll(Collection<UUID> riderIds) {
        for (UUID riderId : riderIds) {
            fixes.remove(riderId);
        }
    }

    @Override
    public Collection<RiderFix> all() {
        return List.copyOf(fixes.values());
    }

    @Override
    public List<RiderFix> nearby(double latitude, double longitude, double radiusKm, Instant now) {
        return RiderLocationRules.nearby(fixes.values(), latitude, longitude, radiusKm, now);
    }
}
