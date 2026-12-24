package in.medmate.pharmacy.feature.audit;

import in.medmate.pharmacy.application.audit.AuditReader;
import in.medmate.pharmacy.application.audit.AuditReader.Detail;
import in.medmate.pharmacy.application.audit.AuditReader.Query;
import in.medmate.pharmacy.application.audit.AuditReader.Rows;
import in.medmate.pharmacy.application.audit.AuditReader.Subject;
import in.medmate.pharmacy.application.audit.AuditReader.ViewQuery;
import in.medmate.pharmacy.application.audit.AuditReader.Views;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuditController {

  private final AuditReader audit;

  public AuditController(AuditReader audit) {
    this.audit = audit;
  }

  @GetMapping("/api/v1/admin/audit")
  public ResponseEntity<ApiResponse<Rows>> list(Query query) {
    return ResponseEntity.ok(ApiResponse.ok(audit.list(query)));
  }

  @GetMapping("/api/v1/admin/audit/{id}")
  public ResponseEntity<ApiResponse<Detail>> one(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(audit.one(id)));
  }

  @GetMapping("/api/v1/admin/sensitive-views")
  public ResponseEntity<ApiResponse<Views>> views(ViewQuery query) {
    return ResponseEntity.ok(ApiResponse.ok(audit.views(query)));
  }

  public record PhoneBody(String phone) {}

  @PostMapping("/api/v1/admin/sensitive-views/subject")
  public ResponseEntity<ApiResponse<Subject>> subject(@RequestBody PhoneBody body) {
    return ResponseEntity.ok(ApiResponse.ok(audit.subject(body.phone())));
  }
}
