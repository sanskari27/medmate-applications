package in.medmate.pharmacy_server.riders.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderLiveTest {

    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-000000000011");
    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-000000000022");
    private static final Instant NOW = Instant.parse("2026-06-01T00:10:00Z");

    @Test
    void idleSweepSkipsARiderWhoHasAnActiveOrder() {
        MemoryRiderLocationIndex index = new MemoryRiderLocationIndex();
        RiderLive live = new RiderLive(index);
        live.goOnline(RIDER);
        live.sync(ORDER, RIDER);
        assertThat(live.idleRiders(NOW)).isEmpty();
    }

    @Test
    void reconcileReappliesACommitThatLandedDuringTheLoad() {
        RiderLive live = new RiderLive(new MemoryRiderLocationIndex());
        long noted = live.startReconcile();
        live.sync(ORDER, RIDER);
        live.finishReconcile(Map.of(), noted);
        assertThat(live.activeOrder(RIDER)).isEqualTo(ORDER);
    }

    @Test
    void aFixForAnotherOrderIsNotDelivered() {
        InProcessLocationBus bus = new InProcessLocationBus();
        UUID other = UUID.fromString("00000000-0000-4000-8000-000000000033");
        boolean[] delivered = {false};
        bus.add(RIDER, new TrackSubscription() {
            @Override
            public UUID orderId() {
                return other;
            }

            @Override
            public void onFix(RiderFix fix) {
                delivered[0] = true;
            }
        });
        RiderFix fix = new RiderFix(RIDER, 1, 2, null, null, null, NOW);
        if (bus.watching(RIDER, ORDER)) {
            bus.publish(fix, ORDER);
        }
        assertThat(delivered[0]).isFalse();
        assertThat(bus.watching(RIDER, other)).isTrue();
    }
}
