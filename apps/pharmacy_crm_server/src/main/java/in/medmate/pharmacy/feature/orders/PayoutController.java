package in.medmate.pharmacy.feature.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.orders.PayoutService;
import in.medmate.pharmacy.application.orders.PayoutService.PaidView;
import in.medmate.pharmacy.application.orders.PayoutService.PayoutPage;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PayoutController {

  private final PayoutService payouts;

  public PayoutController(PayoutService payouts) {
    this.payouts = payouts;
  }

  @GetMapping("/api/v1/pharmacy/payouts")
  public ResponseEntity<ApiResponse<PayoutPage>> mine(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(payouts.mine(status, from, to, page, size)));
  }

  @GetMapping("/api/v1/admin/payouts")
  public ResponseEntity<ApiResponse<PayoutPage>> queue(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(
        ApiResponse.ok(payouts.queue(pharmacyId, status, from, to, page, size)));
  }

  @GetMapping(value = "/api/v1/admin/payouts/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(payouts.export(pharmacyId, status, from, to));
  }

  @PostMapping("/api/v1/admin/payouts/paid")
  public ResponseEntity<ApiResponse<PaidView>> pay(@RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(payouts.pay(body)));
  }
}
