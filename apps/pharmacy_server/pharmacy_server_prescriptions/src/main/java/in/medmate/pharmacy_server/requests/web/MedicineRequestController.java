package in.medmate.pharmacy_server.requests.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.identity.web.Current;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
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
public class MedicineRequestController {

    private final MedicineRequestService requests;

    public MedicineRequestController(MedicineRequestService requests) {
        this.requests = requests;
    }

    @PostMapping("/api/v1/customer/medicine-requests")
    public ResponseEntity<MedicineRequestViews.Detail> create(
            Authentication authentication, @RequestBody JsonNode body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(requests.create(Current.require(authentication), body));
    }

    @GetMapping("/api/v1/customer/medicine-requests")
    public MedicineRequestViews.RequestList listMine(Authentication authentication) {
        return requests.listMine(Current.require(authentication));
    }

    @GetMapping("/api/v1/customer/medicine-requests/{id}")
    public MedicineRequestViews.Detail readMine(Authentication authentication, @PathVariable UUID id) {
        return requests.readMine(Current.require(authentication), id);
    }

    @PostMapping("/api/v1/customer/medicine-requests/{id}/cancel")
    public MedicineRequestViews.Detail cancel(Authentication authentication, @PathVariable UUID id) {
        return requests.cancel(Current.require(authentication), id);
    }

    @PostMapping("/api/v1/customer/medicine-requests/{id}/cart")
    public CartViews.Cart addToCart(Authentication authentication, @PathVariable UUID id) {
        return requests.addToCart(Current.require(authentication), id);
    }

    @GetMapping("/api/v1/medicine-requests")
    public MedicineRequestViews.RequestList list(
            Authentication authentication, @RequestParam(required = false) String status) {
        return requests.list(Current.require(authentication), status);
    }

    @GetMapping("/api/v1/medicine-requests/medicines")
    public MedicineRequestViews.MedicineList medicines(Authentication authentication, @RequestParam String q) {
        return requests.medicines(Current.require(authentication), q);
    }

    @GetMapping("/api/v1/medicine-requests/{id}")
    public MedicineRequestViews.Detail read(Authentication authentication, @PathVariable UUID id) {
        return requests.read(Current.require(authentication), id);
    }

    @PostMapping("/api/v1/medicine-requests/{id}/decision")
    public MedicineRequestViews.Detail decide(
            Authentication authentication, @PathVariable UUID id, @RequestBody JsonNode body) {
        return requests.decide(Current.require(authentication), id, body);
    }
}
