package in.medmate.pharmacy.feature.leads;

import in.medmate.pharmacy.application.leads.LeadService;
import in.medmate.pharmacy.application.leads.LeadService.LeadBody;
import in.medmate.pharmacy.application.leads.LeadService.LeadList;
import in.medmate.pharmacy.shared.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Optional;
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
public class LeadController {

  private final LeadService leads;

  public LeadController(LeadService leads) {
    this.leads = leads;
  }

  @PostMapping("/api/v1/leads")
  public ResponseEntity<?> create(
      @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
    Optional<LeadBody> created = leads.create(body, request.getRemoteAddr());
    if (created.isEmpty()) {
      return ResponseEntity.noContent().build();
    }
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created.get()));
  }

  @GetMapping("/api/v1/leads")
  public ResponseEntity<ApiResponse<LeadList>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String site,
      @RequestParam(required = false) String type) {
    return ResponseEntity.ok(ApiResponse.ok(leads.list(page, size, status, site, type)));
  }

  @GetMapping("/api/v1/leads/{id}")
  public ResponseEntity<ApiResponse<LeadBody>> one(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(leads.read(id)));
  }

  @PatchMapping("/api/v1/leads/{id}")
  public ResponseEntity<ApiResponse<LeadBody>> mark(
      @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(leads.mark(id, body)));
  }
}
