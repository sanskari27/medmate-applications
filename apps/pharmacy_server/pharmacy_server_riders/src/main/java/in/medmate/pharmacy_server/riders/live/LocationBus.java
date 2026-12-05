package in.medmate.pharmacy_server.riders.live;

import java.util.UUID;

/**
 * In-process seam for live tracking. A later move can publish the same fixes on Redis
 * without changing who calls {@link #watching} or {@link #publish}.
 */
public interface LocationBus {

    void add(UUID riderId, TrackSubscription subscription);

    void remove(TrackSubscription subscription);

    /** One map read. True when a subscriber is watching this rider's current order. */
    boolean watching(UUID riderId, UUID orderId);

    void publish(RiderFix fix, UUID orderId);
}
