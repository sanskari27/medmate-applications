package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import java.util.HashMap;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "identity-it"})
@Order(1)
public class ActiveOrderStartup implements ApplicationRunner {

    private final OrderStore orders;
    private final RiderLive live;

    public ActiveOrderStartup(OrderStore orders, RiderLive live) {
        this.orders = orders;
        this.live = live;
    }

    @Override
    public void run(ApplicationArguments args) {
        HashMap<UUID, UUID> loaded = new HashMap<>();
        for (OrderStore.ActiveRider row : orders.activeRiders()) {
            loaded.put(row.riderId(), row.orderId());
        }
        live.loadActive(loaded);
    }
}
