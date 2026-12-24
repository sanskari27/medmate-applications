package in.medmate.pharmacy.feature.approvals;

import in.medmate.pharmacy.application.approvals.ApprovalReader;
import in.medmate.pharmacy.application.approvals.ApprovalReader.Detail;
import in.medmate.pharmacy.application.approvals.ApprovalReader.Row;
import in.medmate.pharmacy.application.approvals.ApprovalReader.Rows;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.approvals.SecondPerson.Why;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApprovalController {

  private final Approvals approvals;
  private final ApprovalReader reader;

  public ApprovalController(Approvals approvals, ApprovalReader reader) {
    this.approvals = approvals;
    this.reader = reader;
  }

  public record Rejection(String reason) {}

  @GetMapping("/api/v1/admin/approvals")
  public ResponseEntity<ApiResponse<Rows>> all(
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(reader.all(state, page, size)));
  }

  @GetMapping("/api/v1/admin/approvals/mine")
  public ResponseEntity<ApiResponse<Rows>> mine(
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(reader.mine(state, page, size)));
  }

  /** For the dialog that sends an action for approval. */
  @GetMapping("/api/v1/admin/approvals/why")
  public ResponseEntity<ApiResponse<Why>> why(
      @RequestParam String type,
      @RequestParam(required = false) UUID receiverId,
      @RequestParam(required = false) String amount) {
    return ResponseEntity.ok(ApiResponse.ok(reader.why(type, receiverId, amount)));
  }

  @GetMapping("/api/v1/admin/approvals/{id}")
  public ResponseEntity<ApiResponse<Detail>> detail(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(reader.detail(id)));
  }

  @PostMapping("/api/v1/admin/approvals/{id}/approve")
  public ResponseEntity<ApiResponse<Detail>> approve(@PathVariable UUID id) {
    approvals.approve(id);
    return detail(id);
  }

  @PostMapping("/api/v1/admin/approvals/{id}/reject")
  public ResponseEntity<ApiResponse<Detail>> reject(
      @PathVariable UUID id, @RequestBody Rejection body) {
    approvals.reject(id, body.reason());
    return detail(id);
  }

  @PostMapping("/api/v1/admin/approvals/{id}/withdraw")
  public ResponseEntity<ApiResponse<Row>> withdraw(@PathVariable UUID id) {
    approvals.withdraw(id);
    return ResponseEntity.ok(ApiResponse.ok(reader.own(id)));
  }

  /** The one list of reasons, for the dialogs of the app. */
  @GetMapping("/api/v1/admin/reason-codes")
  public ResponseEntity<ApiResponse<List<Reasons.Area>>> reasonCodes() {
    return ResponseEntity.ok(ApiResponse.ok(Reasons.all()));
  }
}
