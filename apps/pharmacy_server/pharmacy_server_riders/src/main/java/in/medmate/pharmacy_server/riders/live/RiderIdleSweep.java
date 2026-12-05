package in.medmate.pharmacy_server.riders.live;

import in.medmate.pharmacy_server.riders.store.RiderStore;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "identity-it"})
public class RiderIdleSweep {

    private final RiderLive live;
    private final RiderStore riders;
    private final Clock clock;

    public RiderIdleSweep(RiderLive live, RiderStore riders, Clock clock) {
        this.live = live;
        this.riders = riders;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void sweep() {
        List<UUID> silent = live.idleRiders(clock.instant());
        if (silent.isEmpty()) {
            return;
        }
        live.drop(silent);
        riders.markOffline(silent, clock.instant());
    }
}
