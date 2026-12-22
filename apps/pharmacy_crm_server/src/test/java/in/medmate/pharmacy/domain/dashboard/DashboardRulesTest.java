package in.medmate.pharmacy.domain.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardRulesTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
  private static final UUID PHARMACY = UUID.randomUUID();

  @Test
  void rangeIsSevenDaysThirtyDaysOrTwelveMonths() {
    new DashboardRules();
    assertThat(DashboardRules.window(null, TODAY))
        .isEqualTo(
            new DashboardRules.Window(
                "month", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
    assertThat(DashboardRules.window("  ", TODAY).range()).isEqualTo("month");
    assertThat(DashboardRules.window("month", TODAY))
        .isEqualTo(
            new DashboardRules.Window(
                "month", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
    assertThat(DashboardRules.window("7d", TODAY))
        .isEqualTo(new DashboardRules.Window("7d", LocalDate.of(2026, 12, 7), TODAY));
    assertThat(DashboardRules.window(" 30d ", TODAY))
        .isEqualTo(new DashboardRules.Window("30d", LocalDate.of(2026, 11, 14), TODAY));
    assertThat(DashboardRules.window("12m", TODAY))
        .isEqualTo(
            new DashboardRules.Window("12m", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
    assertThatThrownBy(() -> DashboardRules.window("1y", TODAY)).hasMessage(ReportMoney.RANGE);
    assertThat(DashboardRules.window("today", TODAY))
        .isEqualTo(new DashboardRules.Window("today", TODAY, TODAY));
    assertThat(DashboardRules.window("custom", "2026-12-01", "2026-12-10", TODAY))
        .isEqualTo(
            new DashboardRules.Window(
                "custom", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)));
    assertThat(DashboardRules.window("today", "2026-12-13", "2026-12-13", TODAY))
        .isEqualTo(new DashboardRules.Window("today", TODAY, TODAY));
    assertThat(DashboardRules.window("month", "2026-12-01", "2026-12-31", TODAY).range())
        .isEqualTo("month");
    assertThat(DashboardRules.window("7d", "2026-11-01", "2026-11-03", TODAY).range())
        .isEqualTo("7d");
    assertThatThrownBy(() -> DashboardRules.window("1y", "2026-12-01", "2026-12-02", TODAY))
        .hasMessage(ReportMoney.RANGE);
    assertThatThrownBy(() -> DashboardRules.window("custom", TODAY)).hasMessage(ReportMoney.RANGE);
    assertThatThrownBy(() -> DashboardRules.window("custom", "2026-12-10", "", TODAY))
        .hasMessage(ReportMoney.RANGE);
    assertThatThrownBy(() -> DashboardRules.window("custom", "2026-12-10", "2026-12-01", TODAY))
        .hasMessage(ReportMoney.RANGE);
    assertThatThrownBy(() -> DashboardRules.window("custom", "", "2026-12-10", TODAY))
        .hasMessage(ReportMoney.RANGE);
    assertThat(DashboardRules.window("", "2026-12-01", "2026-12-02", TODAY).range())
        .isEqualTo("custom");
    assertThat(DashboardRules.window("30d", "2026-11-14", "2026-12-13", TODAY).range())
        .isEqualTo("30d");
    assertThat(DashboardRules.window("12m", "2026-01-01", "2026-12-31", TODAY).range())
        .isEqualTo("12m");
  }

  @Test
  void anyApprovedOwnerOrStaffMayRead() {
    assertThat(
            DashboardRules.member(actor(AccountKind.PHARMACY_OWNER, false, PHARMACY, "approved")))
        .isTrue();
    assertThat(
            DashboardRules.member(actor(AccountKind.PHARMACY_STAFF, false, PHARMACY, "approved")))
        .isTrue();
    assertThat(DashboardRules.member(actor(AccountKind.PHARMACY_OWNER, true, PHARMACY, "approved")))
        .isFalse();
    assertThat(DashboardRules.member(actor(AccountKind.PHARMACY_OWNER, false, null, "approved")))
        .isFalse();
    assertThat(DashboardRules.member(actor(AccountKind.PHARMACY_OWNER, false, PHARMACY, "pending")))
        .isFalse();
    assertThat(DashboardRules.member(actor(AccountKind.CUSTOMER, false, PHARMACY, "approved")))
        .isFalse();
  }

  private static Principal actor(
      AccountKind kind, boolean disabled, UUID pharmacyId, String status) {
    return new Principal(
        UUID.randomUUID(), kind, pharmacyId, disabled, false, status, List.of(), List.of());
  }
}
