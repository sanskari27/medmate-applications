package in.medmate.pharmacy.feature.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.dashboard.DashboardHome;
import in.medmate.pharmacy.application.dashboard.DashboardService;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class DashboardControllerTest {

  private final DashboardService dashboard = mock(DashboardService.class);
  private final DashboardController controller = new DashboardController(dashboard);

  @Test
  void readReturnsTheSnapshot() {
    LocalDate today = LocalDate.of(2026, 12, 13);
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(ReportBooks.empty(), 0, DashboardRules.window("7d", today), today);
    when(dashboard.read("7d", null, null)).thenReturn(snapshot);

    var response = controller.read("7d", null, null);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody().success()).isTrue();
    assertThat(response.getBody().data().worksheet()).isTrue();
    assertThat(response.getBody().data()).isSameAs(snapshot);
  }
}
