package in.medmate.pharmacy_server.orders;

import java.time.Instant;

/** What the scheduler does after a wave notifies zero or more riders. */
public final class OfferWaveRules {

    private OfferWaveRules() {}

    public record Decision(String nextAction, Instant nextAt, boolean close, String zeroTag, int wave) {}

    public static Decision afterNotify(String action, int notified, Instant createdAt, Instant now, int windowSeconds) {
        Instant later = now.plusSeconds(windowSeconds);
        Instant minimum = createdAt.plusSeconds(windowSeconds);
        if ("NEAR".equals(action)) {
            if (notified > 0) {
                return new Decision("WIDE", later, false, null, 1);
            }
            return new Decision("WIDE", now, false, "near", 1);
        }
        if ("WIDE".equals(action)) {
            if (notified > 0) {
                return new Decision("GRACE", later, false, null, 2);
            }
            if (minimum.isAfter(now)) {
                return new Decision("WIDE_RETRY", minimum, false, "wide", 2);
            }
            return new Decision(null, null, true, "wide", 2);
        }
        if ("WIDE_RETRY".equals(action)) {
            if (notified > 0) {
                return new Decision("GRACE", later, false, null, 2);
            }
            return new Decision(null, null, true, "wide_retry", 2);
        }
        return new Decision(null, null, true, null, 2);
    }
}
