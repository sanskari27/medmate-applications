package in.medmate.pharmacy_server.orders;

import java.time.Instant;

/**
 * What the scheduler does after a wave notifies zero or more riders. The search stays open: after
 * the near and wide passes, every later pass looks again after a short wait so a rider who becomes
 * free can still be offered the order.
 */
public final class OfferWaveRules {

    private OfferWaveRules() {}

    public record Decision(String nextAction, Instant nextAt, boolean close, String zeroTag, int wave) {}

    public static Decision afterNotify(
            String action, int notified, Instant createdAt, Instant now, int windowSeconds, int retrySeconds) {
        Instant later = now.plusSeconds(windowSeconds);
        Instant soon = now.plusSeconds(Math.max(retrySeconds, 1));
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
            return new Decision("WIDE_RETRY", soon, false, "wide", 2);
        }
        String tag = notified == 0 ? ("GRACE".equals(action) ? "grace" : "wide_retry") : null;
        return new Decision("WIDE_RETRY", soon, false, tag, 3);
    }
}
