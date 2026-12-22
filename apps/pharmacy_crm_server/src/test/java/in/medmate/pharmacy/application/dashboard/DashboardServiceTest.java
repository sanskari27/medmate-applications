package in.medmate.pharmacy.application.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportHome;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class DashboardServiceTest {

  private final ReportService reports = mock(ReportService.class);
  private final AppClock clock =
      new AppClock(Clock.fixed(Instant.parse("2026-12-13T08:00:00Z"), ZoneId.of("Asia/Kolkata")));
  private final DashboardService service = new DashboardService(reports, clock);
  private final UUID pharmacyId = UUID.randomUUID();

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void ownerAndStaffWithoutReportsReadTheSelectedRange() {
    when(reports.home(any(), any())).thenReturn(new ReportHome(ReportBooks.empty(), 0));
    actor(AccountKind.PHARMACY_OWNER, false, "approved");
    DashboardHome.Snapshot week = service.read("7d");
    assertThat(week.worksheet()).isTrue();
    assertThat(week.disclaimer()).isEqualTo(ReportMoney.DISCLAIMER);
    assertThat(week.range()).isEqualTo("7d");
    assertThat(week.from()).hasToString("2026-12-07");
    assertThat(week.to()).hasToString("2026-12-13");
    assertThat(week.dues().patients()).isEqualTo("0.00");
    assertThat(week.dues().hospitals()).isEqualTo("0.00");
    assertThat(week.dues().distributors()).isZero();
    assertThat(week.stock().expiring()).isZero();
    assertThat(week.stock().expired()).isZero();

    actor(AccountKind.PHARMACY_STAFF, false, "approved");
    assertThat(service.read(null).range()).isEqualTo("month");
    assertThat(service.read("  ").range()).isEqualTo("month");
    assertThat(service.read("month").from()).hasToString("2026-12-01");
    assertThat(service.read("month").to()).hasToString("2026-12-31");
    assertThat(service.read("30d").from()).hasToString("2026-11-14");
    assertThat(service.read("12m").from()).hasToString("2026-01-01");
    assertThat(service.read("12m").to()).hasToString("2026-12-31");
    assertThat(service.read("today").from()).hasToString("2026-12-13");
    DashboardHome.Snapshot custom = service.read("custom", "2026-12-01", "2026-12-04");
    assertThat(custom.range()).isEqualTo("custom");
    assertThat(custom.from()).hasToString("2026-12-01");
    assertThat(custom.to()).hasToString("2026-12-04");
    assertThat(custom.window().buckets()).hasSize(4);
    assertThat(service.read("custom", "2026-09-01", "2026-12-13").window().buckets()).hasSize(4);
    assertThat(service.read("custom", "2026-12-01", "2026-12-10").window().buckets()).hasSize(10);
    assertThat(service.read("custom", "2026-09-15", "2026-12-13").window().buckets()).hasSize(4);
  }

  @Test
  void badRangeIsRejectedAfterMembership() {
    actor(AccountKind.PHARMACY_OWNER, false, "pending");
    assertThatThrownBy(() -> service.read("nope"))
        .isInstanceOf(ApiException.class)
        .hasMessage(DashboardRules.CANNOT_READ)
        .extracting(exception -> ((ApiException) exception).getStatus())
        .isEqualTo(HttpStatus.FORBIDDEN);

    actor(AccountKind.PHARMACY_OWNER, false, "approved");
    assertThatThrownBy(() -> service.read("1y"))
        .isInstanceOf(ApiException.class)
        .hasMessage(ReportMoney.RANGE)
        .extracting(exception -> ((ApiException) exception).getStatus())
        .isEqualTo(HttpStatus.BAD_REQUEST);

    actor(AccountKind.CUSTOMER, false, "approved");
    assertThatThrownBy(() -> service.read("7d")).hasMessage(DashboardRules.CANNOT_READ);
    actor(AccountKind.PHARMACY_OWNER, true, "approved");
    assertThatThrownBy(() -> service.read("7d")).hasMessage(DashboardRules.CANNOT_READ);
    actor(AccountKind.PHARMACY_STAFF, false, "approved", null);
    assertThatThrownBy(() -> service.read("7d")).hasMessage(DashboardRules.CANNOT_READ);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.read("7d")).isInstanceOf(ApiException.class);
  }

  private void actor(AccountKind kind, boolean disabled, String status) {
    actor(kind, disabled, status, pharmacyId);
  }

  private void actor(AccountKind kind, boolean disabled, String status, UUID pharmacy) {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(), kind, pharmacy, disabled, false, status, List.of(), List.of()));
  }
}
