package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.RideOfferRules;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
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
 * nearby order that is still looking for a rider. The rider approves or denies that request.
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
    private final Clock clock;

    public RideOfferService(
            RiderRideOfferStore offers,
            OrderStore orders,
            RiderOrderService riderOrders,
            RiderLocationIndex locations,
            RiderLive live,
            DispatchSettings dispatch,
            Clock clock) {
        this.offers = offers;
        this.orders = orders;
        this.riderOrders = riderOrders;
        this.locations = locations;
        this.live = live;
        this.dispatch = dispatch;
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
        Optional<RiderRideOfferStore.RideOffer> held = offers.lockOffered(riderId);
        if (held.isPresent()) {
            RiderRideOfferStore.RideOffer offer = held.get();
            if (offer.expiresAt().isAfter(now) && assigning(offer.orderId())) {
                return view(offer);
            }
            offers.expire(riderId, offer.orderId(), now);
        }
        Set<UUID> denied = offers.deniedOrders(riderId);
        List<RideOfferRules.Candidate> candidates = candidates(locations.get(riderId), denied);
        Optional<RideOfferRules.Attached> chosen = RideOfferRules.nearest(candidates, now, dispatch.windowSeconds());
        if (chosen.isEmpty()) {
            return none();
        }
        RideOfferRules.Attached attached = chosen.get();
        int wrote = offers.saveOffered(
                riderId,
                attached.orderId(),
                attached.distanceMeters(),
                attached.durationSeconds(),
                attached.expiresAt(),
                now);
        if (wrote != 1) {
            return none();
        }
        log.info("Offered ride rider={} order={} meters={}", riderId, attached.orderId(), attached.distanceMeters());
        return new RideOfferViews.Poll(
                dispatch.pollSeconds(),
                new RideOfferViews.Offer(
                        attached.orderId(),
                        attached.distanceMeters(),
                        attached.durationSeconds(),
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

    private RideOfferViews.Poll view(RiderRideOfferStore.RideOffer offer) {
        return new RideOfferViews.Poll(
                dispatch.pollSeconds(),
                new RideOfferViews.Offer(
                        offer.orderId(), offer.distanceMeters(), offer.durationSeconds(), offer.expiresAt()));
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
