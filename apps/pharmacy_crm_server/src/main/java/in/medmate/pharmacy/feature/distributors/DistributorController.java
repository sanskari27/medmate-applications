package in.medmate.pharmacy.feature.distributors;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.distributors.DistributorService;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorBody;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorList;
import in.medmate.pharmacy.application.distributors.DistributorService.Statement;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DistributorController {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final DistributorService distributors;

  public DistributorController(DistributorService distributors) {
    this.distributors = distributors;
  }

  @GetMapping("/pharmacy/distributors")
  public ResponseEntity<ApiResponse<DistributorList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(distributors.list()));
  }

  @GetMapping(value = "/pharmacy/distributors/export", produces = "text/csv")
  public ResponseEntity<String> export(@RequestParam(required = false) String q) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(distributors.export(q));
  }

  @GetMapping("/pharmacy/distributors/{code}")
  public ResponseEntity<ApiResponse<DistributorBody>> one(@PathVariable String code) {
    return ResponseEntity.ok(ApiResponse.ok(distributors.get(code)));
  }

  @PostMapping("/pharmacy/distributors")
  public ResponseEntity<ApiResponse<DistributorBody>> create(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(distributors.create(body)));
  }

  @PatchMapping("/pharmacy/distributors/{code}")
  public ResponseEntity<ApiResponse<DistributorBody>> update(
      @PathVariable String code, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(distributors.update(code, body)));
  }

  @GetMapping("/pharmacy/distributors/{code}/payments")
  public ResponseEntity<ApiResponse<Statement>> payments(
      @PathVariable String code,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return ResponseEntity.ok(ApiResponse.ok(distributors.payments(code, page, size, from, to)));
  }

  @PostMapping("/pharmacy/distributors/{code}/payments")
  public ResponseEntity<ApiResponse<DistributorBody>> pay(
      @PathVariable String code,
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(distributors.pay(code, idempotencyKey, body)));
  }

  @PostMapping("/pharmacy/distributors/{code}/payments/{payment}/reverse")
  public ResponseEntity<ApiResponse<DistributorBody>> reverse(
      @PathVariable String code,
      @PathVariable String payment,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(distributors.reverse(code, payment, body)));
  }
}
