package in.medmate.pharmacy.feature.care;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.care.CareService;
import in.medmate.pharmacy.application.care.CareService.DoseBody;
import in.medmate.pharmacy.application.care.CareService.MedicineBody;
import in.medmate.pharmacy.application.care.CareService.MemberBody;
import in.medmate.pharmacy.application.care.CareService.MemberList;
import in.medmate.pharmacy.application.care.CareService.PrescriptionBody;
import in.medmate.pharmacy.application.care.CareService.PrescriptionList;
import in.medmate.pharmacy.application.care.CareService.RefillBody;
import in.medmate.pharmacy.application.care.CareService.ScheduledBody;
import in.medmate.pharmacy.application.care.CareViews.Board;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CareController {

  private final CareService care;

  public CareController(CareService care) {
    this.care = care;
  }

  @GetMapping("/api/v1/customer/family")
  public ResponseEntity<ApiResponse<MemberList>> family() {
    return ResponseEntity.ok(ApiResponse.ok(care.listMembers()));
  }

  @PostMapping("/api/v1/customer/family")
  public ResponseEntity<ApiResponse<MemberBody>> createMember(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(care.createMember(body)));
  }

  @GetMapping("/api/v1/customer/family/{id}")
  public ResponseEntity<ApiResponse<MemberBody>> member(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.member(id)));
  }

  @PatchMapping("/api/v1/customer/family/{id}")
  public ResponseEntity<ApiResponse<MemberBody>> updateMember(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(care.updateMember(id, body)));
  }

  @GetMapping("/api/v1/customer/dosage")
  public ResponseEntity<ApiResponse<Board>> dosage(
      @RequestParam(required = false) String memberId,
      @RequestParam(required = false) String date) {
    return ResponseEntity.ok(ApiResponse.ok(care.board(memberId, date)));
  }

  @PostMapping("/api/v1/customer/dosage/doses/{id}/taken")
  public ResponseEntity<ApiResponse<DoseBody>> taken(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.mark(id, "taken")));
  }

  @PostMapping("/api/v1/customer/dosage/doses/{id}/skipped")
  public ResponseEntity<ApiResponse<DoseBody>> skipped(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.mark(id, "skipped")));
  }

  @PostMapping("/api/v1/customer/dosage/doses/{id}/pending")
  public ResponseEntity<ApiResponse<DoseBody>> pending(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.mark(id, "pending")));
  }

  @PostMapping("/api/v1/customer/medicines")
  public ResponseEntity<ApiResponse<MedicineBody>> createMedicine(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(care.createMedicine(body)));
  }

  @GetMapping("/api/v1/customer/medicines/{id}")
  public ResponseEntity<ApiResponse<MedicineBody>> medicine(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.medicine(id)));
  }

  @PatchMapping("/api/v1/customer/medicines/{id}")
  public ResponseEntity<ApiResponse<MedicineBody>> updateMedicine(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(care.updateMedicine(id, body)));
  }

  @PostMapping("/api/v1/customer/medicines/{id}/complete")
  public ResponseEntity<ApiResponse<MedicineBody>> complete(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.complete(id)));
  }

  @PostMapping("/api/v1/customer/medicines/{id}/refill")
  public ResponseEntity<ApiResponse<RefillBody>> refill(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.refill(id)));
  }

  @PostMapping("/api/v1/customer/prescriptions")
  public ResponseEntity<ApiResponse<PrescriptionBody>> createPrescription(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(care.createPrescription(body)));
  }

  @GetMapping("/api/v1/customer/prescriptions")
  public ResponseEntity<ApiResponse<PrescriptionList>> prescriptions() {
    return ResponseEntity.ok(ApiResponse.ok(care.listPrescriptions()));
  }

  @GetMapping("/api/v1/customer/prescriptions/{id}")
  public ResponseEntity<ApiResponse<PrescriptionBody>> prescription(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(care.prescription(id)));
  }

  @PostMapping("/api/v1/customer/prescriptions/{id}/schedules")
  public ResponseEntity<ApiResponse<ScheduledBody>> schedule(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(care.schedule(id, body)));
  }
}
