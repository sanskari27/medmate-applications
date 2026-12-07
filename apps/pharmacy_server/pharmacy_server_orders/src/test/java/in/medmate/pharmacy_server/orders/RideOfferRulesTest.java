package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RideOfferRulesTest {

    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");
    private static final UUID NEAR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID FAR = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID TIE = UUID.fromString("00000000-0000-4000-8000-000000000003");

    @Test
    void theNearestOrderInsideTheRadiusIsAttached() {
        Optional<RideOfferRules.Attached> attached = RideOfferRules.nearest(
                List.of(new RideOfferRules.Candidate(FAR, 6.0, 8.0), new RideOfferRules.Candidate(NEAR, 1.2, 8.0)),
                NOW,
                45);

        assertThat(attached).contains(new RideOfferRules.Attached(NEAR, 1200, 20 * 60, NOW.plusSeconds(45)));
    }

    @Test
    void anOrderOutsideItsRadiusIsSkipped() {
        Optional<RideOfferRules.Attached> attached =
                RideOfferRules.nearest(List.of(new RideOfferRules.Candidate(FAR, 9.0, 8.0)), NOW, 45);

        assertThat(attached).isEmpty();
    }

    @Test
    void theSameDistanceKeepsTheLowerOrderId() {
        Optional<RideOfferRules.Attached> attached = RideOfferRules.nearest(
                List.of(new RideOfferRules.Candidate(TIE, 2.0, 8.0), new RideOfferRules.Candidate(NEAR, 2.0, 8.0)),
                NOW,
                45);

        assertThat(attached).isPresent();
        assertThat(attached.get().orderId()).isEqualTo(NEAR);
    }

    @Test
    void aRejectionBlocksTheSameOrderForFiveMinutes() {
        Instant deniedAt = NOW.minusSeconds(RideOfferRules.DENIAL_HOLD_SECONDS);

        assertThat(RideOfferRules.denialStillBlocks(deniedAt.plusSeconds(1), NOW))
                .isTrue();
        assertThat(RideOfferRules.denialStillBlocks(deniedAt, NOW)).isFalse();
        assertThat(RideOfferRules.denialStillBlocks(null, NOW)).isFalse();
    }
}
