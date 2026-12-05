package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.orders.OrderAssignmentChanged;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.stream.OrderTrackHub;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile({"local", "prod", "identity-it"})
public class AssignmentSync {

    private final OrderStore orders;
    private final RiderLive live;
    private final OrderTrackHub hub;

    public AssignmentSync(OrderStore orders, RiderLive live, OrderTrackHub hub) {
        this.orders = orders;
        this.live = live;
        this.hub = hub;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(OrderAssignmentChanged event) {
        apply(event.orderId());
    }

    public void apply(java.util.UUID orderId) {
        OrderStore.OrderRow row = orders.find(orderId).orElse(null);
        if (row == null) {
            return;
        }
        boolean active =
                OrderRules.RIDER_ASSIGNED.equals(row.status()) || OrderRules.RIDER_ON_THE_WAY.equals(row.status());
        live.sync(orderId, active ? row.riderAccountId() : null);
        if (active && row.riderAccountId() != null) {
            hub.follow(orderId, row.riderAccountId());
        }
        if (OrderRules.DELIVERED.equals(row.status()) || OrderRules.CANCELLED.equals(row.status())) {
            hub.finish(orderId, row.status());
        }
    }
}
