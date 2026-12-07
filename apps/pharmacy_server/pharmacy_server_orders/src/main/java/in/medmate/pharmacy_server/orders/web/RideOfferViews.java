package in.medmate.pharmacy_server.orders.web;

import java.time.Instant;
import java.util.UUID;

public final class RideOfferViews {

    private RideOfferViews() {}

    public record Offer(
            UUID orderId,
            int earnRupees,
            int distanceMeters,
            int durationSeconds,
            int tripMeters,
            int tripDurationSeconds,
            int pickupCount,
            String pharmacyName,
            String pharmacyArea,
            String dropArea,
            boolean requiresPrescription,
            Instant expiresAt,
            Double pharmacyLatitude,
            Double pharmacyLongitude,
            Double dropLatitude,
            Double dropLongitude,
            boolean cashOnDelivery) {}

    /** `offer` is null when nothing nearby can be attached. The app polls again after `pollAfterSeconds`. */
    public record Poll(int pollAfterSeconds, Offer offer) {}
}
