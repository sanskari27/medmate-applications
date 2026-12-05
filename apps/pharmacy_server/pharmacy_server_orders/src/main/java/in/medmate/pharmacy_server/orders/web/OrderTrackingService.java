package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod", "identity-it"})
public class OrderTrackingService {

    private final OrderStore orders;
    private final RiderLocationIndex locations;
    private final RiderLive live;
    private final RoadMatrix roads;
    private final Executor dispatch;
    private final Clock clock;
    private final ConcurrentHashMap<UUID, Cached> eta = new ConcurrentHashMap<>();
    private final ConcurrentHashMap.KeySetView<UUID, Boolean> refreshing = ConcurrentHashMap.newKeySet();

    public OrderTrackingService(
            OrderStore orders,
            RiderLocationIndex locations,
            RiderLive live,
            RoadMatrix roads,
            @Qualifier("dispatchExecutor") Executor dispatch,
            Clock clock) {
        this.orders = orders;
        this.locations = locations;
        this.live = live;
        this.roads = roads;
        this.dispatch = dispatch;
        this.clock = clock;
    }

    public Snapshot read(AccountPrincipal actor, UUID orderId) {
        OrderStore.OrderRow order = owned(actor, orderId);
        RiderFix fix = fresh(order);
        Eta quote = quote(order, fix, true);
        return snapshot(order, fix, quote);
    }

    public Map<String, Object> payload(UUID orderId, RiderFix fix) {
        OrderStore.OrderRow order = orders.find(orderId).orElse(null);
        Eta quote = order == null ? new Eta(null, null) : quote(order, fix, true);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "fix");
        body.put("latitude", fix.latitude());
        body.put("longitude", fix.longitude());
        body.put("accuracy", fix.accuracy());
        body.put("speed", fix.speed());
        body.put("heading", fix.heading());
        body.put("recordedAt", fix.recordedAt().toString());
        body.put("distanceMeters", quote.meters());
        body.put("durationSeconds", quote.seconds());
        return body;
    }

    public boolean trackable(OrderStore.OrderRow order, AccountPrincipal actor) {
        return actor != null
                && !actor.disabled()
                && actor.accountType() == AccountType.CUSTOMER
                && actor.id().equals(order.accountId())
                && order.riderAccountId() != null
                && (OrderRules.RIDER_ASSIGNED.equals(order.status())
                        || OrderRules.RIDER_ON_THE_WAY.equals(order.status()));
    }

    private Snapshot snapshot(OrderStore.OrderRow order, RiderFix fix, Eta quote) {
        return new Snapshot(
                order.status(),
                order.riderAccountId() == null ? null : order.riderAccountId().toString(),
                fix == null ? null : fix.latitude(),
                fix == null ? null : fix.longitude(),
                fix == null ? null : fix.accuracy(),
                fix == null ? null : fix.speed(),
                fix == null ? null : fix.heading(),
                fix == null ? null : fix.recordedAt().toString(),
                quote.meters(),
                quote.seconds());
    }

    private RiderFix fresh(OrderStore.OrderRow order) {
        if (order.riderAccountId() == null) {
            return null;
        }
        RiderFix fix = locations.get(order.riderAccountId());
        if (fix == null || !RiderLocationRules.fresh(fix.recordedAt(), clock.instant())) {
            return null;
        }
        if (!order.id().equals(live.activeOrder(order.riderAccountId()))) {
            return fix;
        }
        return fix;
    }

    private Eta quote(OrderStore.OrderRow order, RiderFix fix, boolean refresh) {
        if (fix == null) {
            return new Eta(null, null);
        }
        OrderStore.Geo destination = destination(order);
        if (destination.latitude() == null || destination.longitude() == null) {
            return new Eta(null, null);
        }
        Cached cached = eta.get(order.id());
        Instant now = clock.instant();
        if (cached != null
                && order.status().equals(cached.status())
                && !cached.at().isBefore(now.minusSeconds(60))) {
            return new Eta(cached.meters(), cached.seconds());
        }
        if (refresh) {
            refresh(order.id());
        }
        double km = RiderLocationRules.haversineKm(
                fix.latitude(), fix.longitude(), destination.latitude(), destination.longitude());
        return new Eta((int) Math.round(km * 1000), OrderRules.deliveryMinutes(km) * 60);
    }

    private void refresh(UUID orderId) {
        if (!refreshing.add(orderId)) {
            return;
        }
        try {
            dispatch.execute(() -> {
                try {
                    compute(orderId);
                } finally {
                    refreshing.remove(orderId);
                }
            });
        } catch (RuntimeException exception) {
            refreshing.remove(orderId);
        }
    }

    private void compute(UUID orderId) {
        OrderStore.OrderRow order = orders.find(orderId).orElse(null);
        if (order == null || order.riderAccountId() == null) {
            return;
        }
        RiderFix fix = locations.get(order.riderAccountId());
        if (fix == null) {
            return;
        }
        OrderStore.Geo destination = destination(order);
        if (destination.latitude() == null) {
            return;
        }
        int meters;
        int seconds;
        Optional<java.util.List<RoadMatrix.Leg>> matrix = roads.driving(
                java.util.List.of(new RoadMatrix.Pin(fix.latitude(), fix.longitude())),
                new RoadMatrix.Pin(destination.latitude(), destination.longitude()));
        if (matrix.isPresent() && !matrix.get().isEmpty()) {
            meters = matrix.get().get(0).distanceMeters();
            seconds = matrix.get().get(0).durationSeconds();
        } else {
            Eta fallback = quote(order, fix, false);
            if (fallback.meters() == null) {
                return;
            }
            meters = fallback.meters();
            seconds = fallback.seconds();
        }
        eta.put(order.id(), new Cached(order.status(), meters, seconds, clock.instant()));
    }

    private OrderStore.Geo destination(OrderStore.OrderRow order) {
        if (OrderRules.RIDER_ON_THE_WAY.equals(order.status())) {
            return orders.addressPin(order.addressId()).orElse(new OrderStore.Geo(null, null));
        }
        for (OrderStore.Geo pin : orders.orderPins(order.id())) {
            if (pin.latitude() != null && pin.longitude() != null) {
                return pin;
            }
        }
        return new OrderStore.Geo(null, null);
    }

    private OrderStore.OrderRow owned(AccountPrincipal actor, UUID orderId) {
        if (actor == null || actor.disabled() || actor.accountType() != AccountType.CUSTOMER) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
        }
        OrderStore.OrderRow order = orders.find(orderId).orElseThrow(OrderTrackingService::missing);
        if (!actor.id().equals(order.accountId())) {
            throw missing();
        }
        return order;
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Order was not found");
    }

    public record Snapshot(
            String status,
            String riderId,
            Double latitude,
            Double longitude,
            Double accuracy,
            Double speed,
            Double heading,
            String recordedAt,
            Integer distanceMeters,
            Integer durationSeconds) {}

    private record Eta(Integer meters, Integer seconds) {}

    private record Cached(String status, int meters, int seconds, Instant at) {}
}
