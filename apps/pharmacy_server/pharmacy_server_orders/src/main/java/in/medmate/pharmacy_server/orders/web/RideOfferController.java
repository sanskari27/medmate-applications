package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.web.Current;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class RideOfferController {

    private final RideOfferService offers;

    public RideOfferController(RideOfferService offers) {
        this.offers = offers;
    }

    @PostMapping("/api/v1/rider/ride-offer/poll")
    public RideOfferViews.Poll poll(Authentication authentication) {
        return offers.poll(Current.require(authentication));
    }

    @PostMapping("/api/v1/rider/ride-offer/{orderId}/approve")
    public OrderViews.Order approve(Authentication authentication, @PathVariable UUID orderId) {
        return offers.approve(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/ride-offer/{orderId}/deny")
    public RideOfferViews.Poll deny(Authentication authentication, @PathVariable UUID orderId) {
        return offers.deny(Current.require(authentication), orderId);
    }
}
