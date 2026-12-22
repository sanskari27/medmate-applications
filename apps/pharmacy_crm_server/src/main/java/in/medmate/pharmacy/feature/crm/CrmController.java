package in.medmate.pharmacy.feature.crm;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.crm.PatientService.Analytics;
import in.medmate.pharmacy.application.crm.PatientService.CampaignBody;
import in.medmate.pharmacy.application.crm.PatientService.CampaignList;
import in.medmate.pharmacy.application.crm.PatientService.FeedbackBody;
import in.medmate.pharmacy.application.crm.PatientService.FeedbackList;
import in.medmate.pharmacy.application.crm.PatientService.PatientBody;
import in.medmate.pharmacy.application.crm.PatientService.PatientPage;
import in.medmate.pharmacy.application.crm.PatientService.RedemptionBody;
import in.medmate.pharmacy.application.crm.PatientService.ReminderBody;
import in.medmate.pharmacy.application.crm.PatientService.ReminderList;
import in.medmate.pharmacy.application.crm.PatientService.RepaymentBody;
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
public class CrmController {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final PatientService patients;

  public CrmController(PatientService patients) {
    this.patients = patients;
  }

  @GetMapping("/pharmacy/patients")
  public ResponseEntity<ApiResponse<PatientPage>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String segment,
      @RequestParam(required = false) String credit,
      @RequestParam(required = false) String rx,
      @RequestParam(required = false) String chronic,
      @RequestParam(required = false) String tier,
      @RequestParam(required = false) String lastVisit,
      @RequestParam(required = false) String minSpent,
      @RequestParam(required = false) String maxSpent,
      @RequestParam(required = false) String minOrders,
      @RequestParam(required = false) String maxOrders) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            patients.list(
                page, size, q, sort, segment, credit, rx, chronic, tier, lastVisit, minSpent,
                maxSpent, minOrders, maxOrders)));
  }

  @GetMapping(value = "/pharmacy/patients/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String segment) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(patients.export(q, sort, segment));
  }

  @GetMapping("/pharmacy/patients/{phone}")
  public ResponseEntity<ApiResponse<PatientBody>> get(@PathVariable String phone) {
    return ResponseEntity.ok(ApiResponse.ok(patients.get(phone)));
  }

  @PatchMapping("/pharmacy/patients/{phone}")
  public ResponseEntity<ApiResponse<PatientBody>> patch(
      @PathVariable String phone, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(patients.patch(phone, body)));
  }

  @PostMapping("/pharmacy/patients/{phone}/repayments")
  public ResponseEntity<ApiResponse<RepaymentBody>> repay(
      @PathVariable String phone,
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(patients.repay(phone, idempotencyKey, body)));
  }

  @PostMapping("/pharmacy/patients/{phone}/reminders")
  public ResponseEntity<ApiResponse<ReminderBody>> remind(
      @PathVariable String phone, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(patients.remind(phone, body)));
  }

  @PostMapping("/pharmacy/patients/{phone}/redemptions")
  public ResponseEntity<ApiResponse<RedemptionBody>> redeem(@PathVariable String phone) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(patients.redeem(phone)));
  }

  @PostMapping("/pharmacy/patients/{phone}/feedback")
  public ResponseEntity<ApiResponse<FeedbackBody>> feedback(
      @PathVariable String phone, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(patients.feedback(phone, body)));
  }

  @GetMapping("/pharmacy/crm/campaigns")
  public ResponseEntity<ApiResponse<CampaignList>> campaigns() {
    return ResponseEntity.ok(ApiResponse.ok(patients.campaigns()));
  }

  @PostMapping("/pharmacy/crm/campaigns")
  public ResponseEntity<ApiResponse<CampaignBody>> addCampaign(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(patients.addCampaign(body)));
  }

  @GetMapping("/pharmacy/crm/reminders")
  public ResponseEntity<ApiResponse<ReminderList>> reminders() {
    return ResponseEntity.ok(ApiResponse.ok(patients.reminders()));
  }

  @GetMapping("/pharmacy/crm/feedback")
  public ResponseEntity<ApiResponse<FeedbackList>> feedbackList() {
    return ResponseEntity.ok(ApiResponse.ok(patients.feedbackList()));
  }

  @GetMapping("/pharmacy/crm/analytics")
  public ResponseEntity<ApiResponse<Analytics>> analytics() {
    return ResponseEntity.ok(ApiResponse.ok(patients.analytics()));
  }
}
