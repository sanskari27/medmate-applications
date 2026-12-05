package in.medmate.pharmacy_server.riders.live;

import in.medmate.pharmacy_server.riders.store.RiderStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "identity-it"})
@Order(0)
public class RiderLiveStartup implements ApplicationRunner {

    private final RiderStore riders;
    private final RiderLive live;

    public RiderLiveStartup(RiderStore riders, RiderLive live) {
        this.riders = riders;
        this.live = live;
    }

    @Override
    public void run(ApplicationArguments args) {
        live.loadOnline(riders.onlineApproved());
    }
}
