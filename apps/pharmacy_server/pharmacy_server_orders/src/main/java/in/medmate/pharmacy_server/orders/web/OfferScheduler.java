package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.orders.OfferDue;
import in.medmate.pharmacy_server.orders.RideOfferRules;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile({"local", "prod", "identity-it"})
public class OfferScheduler {

    private static final Logger log = LoggerFactory.getLogger(OfferScheduler.class);

    private final OrderOfferStore offers;
    private final RiderRideOfferStore rideOffers;
    private final OrderStore orders;
    private final RiderLive live;
    private final OfferDispatch dispatch;
    private final DispatchSettings settings;
    private final Executor executor;
    private final Clock clock;
    private Instant lastReconcile = Instant.EPOCH;

    public OfferScheduler(
            OrderOfferStore offers,
            RiderRideOfferStore rideOffers,
            OrderStore orders,
            RiderLive live,
            OfferDispatch dispatch,
            DispatchSettings settings,
            @Qualifier("dispatchExecutor") Executor executor,
            Clock clock) {
        this.offers = offers;
        this.rideOffers = rideOffers;
        this.orders = orders;
        this.live = live;
        this.dispatch = dispatch;
        this.settings = settings;
        this.executor = executor;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(OfferDue due) {
        submit(due.orderId());
    }

    @Scheduled(fixedDelay = 2_000, initialDelay = 2_000)
    public void poke() {
        Instant now = clock.instant();
        rideOffers.releaseExpiredDenials(now.minusSeconds(RideOfferRules.DENIAL_HOLD_SECONDS), now);
        if (lastReconcile.plusSeconds(60).isBefore(now)) {
            lastReconcile = now;
            long noted = live.startReconcile();
            HashMap<UUID, UUID> loaded = new HashMap<>();
            for (OrderStore.ActiveRider row : orders.activeRiders()) {
                loaded.put(row.riderId(), row.orderId());
            }
            live.finishReconcile(loaded, noted);
        }
        int resumed = offers.resumeAssigning(settings.widenKm(), now);
        if (resumed > 0) {
            log.info("Resumed rider search for {} assigning orders", resumed);
        }
        for (UUID orderId : offers.due(now)) {
            submit(orderId);
        }
    }

    private void submit(UUID orderId) {
        try {
            executor.execute(() -> dispatch.advance(orderId));
        } catch (RejectedExecutionException exception) {
            log.warn("Dispatch queue is full order={}", orderId);
        }
    }
}
