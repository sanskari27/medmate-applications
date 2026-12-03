package in.medmate.pharmacy_server.orders.web;

import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cashfree browser return when {@code return_url} is an HTTPS URL. Confirms the payment then opens
 * the customer app deep link.
 */
@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class CashfreeReturnController {

    private static final String APP_RETURN = "medmate-pharmacycustomer://payment/return?order_id=";

    private final OrderService orders;

    public CashfreeReturnController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/payments/cashfree/return")
    public ResponseEntity<Void> receive(@RequestParam(name = "order_id", required = false) String orderId) {
        if (orderId != null && !orderId.isBlank()) {
            try {
                orders.confirmByCashfreeOrderId(orderId);
            } catch (RuntimeException ignored) {
                // Still send the customer into the app so the SDK callback path can confirm.
            }
        }
        String target = APP_RETURN + (orderId == null ? "" : orderId);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(target))
                .build();
    }
}
