package in.medmate.pharmacy_server.riders.web;

import in.medmate.pharmacy_server.identity.web.Current;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.util.UUID;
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
public class AdminRiderController {

    private final AdminRiderService riders;

    public AdminRiderController(AdminRiderService riders) {
        this.riders = riders;
    }

    @GetMapping("/api/v1/admin/riders")
    public RiderViews.RiderList list(
            Authentication authentication,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return riders.list(Current.require(authentication), status, PageQuery.parse(page, size));
    }

    @GetMapping("/api/v1/admin/riders/{accountId}")
    public RiderViews.RiderDetail detail(Authentication authentication, @PathVariable UUID accountId) {
        return riders.detail(Current.require(authentication), accountId);
    }

    @PostMapping("/api/v1/admin/riders/{accountId}/review")
    public RiderViews.ReviewResponse review(
            Authentication authentication, @PathVariable UUID accountId, @RequestBody DecisionRequest request) {
        return riders.review(
                Current.require(authentication),
                accountId,
                request == null ? null : request.decision(),
                request == null ? null : request.comment());
    }

    @GetMapping("/api/v1/admin/riders/{accountId}/documents/{slot}")
    public ResponseEntity<byte[]> document(
            Authentication authentication, @PathVariable UUID accountId, @PathVariable String slot) {
        RiderViews.StoredFile stored = riders.openDocument(Current.require(authentication), accountId, slot);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }

    @GetMapping("/api/v1/admin/riders/{accountId}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(
            Authentication authentication, @PathVariable UUID accountId, @PathVariable UUID photoId) {
        RiderViews.StoredFile stored = riders.openPhoto(Current.require(authentication), accountId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }

    public record DecisionRequest(String decision, String comment) {}
}
