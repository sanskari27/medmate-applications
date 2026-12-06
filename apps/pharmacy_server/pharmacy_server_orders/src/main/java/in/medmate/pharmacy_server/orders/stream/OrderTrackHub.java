package in.medmate.pharmacy_server.orders.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.web.OrderTrackingService;
import in.medmate.pharmacy_server.riders.live.LocationBus;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.TrackSubscription;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
@Profile({"local", "prod", "identity-it"})
public class OrderTrackHub {

    private final LocationBus bus;
    private final OrderTrackingService tracking;
    private final ObjectMapper json;
    private final ScheduledExecutorService heartbeats;
    private final int heartbeatSeconds;
    private final Map<String, Watch> watches = new ConcurrentHashMap<>();

    public OrderTrackHub(
            LocationBus bus,
            OrderTrackingService tracking,
            ObjectMapper json,
            org.springframework.core.env.Environment environment) {
        this.bus = bus;
        this.tracking = tracking;
        this.json = json;
        this.heartbeatSeconds = environment.getProperty("medmate.tracking.heartbeat-seconds", Integer.class, 25);
        this.heartbeats = Executors.newScheduledThreadPool(4, task -> {
            Thread thread = new Thread(task, "order-track");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void watch(WebSocketSession session, UUID riderId, UUID orderId) {
        Watch watch = new Watch(orderId, riderId, session);
        Watch previous = watches.put(session.getId(), watch);
        if (previous != null) {
            bus.remove(previous);
        }
        bus.add(riderId, watch);
        watch.beats =
                heartbeats.scheduleAtFixedRate(watch::heartbeat, heartbeatSeconds, heartbeatSeconds, TimeUnit.SECONDS);
    }

    public void forget(WebSocketSession session) {
        Watch watch = watches.remove(session.getId());
        if (watch != null) {
            bus.remove(watch);
            watch.stop();
        }
    }

    public void follow(UUID orderId, UUID riderId) {
        for (Watch watch : watches.values()) {
            if (!orderId.equals(watch.orderId) || riderId == null || riderId.equals(watch.riderId)) {
                continue;
            }
            bus.remove(watch);
            watch.riderId = riderId;
            bus.add(riderId, watch);
        }
    }

    public void status(UUID orderId, String status) {
        String payload = "{\"type\":\"status\",\"status\":\"" + status + "\"}";
        for (Watch watch : watches.values()) {
            if (orderId.equals(watch.orderId)) {
                watch.send(payload);
            }
        }
    }

    public void finish(UUID orderId, String status) {
        String type = OrderRules.DELIVERED.equals(status) ? "delivered" : "cancelled";
        for (Watch watch : watches.values()) {
            if (orderId.equals(watch.orderId)) {
                watch.send("{\"type\":\"" + type + "\"}");
                bus.remove(watch);
                watches.remove(watch.session.getId());
                watch.stop();
            }
        }
    }

    private final class Watch implements TrackSubscription {
        private final UUID orderId;
        private volatile UUID riderId;
        private final WebSocketSession session;
        private final FixQueue queue = new FixQueue();
        private volatile ScheduledFuture<?> beats;
        private final ExecutorService sender = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "order-track-send");
            thread.setDaemon(true);
            return thread;
        });

        private Watch(UUID orderId, UUID riderId, WebSocketSession session) {
            this.orderId = orderId;
            this.riderId = riderId;
            this.session = session;
        }

        @Override
        public UUID orderId() {
            return orderId;
        }

        @Override
        public void onFix(RiderFix fix) {
            try {
                queue.offer(json.writeValueAsString(tracking.payload(orderId, fix)));
            } catch (IOException exception) {
                return;
            }
            sender.execute(this::flush);
        }

        private void flush() {
            String payload = queue.poll();
            if (payload != null) {
                send(payload);
            }
        }

        private void stop() {
            if (beats != null) {
                beats.cancel(false);
            }
            sender.shutdownNow();
        }

        private void heartbeat() {
            send("{\"type\":\"heartbeat\"}");
        }

        private void send(String payload) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(payload));
                }
            } catch (IOException | IllegalStateException exception) {
                forget(session);
            }
        }
    }
}
