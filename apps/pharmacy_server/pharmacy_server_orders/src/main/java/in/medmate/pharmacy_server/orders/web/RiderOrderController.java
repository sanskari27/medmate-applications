package in.medmate.pharmacy_server.orders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.web.Current;
import in.medmate.pharmacy_server.orders.DeliveryHandover;
import in.medmate.pharmacy_server.orders.DeliveryOtp;
import java.io.IOException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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

    @PostMapping("/api/v1/rider/orders/{orderId}/arrived-customer")
    public OrderViews.Order arrivedCustomer(Authentication authentication, @PathVariable UUID orderId) {
        return orders.arrivedCustomer(Current.require(authentication), orderId);
    }

    @PostMapping(path = "/api/v1/rider/orders/{orderId}/parcel-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OrderViews.Order parcelPhoto(
            Authentication authentication, @PathVariable UUID orderId, @RequestPart("photo") MultipartFile photo)
            throws IOException {
        return orders.photograph(
                Current.require(authentication),
                orderId,
                photo.getOriginalFilename(),
                photo.getContentType(),
                photo.getBytes());
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/delivery-otp")
    public OrderViews.Order deliveryOtp(
            Authentication authentication, @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
        return orders.confirmDeliveryOtp(Current.require(authentication), orderId, DeliveryOtp.supplied(body));
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/payment")
    public OrderViews.Collection payment(Authentication authentication, @PathVariable UUID orderId) {
        return orders.collect(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/rider/orders/{orderId}/deliver")
    public OrderViews.Order deliver(
            Authentication authentication, @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
        return orders.deliver(
                Current.require(authentication), orderId, DeliveryOtp.supplied(body), DeliveryHandover.read(body));
    }
}
