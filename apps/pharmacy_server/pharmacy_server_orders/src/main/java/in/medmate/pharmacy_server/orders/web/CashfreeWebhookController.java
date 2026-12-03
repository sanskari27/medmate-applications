package in.medmate.pharmacy_server.orders.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class CashfreeWebhookController {

    private final OrderService orders;

    public CashfreeWebhookController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/webhooks/cashfree")
    public void receive(
            @RequestHeader(name = "x-webhook-timestamp", required = false) String timestamp,
            @RequestHeader(name = "x-webhook-signature", required = false) String signature,
            @RequestBody(required = false) byte[] body) {
        orders.acceptCashfree(timestamp, signature, body);
    }
}
