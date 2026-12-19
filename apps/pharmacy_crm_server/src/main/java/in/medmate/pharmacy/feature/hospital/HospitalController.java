package in.medmate.pharmacy.feature.hospital;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.BillBody;
import in.medmate.pharmacy.application.hospital.HospitalService;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalBody;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalDetailBody;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalList;
import in.medmate.pharmacy.application.hospital.HospitalService.RepaymentBody;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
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
public class HospitalController {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final HospitalService hospitals;
  private final BillingService billing;

  public HospitalController(HospitalService hospitals, BillingService billing) {
    this.hospitals = hospitals;
    this.billing = billing;
  }

  @GetMapping("/pharmacy/hospitals")
  public ResponseEntity<ApiResponse<HospitalList>> list(@RequestParam(required = false) String q) {
    return ResponseEntity.ok(ApiResponse.ok(hospitals.list(q)));
  }

  @GetMapping(value = "/pharmacy/hospitals/export", produces = "text/csv")
  public ResponseEntity<String> export(@RequestParam(required = false) String q) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(hospitals.export(q));
  }

  @PostMapping("/pharmacy/hospitals")
  public ResponseEntity<ApiResponse<HospitalBody>> create(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(hospitals.create(body)));
  }

  @GetMapping("/pharmacy/hospitals/{id}")
  public ResponseEntity<ApiResponse<HospitalDetailBody>> get(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(hospitals.get(id)));
  }

  @PatchMapping("/pharmacy/hospitals/{id}")
  public ResponseEntity<ApiResponse<HospitalBody>> patch(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(hospitals.patch(id, body)));
  }

  @PostMapping("/pharmacy/hospitals/{id}/repayments")
  public ResponseEntity<ApiResponse<RepaymentBody>> repay(
      @PathVariable UUID id,
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(hospitals.repay(id, idempotencyKey, body)));
  }

  @PostMapping("/pharmacy/hospitals/{id}/bills")
  public ResponseEntity<ApiResponse<BillBody>> bill(
      @PathVariable UUID id,
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(billing.chargeHospital(id, idempotencyKey, body)));
  }
}
