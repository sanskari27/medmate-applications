package in.medmate.pharmacy.feature.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.application.reports.ReportSheet;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class ReportControllerTest {

  private final ReportService reports = mock(ReportService.class);
  private final ReportController controller = new ReportController(reports);

  @Test
  void readIsJsonAndExportIsCsv() {
    ReportSheet sheet =
        new ReportSheet(
            true,
            ReportMoney.DISCLAIMER,
            "sales-summary",
            "Sales summary",
            "Sales dashboard & trends",
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 30),
            "01 Nov 2026 – 30 Nov 2026",
            false,
            List.of(),
            List.of(Map.of("particulars", "Cash sales", "amount", "0.00")),
            null,
            "0 bills · 0 units");
    when(reports.read("sales-summary", null, null, null, null, null, null)).thenReturn(sheet);
    when(reports.export("sales-summary", null, null, null, null, null, null))
        .thenReturn("Particulars,Amount\n");

    var read = controller.read("sales-summary", null, null, null, null, null, null);
    assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(read.getBody().success()).isTrue();
    assertThat(read.getBody().data().worksheet()).isTrue();
    assertThat(read.getBody().data().disclaimer()).isEqualTo(ReportMoney.DISCLAIMER);

    var exported = controller.export("sales-summary", null, null, null, null, null, null);
    assertThat(exported.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(exported.getHeaders().getContentType().toString()).contains("text/csv");
    assertThat(exported.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
        .isEqualTo("attachment; filename=\"sales-summary.csv\"");
    assertThat(exported.getBody()).isEqualTo("Particulars,Amount\n");
  }
}
