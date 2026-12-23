package in.medmate.pharmacy.feature.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.riders.RiderAdminService;
import in.medmate.pharmacy.application.riders.RiderAdminService.Approval;
import in.medmate.pharmacy.application.riders.RiderAdminService.Rates;
import in.medmate.pharmacy.application.riders.RiderAdminService.ReviewResult;
import in.medmate.pharmacy.application.riders.RiderAdminService.RiderPage;
import in.medmate.pharmacy.application.riders.RiderCashService;
import in.medmate.pharmacy.application.riders.RiderCashService.Deposit;
import in.medmate.pharmacy.application.riders.RiderCashService.Holdings;
import in.medmate.pharmacy.application.riders.RiderFile;
import in.medmate.pharmacy.application.riders.RiderWalletService;
import in.medmate.pharmacy.application.riders.RiderWalletService.CashoutDecision;
import in.medmate.pharmacy.application.riders.RiderWalletService.CashoutList;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminRiderController {

  private final RiderAdminService riders;
  private final RiderWalletService wallets;
  private final RiderCashService cash;

  public AdminRiderController(
      RiderAdminService riders, RiderWalletService wallets, RiderCashService cash) {
    this.riders = riders;
    this.wallets = wallets;
    this.cash = cash;
  }

  @GetMapping("/api/v1/admin/riders")
  public ResponseEntity<ApiResponse<RiderPage>> list(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(riders.list(status, page, size)));
  }

  @GetMapping("/api/v1/admin/riders/{accountId}")
  public ResponseEntity<ApiResponse<Approval>> detail(@PathVariable UUID accountId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.detail(accountId)));
  }

  @PostMapping("/api/v1/admin/riders/{accountId}/review")
  public ResponseEntity<ApiResponse<ReviewResult>> review(
      @PathVariable UUID accountId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(riders.review(accountId, body)));
  }

  @GetMapping("/api/v1/admin/riders/{accountId}/documents/{slot}")
  public ResponseEntity<byte[]> document(@PathVariable UUID accountId, @PathVariable String slot) {
    return bytes(riders.document(accountId, slot));
  }

  @GetMapping("/api/v1/admin/riders/{accountId}/photos/{photoId}")
  public ResponseEntity<byte[]> photo(@PathVariable UUID accountId, @PathVariable UUID photoId) {
    return bytes(riders.photo(accountId, photoId));
  }

  @GetMapping("/api/v1/admin/rider-work-rates")
  public ResponseEntity<ApiResponse<Rates>> rates() {
    return ResponseEntity.ok(ApiResponse.ok(riders.adminRates()));
  }

  @PutMapping("/api/v1/admin/rider-work-rates")
  public ResponseEntity<ApiResponse<Rates>> saveRates(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(riders.saveRates(body)));
  }

  @GetMapping("/api/v1/admin/rider-cash")
  public ResponseEntity<ApiResponse<Holdings>> cash() {
    return ResponseEntity.ok(ApiResponse.ok(cash.holdings()));
  }

  @PostMapping("/api/v1/admin/riders/{id}/cash-deposits")
  public ResponseEntity<ApiResponse<Deposit>> deposit(
      @PathVariable UUID id,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(cash.deposit(id, key, body)));
  }

  @GetMapping("/api/v1/admin/rider-cashouts")
  public ResponseEntity<ApiResponse<CashoutList>> cashouts() {
    return ResponseEntity.ok(ApiResponse.ok(wallets.queue()));
  }

  @PostMapping("/api/v1/admin/rider-cashouts/{id}")
  public ResponseEntity<ApiResponse<CashoutDecision>> decide(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(wallets.decide(id, body)));
  }

  private static ResponseEntity<byte[]> bytes(RiderFile file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(file.body());
  }
}
