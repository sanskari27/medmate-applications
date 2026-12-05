package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.orders.OfferCopy;
import in.medmate.pharmacy_server.orders.OfferWaveRules;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.shared.push.PushAudience;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Profile({"local", "prod", "identity-it"})
public class OfferDispatch {

    private static final Logger log = LoggerFactory.getLogger(OfferDispatch.class);

    private final OrderOfferStore offers;
    private final RiderRideOfferStore rideOffers;
    private final OrderStore orders;
    private final RiderLocationIndex locations;
    private final RiderLive live;
    private final RoadMatrix roads;
    private final DispatchSettings settings;
    private final OfferMetrics metrics;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TransactionTemplate tx;

    public OfferDispatch(
            OrderOfferStore offers,
            RiderRideOfferStore rideOffers,
            OrderStore orders,
            RiderLocationIndex locations,
            RiderLive live,
            RoadMatrix roads,
            DispatchSettings settings,
            OfferMetrics metrics,
            ApplicationEventPublisher events,
            Clock clock,
            PlatformTransactionManager transactions) {
        this.offers = offers;
        this.rideOffers = rideOffers;
        this.orders = orders;
        this.locations = locations;
        this.live = live;
        this.roads = roads;
        this.settings = settings;
        this.metrics = metrics;
        this.events = events;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    public void advance(UUID orderId) {
        Instant now = clock.instant();
        OrderOfferStore.Offer offer = tx.execute(
                status -> offers.lease(orderId, now, now.plusSeconds(30)).orElse(null));
        if (offer == null || offer.nextAction() == null) {
            return;
        }
        if ("GRACE".equals(offer.nextAction())) {
            close(orderId, now);
            return;
        }
        Ranked ranked = rank(orderId, offer, now);
        OfferWaveRules.Decision decision = OfferWaveRules.afterNotify(
                offer.nextAction(), ranked.notices().size(), offer.createdAt(), now, settings.windowSeconds());
        if (decision.zeroTag() != null) {
            log.info("Offer wave notified nobody order={} wave={}", orderId, decision.zeroTag());
            metrics.zero(decision.zeroTag());
        }
        if (decision.close()) {
            close(orderId, now);
            return;
        }
        Boolean wrote = tx.execute(status -> offers.apply(
                orderId,
                offer.nextAction(),
                decision.wave(),
                ranked.radiusKm(),
                decision.nextAction(),
                decision.nextAt(),
                ranked.ids(),
                now));
        if (!Boolean.TRUE.equals(wrote)) {
            return;
        }
        for (PushNotice notice : ranked.notices()) {
            events.publishEvent(notice);
        }
    }

    private void close(UUID orderId, Instant now) {
        Optional<UUID> customer = tx.execute(status -> offers.closeExhausted(orderId, OfferCopy.LOOKING, now));
        if (customer != null) {
            customer.ifPresent(id -> events.publishEvent(OfferCopy.stillLooking(id, orderId)));
        }
    }

    private Ranked rank(UUID orderId, OrderOfferStore.Offer offer, Instant now) {
        double radius = "NEAR".equals(offer.nextAction()) ? settings.radiusKm() : settings.widenKm();
        OrderStore.Geo pin = null;
        for (OrderStore.Geo candidate : orders.orderPins(orderId)) {
            if (candidate.latitude() != null && candidate.longitude() != null) {
                pin = candidate;
                break;
            }
        }
        if (pin == null) {
            return new Ranked(radius, List.of(), List.of());
        }
        List<RiderFix> nearby = locations.nearby(pin.latitude(), pin.longitude(), radius, now);
        Set<UUID> denied = nearby.isEmpty() ? Set.of() : rideOffers.deniedRiders(orderId);
        List<RiderFix> chosen = new ArrayList<>();
        for (RiderFix fix : nearby) {
            if (!live.online(fix.riderId())
                    || live.busy(fix.riderId())
                    || denied.contains(fix.riderId())
                    || offer.offeredRiderIds().contains(fix.riderId())) {
                continue;
            }
            chosen.add(fix);
            if (chosen.size() == settings.offerLimit()) {
                break;
            }
        }
        Map<UUID, RoadMatrix.Leg> legs = legs(chosen, pin);
        List<Scored> scored = new ArrayList<>();
        for (int i = 0; i < chosen.size(); i++) {
            RiderFix fix = chosen.get(i);
            RoadMatrix.Leg leg = legs.get(fix.riderId());
            double km =
                    RiderLocationRules.haversineKm(pin.latitude(), pin.longitude(), fix.latitude(), fix.longitude());
            int meters = leg == null ? (int) Math.round(km * 1000) : leg.distanceMeters();
            int seconds = leg == null ? OrderRules.deliveryMinutes(km) * 60 : leg.durationSeconds();
            scored.add(new Scored(fix.riderId(), meters, seconds));
        }
        scored.sort(java.util.Comparator.comparingInt(Scored::seconds));
        List<UUID> ids = new ArrayList<>();
        List<PushNotice> notices = new ArrayList<>();
        for (Scored rider : scored) {
            ids.add(rider.riderId());
            notices.add(new PushNotice(
                    rider.riderId(),
                    PushAudience.RIDER,
                    "New delivery",
                    rider.meters() + " m, " + Math.max(1, rider.seconds() / 60) + " min",
                    "order_available",
                    orderId.toString(),
                    Map.of(
                            "distanceMeters", Integer.toString(rider.meters()),
                            "durationSeconds", Integer.toString(rider.seconds()))));
        }
        return new Ranked(radius, ids, notices);
    }

    private Map<UUID, RoadMatrix.Leg> legs(List<RiderFix> riders, OrderStore.Geo pin) {
        Map<UUID, RoadMatrix.Leg> found = new HashMap<>();
        if (riders.isEmpty()) {
            return found;
        }
        List<RoadMatrix.Pin> origins = new ArrayList<>();
        for (RiderFix fix : riders) {
            origins.add(new RoadMatrix.Pin(fix.latitude(), fix.longitude()));
        }
        Optional<List<RoadMatrix.Leg>> matrix =
                roads.driving(origins, new RoadMatrix.Pin(pin.latitude(), pin.longitude()));
        if (matrix == null || matrix.isEmpty()) {
            return found;
        }
        for (RoadMatrix.Leg leg : matrix.get()) {
            if (leg.originIndex() >= 0 && leg.originIndex() < riders.size()) {
                found.put(riders.get(leg.originIndex()).riderId(), leg);
            }
        }
        return found;
    }

    private record Scored(UUID riderId, int meters, int seconds) {}

    private record Ranked(double radiusKm, List<UUID> ids, List<PushNotice> notices) {}
}
