package in.medmate.pharmacy.feature.oversight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.dashboard.DashboardHome;
import in.medmate.pharmacy.application.oversight.InsightHome;
import in.medmate.pharmacy.application.oversight.InsightService;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class InsightControllerTest {

  private final InsightService insights = mock(InsightService.class);
  private final InsightController controller = new InsightController(insights);

  @Test
  void listAndOneReturnTheBodies() {
    InsightHome.Fleet fleet = InsightHome.fleet(List.of());
    LocalDate today = LocalDate.of(2026, 12, 13);
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(ReportBooks.empty(), 0, DashboardRules.window("30d", today), today);
    UUID id = UUID.randomUUID();
    when(insights.list()).thenReturn(fleet);
    when(insights.one(id)).thenReturn(snapshot);

    var listed = controller.list();
    assertThat(listed.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(listed.getBody().success()).isTrue();
    assertThat(listed.getBody().data()).isSameAs(fleet);
    assertThat(listed.getBody().data().flagsEnabled().note()).isEqualTo(InsightHome.FLAG_NOTE);

    var one = controller.one(id);
    assertThat(one.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(one.getBody().data().worksheet()).isTrue();
    assertThat(one.getBody().data()).isSameAs(snapshot);
  }
}
