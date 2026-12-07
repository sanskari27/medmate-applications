package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.RideOfferRules;
import in.medmate.pharmacy_server.orders.RiderPay;
import in.medmate.pharmacy_server.orders.TripMeasure;
import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.RiderWorkRates;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.riders.store.RiderWorkRatesStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fallback when a push never arrives. An online rider polls, and the server attaches at most one
 * nearby order that is still looking for a rider. The rider approves or denies that request. A
 * denial is kept for five minutes, then dropped so the same order can be offered again.
 */
@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class RideOfferService {

    private static final Logger log = LoggerFactory.getLogger(RideOfferService.class);

    private final RiderRideOfferStore offers;
    private final OrderStore orders;
    private final RiderOrderService riderOrders;
    private final RiderLocationIndex locations;
    private final RiderLive live;
    private final DispatchSettings dispatch;
    private final RoadMatrix roads;
    private final RiderWorkRatesStore rates;
    private final Clock clock;

    public RideOfferService(
            RiderRideOfferStore offers,
            OrderStore orders,
            RiderOrderService riderOrders,
            RiderLocationIndex locations,
            RiderLive live,
            DispatchSettings dispatch,
            RoadMatrix roads,
            RiderWorkRatesStore rates,
            Clock clock) {
        this.offers = offers;
        this.orders = orders;
        this.riderOrders = riderOrders;
        this.locations = locations;
        this.live = live;
        this.dispatch = dispatch;
        this.roads = roads;
        this.rates = rates;
        this.clock = clock;
    }

    @Transactional
    public RideOfferViews.Poll poll(AccountPrincipal actor) {
        requireRider(actor);
        Instant now = clock.instant();
        if (!ready(actor.id(), now)) {
            return none();
        }
        return attach(actor.id(), now);
    }

    @Transactional
    public OrderViews.Order approve(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        Instant now = clock.instant();
        offers.lockRider(actor.id());
        RiderRideOfferStore.RideOffer offer = offers.lock(actor.id(), orderId).orElseThrow(RideOfferService::missing);
        if (!"OFFERED".equals(offer.status())) {
            throw missing();
        }
        if (!offer.expiresAt().isAfter(now)) {
            throw conflict("Ride offer has expired");
        }
        orders.setRiderEarn(orderId, offer.earnRupees());
        return riderOrders.claim(actor, orderId);
    }

    @Transactional
    public RideOfferViews.Poll deny(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        Instant now = clock.instant();
        offers.lockRider(actor.id());
        if (!offers.deny(actor.id(), orderId, now)) {
            throw missing();
        }
        if (!ready(actor.id(), now)) {
            return none();
        }
        return attach(actor.id(), now);
    }

    private RideOfferViews.Poll attach(UUID riderId, Instant now) {
        offers.lockRider(riderId);
        Instant denialCutoff = now.minusSeconds(RideOfferRules.DENIAL_HOLD_SECONDS);
        offers.releaseExpiredDenials(denialCutoff, now);
        Optional<RiderRideOfferStore.RideOffer> held = offers.lockOffered(riderId);
        if (held.isPresent()) {
            RiderRideOfferStore.RideOffer offer = held.get();
            if (offer.expiresAt().isAfter(now) && assigning(offer.orderId())) {
                return view(riderId, offer);
            }
            offers.expire(riderId, offer.orderId(), now);
        }
        Set<UUID> denied = offers.deniedOrders(riderId, denialCutoff);
        List<RideOfferRules.Candidate> candidates = candidates(locations.get(riderId), denied);
        Optional<RideOfferRules.Attached> chosen = RideOfferRules.nearest(candidates, now, dispatch.windowSeconds());
        if (chosen.isEmpty()) {
            return none();
        }
        RideOfferRules.Attached attached = chosen.get();
        OrderStore.OfferStop stop = nearestStop(orders.offerStops(attached.orderId()), locations.get(riderId));
        TripMeasure.Trip trip = tripFrom(stop);
        int earn = earnFor(trip.meters());
        int wrote = offers.saveOffered(
                riderId,
                attached.orderId(),
                attached.distanceMeters(),
                attached.durationSeconds(),
                trip.meters(),
                trip.seconds(),
                earn,
                attached.expiresAt(),
                now);
        if (wrote != 1) {
            return none();
        }
        log.info(
                "Offered ride rider={} order={} meters={} earn={}",
                riderId,
                attached.orderId(),
                attached.distanceMeters(),
                earn);
        return new RideOfferViews.Poll(
                dispatch.pollSeconds(),
                card(
                        attached.orderId(),
                        stop,
                        attached.distanceMeters(),
                        attached.durationSeconds(),
                        trip.meters(),
                        trip.seconds(),
                        earn,
                        attached.expiresAt()));
    }

    private List<RideOfferRules.Candidate> candidates(RiderFix fix, Set<UUID> denied) {
        Map<UUID, Double> nearest = new HashMap<>();
        Map<UUID, Double> radius = new HashMap<>();
        for (RiderRideOfferStore.OpenPin pin : offers.openPins()) {
            if (denied.contains(pin.orderId())) {
                continue;
            }
            double km =
                    RiderLocationRules.haversineKm(fix.latitude(), fix.longitude(), pin.latitude(), pin.longitude());
            nearest.merge(pin.orderId(), km, Math::min);
            radius.putIfAbsent(pin.orderId(), pin.radiusKm());
        }
        List<RideOfferRules.Candidate> candidates = new ArrayList<>();
        for (Map.Entry<UUID, Double> entry : nearest.entrySet()) {
            candidates.add(new RideOfferRules.Candidate(entry.getKey(), entry.getValue(), radius.get(entry.getKey())));
        }
        return candidates;
    }

    private boolean assigning(UUID orderId) {
        return orders.find(orderId)
                .filter(row -> OrderRules.ASSIGNING_RIDER.equals(row.status()) && row.riderAccountId() == null)
                .isPresent();
    }

    private boolean ready(UUID riderId, Instant now) {
        if (!live.online(riderId) || live.busy(riderId)) {
            return false;
        }
        RiderFix fix = locations.get(riderId);
        return fix != null && RiderLocationRules.fresh(fix.recordedAt(), now);
    }

    private RideOfferViews.Poll none() {
        return new RideOfferViews.Poll(dispatch.pollSeconds(), null);
    }

    private RideOfferViews.Poll view(UUID riderId, RiderRideOfferStore.RideOffer offer) {
        OrderStore.OfferStop stop = nearestStop(orders.offerStops(offer.orderId()), locations.get(riderId));
        return new RideOfferViews.Poll(
                dispatch.pollSeconds(),
                card(
                        offer.orderId(),
                        stop,
                        offer.distanceMeters(),
                        offer.durationSeconds(),
                        offer.tripMeters(),
                        offer.tripDurationSeconds(),
                        offer.earnRupees(),
                        offer.expiresAt()));
    }

    private int earnFor(int tripMeters) {
        RiderWorkRates.Amounts amounts = rates.read();
        if (amounts == null) amounts = RiderWorkRates.empty();
        return RiderPay.earnRupees(amounts.perOrderRupees(), amounts.perKmRupees(), tripMeters);
    }

    private TripMeasure.Trip tripFrom(OrderStore.OfferStop stop) {
        if (stop == null || stop.dropLat() == null || stop.dropLng() == null) {
            return new TripMeasure.Trip(0, 0);
        }
        return TripMeasure.between(roads, stop.pharmacyLat(), stop.pharmacyLng(), stop.dropLat(), stop.dropLng());
    }

    private static OrderStore.OfferStop nearestStop(List<OrderStore.OfferStop> stops, RiderFix fix) {
        if (stops == null || stops.isEmpty()) return null;
        OrderStore.OfferStop best = null;
        double bestKm = Double.MAX_VALUE;
        for (OrderStore.OfferStop stop : stops) {
            if (fix == null) return stop;
            double km = RiderLocationRules.haversineKm(
                    fix.latitude(), fix.longitude(), stop.pharmacyLat(), stop.pharmacyLng());
            if (best == null || km < bestKm) {
                best = stop;
                bestKm = km;
            }
        }
        return best;
    }

    private static RideOfferViews.Offer card(
            UUID orderId,
            OrderStore.OfferStop stop,
            int pickupMeters,
            int pickupSeconds,
            int tripMeters,
            int tripSeconds,
            int earnRupees,
            Instant expiresAt) {
        String name = stop == null || stop.pharmacyName() == null ? "" : stop.pharmacyName();
        String area = stop == null || stop.pharmacyCity() == null ? "" : stop.pharmacyCity();
        return new RideOfferViews.Offer(
                orderId,
                earnRupees,
                pickupMeters,
                pickupSeconds,
                tripMeters,
                tripSeconds,
                stop == null ? 0 : stop.pickupCount(),
                name,
                area,
                stop == null ? "" : RiderPay.dropArea(stop.dropLine2(), stop.dropCity()),
                stop != null && stop.requiresPrescription(),
                expiresAt,
                stop == null ? null : stop.pharmacyLat(),
                stop == null ? null : stop.pharmacyLng(),
                stop == null ? null : stop.dropLat(),
                stop == null ? null : stop.dropLng(),
                stop != null && "COD".equals(stop.paymentMethod()));
    }

    private static void requireRider(AccountPrincipal actor) {
        if (actor == null || actor.disabled() || actor.accountType() != AccountType.RIDER) {
            throw forbidden();
        }
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Ride offer was not found");
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }
}
