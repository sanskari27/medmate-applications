package in.medmate.pharmacy_server.riders.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderLocationRulesTest {

    private static final Instant NOW = Instant.parse("2026-06-01T00:00:30Z");
    private static final UUID NEAR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID FAR = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID STALE = UUID.fromString("00000000-0000-4000-8000-000000000003");

    @Test
    void rejectsBadCoordinatesAndMotion() {
        assertThat(RiderLocationRules.problem(null, 1.0, null, null, null)).isNotNull();
        assertThat(RiderLocationRules.problem(91.0, 0.0, null, null, null)).isNotNull();
        assertThat(RiderLocationRules.problem(12.0, 77.0, 1001.0, null, null)).isNotNull();
        assertThat(RiderLocationRules.problem(12.0, 77.0, null, 61.0, null)).isNotNull();
        assertThat(RiderLocationRules.problem(12.0, 77.0, null, null, 361.0)).isNotNull();
        assertThat(RiderLocationRules.problem(12.0, 77.0, null, null, null)).isNull();
    }

    @Test
    void rateLimitUsesServerTimeAndAMissingFixIsFree() {
        assertThat(RiderLocationRules.tooSoon(null, NOW)).isFalse();
        assertThat(RiderLocationRules.tooSoon(NOW.minusSeconds(1), NOW)).isTrue();
        assertThat(RiderLocationRules.tooSoon(NOW.minusSeconds(2), NOW)).isFalse();
    }

    @Test
    void nearbyUsesABoxThenHaversineAndDropsStaleFixes() {
        RiderFix near = new RiderFix(NEAR, 12.9716, 77.5946, null, null, null, NOW);
        RiderFix far = new RiderFix(FAR, 13.2, 77.6, null, null, null, NOW);
        RiderFix stale = new RiderFix(STALE, 12.9716, 77.5946, null, null, null, NOW.minusSeconds(31));
        List<RiderFix> found = RiderLocationRules.nearby(List.of(far, stale, near), 12.9716, 77.5946, 8, NOW);
        assertThat(found).extracting(RiderFix::riderId).containsExactly(NEAR);
        assertThat(RiderLocationRules.fresh(NOW.minusSeconds(30), NOW)).isTrue();
        assertThat(RiderLocationRules.idle(NOW.minusSeconds(181), NOW)).isTrue();
        assertThat(RiderLocationRules.idle(NOW.minusSeconds(180), NOW)).isFalse();
    }

    @Test
    void indexKeepsThePreviousFixWhenThePingIsTooSoon() {
        MemoryRiderLocationIndex index = new MemoryRiderLocationIndex();
        RiderFix first = new RiderFix(NEAR, 12.0, 77.0, null, null, null, NOW);
        RiderFix second = new RiderFix(NEAR, 12.1, 77.1, null, null, null, NOW.plusSeconds(1));
        assertThat(index.put(first)).isEqualTo(RiderLocationIndex.Put.STORED);
        assertThat(index.put(second)).isEqualTo(RiderLocationIndex.Put.TOO_SOON);
        assertThat(index.get(NEAR)).isEqualTo(first);
        RiderFix third = new RiderFix(NEAR, 12.2, 77.2, null, null, null, NOW.plusSeconds(3));
        assertThat(index.put(third)).isEqualTo(RiderLocationIndex.Put.STORED);
        index.remove(NEAR);
        assertThat(index.put(third)).isEqualTo(RiderLocationIndex.Put.STORED);
    }
}
