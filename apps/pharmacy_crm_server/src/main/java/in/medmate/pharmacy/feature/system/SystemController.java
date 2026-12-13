package in.medmate.pharmacy.feature.system;

import in.medmate.pharmacy.application.system.SystemService;
import in.medmate.pharmacy.feature.system.dto.SystemResponse;
import in.medmate.pharmacy.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "System")
public class SystemController {

  private final SystemService system;

  public SystemController(SystemService system) {
    this.system = system;
  }

  @GetMapping("/")
  public ResponseEntity<ApiResponse<SystemResponse>> home() {
    return ResponseEntity.ok(ApiResponse.ok(SystemResponse.from(system.describe())));
  }
}
