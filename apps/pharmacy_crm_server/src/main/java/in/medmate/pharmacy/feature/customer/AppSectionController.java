package in.medmate.pharmacy.feature.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.customer.AppSectionService;
import in.medmate.pharmacy.application.customer.AppSectionService.SectionBody;
import in.medmate.pharmacy.application.customer.AppSectionService.SectionList;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AppSectionController {

  private final AppSectionService sections;

  public AppSectionController(AppSectionService sections) {
    this.sections = sections;
  }

  @GetMapping("/api/v1/app-sections")
  public ResponseEntity<ApiResponse<SectionList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(sections.list()));
  }

  @PostMapping("/api/v1/app-sections")
  public ResponseEntity<ApiResponse<SectionBody>> create(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(sections.create(body)));
  }

  @PutMapping("/api/v1/app-sections/{id}")
  public ResponseEntity<ApiResponse<SectionBody>> update(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(sections.update(id, body)));
  }

  @GetMapping("/api/v1/customer/app-sections")
  public ResponseEntity<ApiResponse<SectionList>> published() {
    return ResponseEntity.ok(ApiResponse.ok(sections.published()));
  }
}
