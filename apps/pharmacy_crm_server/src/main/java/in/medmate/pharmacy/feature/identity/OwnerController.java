package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.OwnerService;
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
public class OwnerController {

  public record Reason(String reason) {}

  public record Decision(String decision) {}

  private final OwnerService owners;

  public OwnerController(OwnerService owners) {
    this.owners = owners;
  }

  @GetMapping("/pharmacy-owners")
  public ResponseEntity<ApiResponse<OwnerService.Page>> list(
      @RequestParam(required = false) String page, @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(owners.list(CurrentPrincipal.require(), page, size)));
  }

  @GetMapping("/pharmacy-owners/{id}")
  public ResponseEntity<ApiResponse<OwnerService.Detail>> detail(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(owners.detail(CurrentPrincipal.require(), uuid(id))));
  }

  @PostMapping("/pharmacy-owners/{id}/block-requests")
  public ResponseEntity<ApiResponse<OwnerService.Detail>> request(
      @PathVariable String id, @RequestBody Reason body) {
    return ResponseEntity.ok(
        ApiResponse.ok(owners.requestBlock(CurrentPrincipal.require(), uuid(id), body.reason())));
  }

  @PostMapping("/pharmacy-owners/{id}/block-requests/{requestId}/decision")
  public ResponseEntity<ApiResponse<OwnerService.Detail>> decide(
      @PathVariable String id, @PathVariable String requestId, @RequestBody Decision body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            owners.decide(CurrentPrincipal.require(), uuid(id), uuid(requestId), body.decision())));
  }

  @PostMapping("/pharmacy-owners/{id}/block")
  public ResponseEntity<ApiResponse<OwnerService.Detail>> block(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(owners.block(CurrentPrincipal.require(), uuid(id))));
  }

  @PostMapping("/pharmacy-owners/{id}/unblock")
  public ResponseEntity<ApiResponse<OwnerService.Detail>> unblock(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(owners.unblock(CurrentPrincipal.require(), uuid(id))));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.badRequest("Must be a valid UUID");
    }
  }
}
