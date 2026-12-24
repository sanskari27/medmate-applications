package in.medmate.pharmacy.feature.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.riders.RiderAdminService;
import in.medmate.pharmacy.application.riders.RiderAdminService.Approval;
import in.medmate.pharmacy.application.riders.RiderAdminService.FullNumber;
import in.medmate.pharmacy.application.riders.RiderAdminService.ReviewResult;
import in.medmate.pharmacy.application.riders.RiderAdminService.RiderPage;
import in.medmate.pharmacy.application.riders.RiderAdminService.StaffRates;
import in.medmate.pharmacy.application.riders.RiderBankHold;
import in.medmate.pharmacy.application.riders.RiderCashReader;
import in.medmate.pharmacy.application.riders.RiderCashReader.AccountPage;
import in.medmate.pharmacy.application.riders.RiderCashReader.Holdings;
import in.medmate.pharmacy.application.riders.RiderCashReader.Statement;
import in.medmate.pharmacy.application.riders.RiderCashService;
import in.medmate.pharmacy.application.riders.RiderCashService.Deposit;
import in.medmate.pharmacy.application.riders.RiderCashService.Money;
import in.medmate.pharmacy.application.riders.RiderCashouts;
import in.medmate.pharmacy.application.riders.RiderCashouts.CashoutDecision;
import in.medmate.pharmacy.application.riders.RiderCashouts.CashoutDetail;
import in.medmate.pharmacy.application.riders.RiderCashouts.CashoutPage;
import in.medmate.pharmacy.application.riders.RiderCashouts.Decision;
import in.medmate.pharmacy.application.riders.RiderFile;
import in.medmate.pharmacy.feature.identity.Uploads;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AdminRiderController {

  private final RiderAdminService riders;
  private final RiderCashouts cashouts;
  private final RiderCashService cash;
  private final RiderCashReader cashReader;
  private final RiderBankHold hold;

  public AdminRiderController(
      RiderAdminService riders,
      RiderCashouts cashouts,
      RiderCashService cash,
      RiderCashReader cashReader,
      RiderBankHold hold) {
    this.riders = riders;
    this.cashouts = cashouts;
    this.cash = cash;
    this.cashReader = cashReader;
    this.hold = hold;
  }

  @GetMapping("/api/v1/admin/riders")
  public ResponseEntity<ApiResponse<RiderPage>> list(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(riders.list(status, page, size)));
  }

  public record NumberRequest(String field, String reason) {}

  public record ReasonRequest(String reason) {}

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

  /** Reads one full number and writes the view to the log. */
  @PostMapping("/api/v1/admin/riders/{accountId}/number")
  public ResponseEntity<ApiResponse<FullNumber>> number(
      @PathVariable UUID accountId, @RequestBody NumberRequest body) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(riders.number(accountId, body.field(), body.reason())));
  }

  /** Reads where one cash-out goes and writes the view to the log. */
  @PostMapping("/api/v1/admin/rider-cashouts/{id}/number")
  public ResponseEntity<ApiResponse<FullNumber>> cashoutNumber(
      @PathVariable UUID id, @RequestBody ReasonRequest body) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(cashouts.number(id, body.reason())));
  }

  @GetMapping("/api/v1/admin/rider-work-rates")
  public ResponseEntity<ApiResponse<StaffRates>> rates() {
    return ResponseEntity.ok(ApiResponse.ok(riders.adminRates()));
  }

  @PostMapping("/api/v1/admin/rider-work-rates/approval")
  public ResponseEntity<ApiResponse<Receipt>> askForRates(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(riders.askForRates(body)));
  }

  @PostMapping("/api/v1/admin/riders/{accountId}/bank-change/{changeId}/confirm")
  public ResponseEntity<ApiResponse<Approval>> confirmBank(
      @PathVariable UUID accountId, @PathVariable UUID changeId, @RequestBody ReasonRequest body) {
    hold.confirm(accountId, changeId, body.reason());
    return detail(accountId);
  }

  @PostMapping("/api/v1/admin/riders/{accountId}/bank-change/{changeId}/refuse")
  public ResponseEntity<ApiResponse<Approval>> refuseBank(
      @PathVariable UUID accountId, @PathVariable UUID changeId, @RequestBody ReasonRequest body) {
    hold.refuse(accountId, changeId, body.reason());
    return detail(accountId);
  }

  /** An amount to take back, with its reason. */
  public record Correction(String amount, String reasonCode, String note) {}

  public record Shortage(String amount, String reason) {}

  @GetMapping("/api/v1/admin/rider-cash")
  public ResponseEntity<ApiResponse<Holdings>> cash(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String show,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(cashReader.holdings(q, show, page, size)));
  }

  @GetMapping("/api/v1/admin/riders/{id}/cash")
  public ResponseEntity<ApiResponse<AccountPage>> cashAccount(
      @PathVariable UUID id,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(cashReader.account(id, page, size)));
  }

  @GetMapping("/api/v1/admin/riders/{id}/cash/statement")
  public ResponseEntity<ApiResponse<Statement>> cashStatement(
      @PathVariable UUID id, @RequestParam(required = false) String day) {
    return ResponseEntity.ok(ApiResponse.ok(cashReader.statement(id, day)));
  }

  @GetMapping("/api/v1/admin/riders/{id}/cash/{entryId}/photo")
  public ResponseEntity<byte[]> cashPhoto(@PathVariable UUID id, @PathVariable UUID entryId) {
    return bytes(cashReader.photo(id, entryId));
  }

  @PostMapping(
      value = "/api/v1/admin/riders/{id}/cash-deposits",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<Deposit>> deposit(
      @PathVariable UUID id,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestParam(required = false) String amount,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String reference,
      @RequestPart(required = false) MultipartFile photo) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            cash.deposit(id, key, new Money(amount, method, reference), Uploads.read(photo))));
  }

  @PostMapping(
      value = "/api/v1/admin/riders/{id}/cash-repayments",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<Deposit>> repay(
      @PathVariable UUID id,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestParam(required = false) String amount,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String reference,
      @RequestPart(required = false) MultipartFile photo) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            cash.repay(id, key, new Money(amount, method, reference), Uploads.read(photo))));
  }

  /** An answer with data is the request to a second person. Without data the step is done. */
  @PostMapping("/api/v1/admin/riders/{id}/cash/{entryId}/corrections")
  public ResponseEntity<ApiResponse<Receipt>> correctCash(
      @PathVariable UUID id,
      @PathVariable UUID entryId,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody Correction body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            cash.correct(id, entryId, key, body.amount(), body.reasonCode(), body.note())));
  }

  @PostMapping("/api/v1/admin/riders/{id}/cash-shortages")
  public ResponseEntity<ApiResponse<Receipt>> shortage(
      @PathVariable UUID id, @RequestBody Shortage body) {
    return ResponseEntity.ok(ApiResponse.ok(cash.shortage(id, body.amount(), body.reason())));
  }

  @GetMapping("/api/v1/admin/rider-cashouts")
  public ResponseEntity<ApiResponse<CashoutPage>> cashouts(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(cashouts.list(status, q, page, size)));
  }

  @GetMapping("/api/v1/admin/rider-cashouts/{id}")
  public ResponseEntity<ApiResponse<CashoutDetail>> cashout(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(cashouts.detail(id)));
  }

  @PostMapping("/api/v1/admin/rider-cashouts/{id}")
  public ResponseEntity<ApiResponse<CashoutDecision>> decide(
      @PathVariable UUID id, @RequestBody Decision body) {
    return ResponseEntity.ok(ApiResponse.ok(cashouts.decide(id, body)));
  }

  @PostMapping("/api/v1/admin/rider-cashouts/{id}/approval")
  public ResponseEntity<ApiResponse<Receipt>> askToPay(
      @PathVariable UUID id, @RequestBody ReasonRequest body) {
    return ResponseEntity.ok(ApiResponse.ok(cashouts.askToPay(id, body.reason())));
  }

  private static ResponseEntity<byte[]> bytes(RiderFile file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(file.body());
  }
}
