package in.medmate.pharmacy_server.riders.live;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

public final class InProcessLocationBus implements LocationBus {

    private final ConcurrentHashMap<UUID, CopyOnWriteArraySet<TrackSubscription>> listeners = new ConcurrentHashMap<>();

    @Override
    public void add(UUID riderId, TrackSubscription subscription) {
        listeners.computeIfAbsent(riderId, id -> new CopyOnWriteArraySet<>()).add(subscription);
    }

    @Override
    public void remove(TrackSubscription subscription) {
        listeners.values().forEach(set -> set.remove(subscription));
    }

    @Override
    public boolean watching(UUID riderId, UUID orderId) {
        Set<TrackSubscription> subscriptions = listeners.get(riderId);
        if (subscriptions == null || subscriptions.isEmpty()) {
            return false;
        }
        for (TrackSubscription subscription : subscriptions) {
            if (orderId.equals(subscription.orderId())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void publish(RiderFix fix, UUID orderId) {
        Set<TrackSubscription> subscriptions = listeners.get(fix.riderId());
        if (subscriptions == null) {
            return;
        }
        for (TrackSubscription subscription : subscriptions) {
            if (orderId.equals(subscription.orderId())) {
                subscription.onFix(fix);
            }
        }
    }
}
