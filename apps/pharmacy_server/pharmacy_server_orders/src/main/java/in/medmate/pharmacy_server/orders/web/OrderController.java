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
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/api/v1/customer/cart/checkout")
    public OrderViews.Order place(Authentication authentication) {
        return orders.place(Current.require(authentication));
    }

    @GetMapping("/api/v1/customer/orders")
    public OrderViews.OrderList mine(Authentication authentication) {
        return orders.mine(Current.require(authentication));
    }

    @GetMapping("/api/v1/customer/orders/{orderId}")
    public OrderViews.Order readMine(Authentication authentication, @PathVariable UUID orderId) {
        return orders.readMine(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/customer/orders/{orderId}/cancel")
    public OrderViews.Order cancel(Authentication authentication, @PathVariable UUID orderId) {
        return orders.cancel(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/customer/orders/{orderId}/payment/confirm")
    public OrderViews.Order confirmPayment(Authentication authentication, @PathVariable UUID orderId) {
        return orders.confirmPayment(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/customer/orders/{orderId}/payment")
    public OrderViews.Order reopenPayment(Authentication authentication, @PathVariable UUID orderId) {
        return orders.reopenPayment(Current.require(authentication), orderId);
    }
}
