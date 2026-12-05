package in.medmate.pharmacy_server.riders;

import in.medmate.pharmacy_server.riders.live.RiderLive;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component("riderLive")
@Profile({"local", "prod", "identity-it"})
public class RiderLiveHealth implements HealthIndicator {

    private final RiderLive live;

    public RiderLiveHealth(RiderLive live) {
        this.live = live;
    }

    @Override
    public Health health() {
        if (live.ready()) {
            return Health.up().build();
        }
        return Health.down().withDetail("riderLive", "loading").build();
    }
}
