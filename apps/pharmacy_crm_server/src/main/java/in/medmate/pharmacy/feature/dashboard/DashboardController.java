package in.medmate.pharmacy.feature.dashboard;

import in.medmate.pharmacy.application.dashboard.DashboardHome.Snapshot;
import in.medmate.pharmacy.application.dashboard.DashboardService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {

  private final DashboardService dashboard;

  public DashboardController(DashboardService dashboard) {
    this.dashboard = dashboard;
  }

  @GetMapping("/pharmacy/dashboard")
  public ResponseEntity<ApiResponse<Snapshot>> read(
      @RequestParam(required = false) String range,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return ResponseEntity.ok(ApiResponse.ok(dashboard.read(range, from, to)));
  }
}
