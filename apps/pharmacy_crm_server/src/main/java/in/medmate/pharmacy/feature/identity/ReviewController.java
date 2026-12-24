package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.ReviewService;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {

  public record Decision(String decision, String comment) {}

  private final ReviewService reviews;

  public ReviewController(ReviewService reviews) {
    this.reviews = reviews;
  }

  @GetMapping("/pharmacy-applications")
  public ResponseEntity<ApiResponse<ReviewService.Page>> list(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(
        ApiResponse.ok(reviews.list(CurrentPrincipal.require(), status, page, size)));
  }

  @GetMapping("/pharmacy-applications/{id}")
  public ResponseEntity<
          ApiResponse<in.medmate.pharmacy.application.identity.OutletService.ApplicationDetail>>
      detail(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(reviews.detail(CurrentPrincipal.require(), uuid(id))));
  }

  @PostMapping("/pharmacy-applications/{id}/compliance-decision")
  public ResponseEntity<
          ApiResponse<in.medmate.pharmacy.application.identity.OutletService.Verification>>
      compliance(@PathVariable String id, @RequestBody Decision body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            reviews.compliance(
                CurrentPrincipal.require(), uuid(id), body.decision(), body.comment())));
  }

  @PostMapping("/pharmacy-applications/{id}/admin-decision")
  public ResponseEntity<
          ApiResponse<in.medmate.pharmacy.application.identity.OutletService.Verification>>
      admin(@PathVariable String id, @RequestBody Decision body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            reviews.admin(CurrentPrincipal.require(), uuid(id), body.decision(), body.comment())));
  }

  @PostMapping("/pharmacy-applications/{id}/decision-preview")
  public ResponseEntity<ApiResponse<ReviewService.Preview>> preview(
      @PathVariable String id, @RequestBody Decision body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            reviews.preview(
                CurrentPrincipal.require(), uuid(id), body.decision(), body.comment())));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.badRequest("Must be a valid UUID");
    }
  }
}
