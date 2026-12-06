package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.web.Current;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class RiderOrderController {

    private final RiderOrderService orders;

    public RiderOrderController(RiderOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/v1/rider/orders")
    public OrderViews.OrderList list(Authentication authentication) {
        return orders.list(Current.require(authentication));
    }

    @GetMapping("/api/v1/rider/orders/{orderId}")
    public OrderViews.Order read(Authentication authentication, @PathVariable UUID orderId) {
        return orders.read(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/claim")
    public OrderViews.Order claim(Authentication authentication, @PathVariable UUID orderId) {
        return orders.claim(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/arrived")
    public OrderViews.Order arrived(Authentication authentication, @PathVariable UUID orderId) {
        return orders.arrived(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/on-the-way")
    public OrderViews.Order onTheWay(Authentication authentication, @PathVariable UUID orderId) {
        return orders.onTheWay(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/deliver")
    public OrderViews.Order deliver(Authentication authentication, @PathVariable UUID orderId) {
        return orders.deliver(Current.require(authentication), orderId);
    }
}
