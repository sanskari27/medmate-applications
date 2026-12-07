package in.medmate.pharmacy_server.orders;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Picks the nearest open order a polling rider can be offered. No database and no network. */
public final class RideOfferRules {

    /** A rider who rejected an offer can be offered that same order again after this long. */
    public static final int DENIAL_HOLD_SECONDS = 300;

    private RideOfferRules() {}

    /** True while a rejection recorded at {@code deniedAt} should keep the order away from that rider. */
    public static boolean denialStillBlocks(Instant deniedAt, Instant now) {
        return deniedAt != null && deniedAt.plusSeconds(DENIAL_HOLD_SECONDS).isAfter(now);
    }

    public record Candidate(UUID orderId, double distanceKm, double radiusKm) {}

    public record Attached(UUID orderId, int distanceMeters, int durationSeconds, Instant expiresAt) {}

    public static Optional<Attached> nearest(List<Candidate> candidates, Instant now, int windowSeconds) {
        Candidate best = null;
        if (candidates != null) {
            for (Candidate candidate : candidates) {
                if (candidate.distanceKm() > candidate.radiusKm()) {
                    continue;
                }
                if (best == null || closer(candidate, best)) {
                    best = candidate;
                }
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        int meters = (int) Math.round(best.distanceKm() * 1000);
        int seconds = OrderRules.deliveryMinutes(best.distanceKm()) * 60;
        return Optional.of(new Attached(best.orderId(), meters, seconds, now.plusSeconds(windowSeconds)));
    }

    private static boolean closer(Candidate candidate, Candidate best) {
        int byDistance = Double.compare(candidate.distanceKm(), best.distanceKm());
        if (byDistance != 0) {
            return byDistance < 0;
        }
        return candidate.orderId().compareTo(best.orderId()) < 0;
    }
}
