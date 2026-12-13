package in.medmate.pharmacy.feature.oversight;

import in.medmate.pharmacy.application.dashboard.DashboardHome.Snapshot;
import in.medmate.pharmacy.application.oversight.InsightHome.Fleet;
import in.medmate.pharmacy.application.oversight.InsightService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InsightController {

  private final InsightService insights;

  public InsightController(InsightService insights) {
    this.insights = insights;
  }

  @GetMapping("/pharmacy-insights")
  public ResponseEntity<ApiResponse<Fleet>> list() {
    return ResponseEntity.ok(ApiResponse.ok(insights.list()));
  }

  @GetMapping("/pharmacy-insights/{id}")
  public ResponseEntity<ApiResponse<Snapshot>> one(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(insights.one(id)));
  }
}
