package in.medmate.pharmacy_server.riders.live;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Online riders and the order each busy rider is carrying. Location fixes live in
 * {@link RiderLocationIndex}. Readiness stays down until both sets have been loaded.
 */
public final class RiderLive {

    private final RiderLocationIndex locations;
    private final Set<UUID> online = ConcurrentHashMap.newKeySet();
    private final AtomicReference<Map<UUID, UUID>> active = new AtomicReference<>(Map.of());
    private final Object reconcileLock = new Object();
    private final AtomicLong version = new AtomicLong();
    private final ConcurrentLinkedQueue<Change> buffer = new ConcurrentLinkedQueue<>();
    private boolean reconciling;
    private volatile boolean onlineReady;
    private volatile boolean ordersReady;

    public RiderLive(RiderLocationIndex locations) {
        this.locations = locations;
    }

    public boolean ready() {
        return onlineReady && ordersReady;
    }

    public boolean online(UUID riderId) {
        return online.contains(riderId);
    }

    public Set<UUID> onlineIds() {
        return Set.copyOf(online);
    }

    public UUID activeOrder(UUID riderId) {
        return active.get().get(riderId);
    }

    public boolean busy(UUID riderId) {
        return active.get().containsKey(riderId);
    }

    public void loadOnline(Collection<UUID> riderIds) {
        online.clear();
        online.addAll(riderIds);
        onlineReady = true;
    }

    public void loadActive(Map<UUID, UUID> riderToOrder) {
        synchronized (reconcileLock) {
            active.set(Map.copyOf(riderToOrder));
            ordersReady = true;
        }
    }

    public void markOnlineReady() {
        onlineReady = true;
    }

    public void markOrdersReady() {
        ordersReady = true;
    }

    public void goOnline(UUID riderId) {
        online.add(riderId);
    }

    public void goOffline(UUID riderId) {
        online.remove(riderId);
        locations.remove(riderId);
    }

    /** Puts the rider on the order, or clears every rider mapped to the order when {@code riderId} is null. */
    public void sync(UUID orderId, UUID riderId) {
        synchronized (reconcileLock) {
            long next = version.incrementAndGet();
            Map<UUID, UUID> updated = new HashMap<>(active.get());
            updated.entrySet().removeIf(entry -> orderId.equals(entry.getValue()));
            if (riderId != null) {
                updated.put(riderId, orderId);
            }
            active.set(Map.copyOf(updated));
            if (reconciling) {
                buffer.add(new Change(next, orderId, riderId));
            }
        }
    }

    /** Call before the database load. Returns the version to compare after the swap. */
    public long startReconcile() {
        synchronized (reconcileLock) {
            buffer.clear();
            reconciling = true;
            return version.get();
        }
    }

    /** Swaps in the loaded map, then reapplies commits that landed during the load. */
    public void finishReconcile(Map<UUID, UUID> loaded, long notedVersion) {
        synchronized (reconcileLock) {
            Map<UUID, UUID> next = new HashMap<>(loaded);
            for (Change change : buffer) {
                if (change.version() > notedVersion) {
                    next.entrySet().removeIf(entry -> change.orderId().equals(entry.getValue()));
                    if (change.riderId() != null) {
                        next.put(change.riderId(), change.orderId());
                    }
                }
            }
            active.set(Map.copyOf(next));
            buffer.clear();
            reconciling = false;
        }
    }

    public List<UUID> idleRiders(java.time.Instant now) {
        List<UUID> silent = new ArrayList<>();
        Map<UUID, UUID> busy = active.get();
        for (UUID riderId : online) {
            if (busy.containsKey(riderId)) {
                continue;
            }
            RiderFix fix = locations.get(riderId);
            if (RiderLocationRules.idle(fix == null ? null : fix.recordedAt(), now)) {
                silent.add(riderId);
            }
        }
        return silent;
    }

    public void drop(Collection<UUID> riderIds) {
        online.removeAll(riderIds);
        locations.removeAll(riderIds);
    }

    private record Change(long version, UUID orderId, UUID riderId) {}
}
