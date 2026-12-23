package in.medmate.pharmacy.feature.billing;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.BillBody;
import in.medmate.pharmacy.application.billing.BillingService.BillList;
import in.medmate.pharmacy.application.billing.BillingService.CustomerBody;
import in.medmate.pharmacy.application.billing.BillingService.ReturnBody;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BillingController {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final BillingService billing;

  public BillingController(BillingService billing) {
    this.billing = billing;
  }

  @GetMapping("/pharmacy/bills")
  public ResponseEntity<ApiResponse<BillList>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String channel,
      @RequestParam(required = false) String tender,
      @RequestParam(required = false) String paid,
      @RequestParam(required = false) String cursor) {
    return ResponseEntity.ok(
        ApiResponse.ok(billing.list(page, size, q, from, to, channel, tender, paid, cursor)));
  }

  @GetMapping(value = "/pharmacy/bills/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String channel,
      @RequestParam(required = false) String tender,
      @RequestParam(required = false) String paid) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(billing.export(q, from, to, channel, tender, paid));
  }

  @GetMapping("/pharmacy/bills/customer")
  public ResponseEntity<ApiResponse<CustomerBody>> customer(
      @RequestParam(required = false) String phone) {
    return ResponseEntity.ok(ApiResponse.ok(billing.customer(phone)));
  }

  @GetMapping("/pharmacy/bills/{number}")
  public ResponseEntity<ApiResponse<BillBody>> get(@PathVariable String number) {
    return ResponseEntity.ok(ApiResponse.ok(billing.get(number)));
  }

  @PostMapping("/pharmacy/bills")
  public ResponseEntity<ApiResponse<BillBody>> create(
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(billing.create(idempotencyKey, body)));
  }

  @PostMapping("/pharmacy/bills/{number}/returns")
  public ResponseEntity<ApiResponse<ReturnBody>> refund(
      @PathVariable String number,
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(billing.refund(number, idempotencyKey, body)));
  }
}
