package in.medmate.pharmacy_server.orders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.identity.web.Current;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class StaffOrderController {

    private final StaffOrderService orders;

    public StaffOrderController(StaffOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/v1/admin/orders")
    public AdminOrderViews.ListResponse adminOrders(
            Authentication authentication,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String deliveryType,
            @RequestParam(required = false) String prescription,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String sort) {
        return orders.adminOrders(
                Current.require(authentication),
                PageQuery.parse(page, size),
                q,
                status,
                paymentStatus,
                paymentMethod,
                deliveryType,
                prescription,
                from,
                to,
                sort);
    }

    @GetMapping("/api/v1/admin/orders/{orderId}")
    public AdminOrderViews.Detail adminOrder(Authentication authentication, @PathVariable UUID orderId) {
        return orders.adminOrder(Current.require(authentication), orderId);
    }

    @GetMapping("/api/v1/admin/order-prescriptions")
    public OrderViews.OrderList adminList(
            Authentication authentication, @RequestParam(required = false) String status) {
        return orders.adminList(Current.require(authentication), status);
    }

    @GetMapping("/api/v1/admin/order-prescriptions/{orderId}")
    public OrderViews.Order adminRead(Authentication authentication, @PathVariable UUID orderId) {
        return orders.adminRead(Current.require(authentication), orderId);
    }

    @GetMapping("/api/v1/admin/order-prescriptions/{orderId}/file")
    public ResponseEntity<byte[]> adminFile(Authentication authentication, @PathVariable UUID orderId) {
        return file(orders.adminFile(Current.require(authentication), orderId));
    }

    @PostMapping("/api/v1/admin/order-prescriptions/{orderId}/decision")
    public OrderViews.Order adminDecide(
            Authentication authentication, @PathVariable UUID orderId, @RequestBody JsonNode body) {
        return orders.adminDecide(Current.require(authentication), orderId, body);
    }

    @GetMapping("/api/v1/pharmacy/order-prescriptions")
    public OrderViews.OrderList pharmacyPrescriptions(Authentication authentication) {
        return orders.pharmacyPrescriptions(Current.require(authentication));
    }

    @GetMapping("/api/v1/pharmacy/order-prescriptions/{orderId}")
    public OrderViews.Order pharmacyPrescriptionRead(Authentication authentication, @PathVariable UUID orderId) {
        return orders.pharmacyPrescriptionRead(Current.require(authentication), orderId);
    }

    @GetMapping("/api/v1/pharmacy/order-prescriptions/{orderId}/file")
    public ResponseEntity<byte[]> pharmacyPrescriptionFile(Authentication authentication, @PathVariable UUID orderId) {
        return file(orders.pharmacyPrescriptionFile(Current.require(authentication), orderId));
    }

    @PostMapping("/api/v1/pharmacy/order-prescriptions/{orderId}/decision")
    public OrderViews.Order pharmacyPrescriptionDecide(
            Authentication authentication, @PathVariable UUID orderId, @RequestBody JsonNode body) {
        return orders.pharmacyPrescriptionDecide(Current.require(authentication), orderId, body);
    }

    @GetMapping("/api/v1/pharmacy/online-orders")
    public OrderViews.OrderList onlineOrders(Authentication authentication) {
        return orders.onlineOrders(Current.require(authentication));
    }

    @GetMapping("/api/v1/pharmacy/online-orders/{orderId}")
    public OrderViews.Order onlineOrderRead(Authentication authentication, @PathVariable UUID orderId) {
        return orders.onlineOrderRead(Current.require(authentication), orderId);
    }

    @PostMapping("/api/v1/pharmacy/online-orders/{orderId}/decision")
    public OrderViews.Order onlineOrderDecide(
            Authentication authentication, @PathVariable UUID orderId, @RequestBody JsonNode body) {
        return orders.onlineOrderDecide(Current.require(authentication), orderId, body);
    }

    private static ResponseEntity<byte[]> file(DocumentStore.Stored stored) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }
}
