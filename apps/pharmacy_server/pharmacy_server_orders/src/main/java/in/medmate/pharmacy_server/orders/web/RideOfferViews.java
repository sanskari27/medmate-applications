package in.medmate.pharmacy_server.orders.web;

import java.time.Instant;
import java.util.UUID;

public final class RideOfferViews {

    private RideOfferViews() {}

    public record Offer(UUID orderId, int distanceMeters, int durationSeconds, Instant expiresAt) {}

    /** `offer` is null when nothing nearby can be attached. The app polls again after `pollAfterSeconds`. */
    public record Poll(int pollAfterSeconds, Offer offer) {}
}
