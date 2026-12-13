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
        .isEqualTo(new DashboardRules.Window("7d", LocalDate.of(2026, 12, 7), TODAY));
    assertThat(DashboardRules.window("  ", TODAY).range()).isEqualTo("7d");
    assertThat(DashboardRules.window(" 30d ", TODAY))
        .isEqualTo(new DashboardRules.Window("30d", LocalDate.of(2026, 11, 14), TODAY));
    assertThat(DashboardRules.window("12m", TODAY))
        .isEqualTo(
            new DashboardRules.Window("12m", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
    assertThatThrownBy(() -> DashboardRules.window("1y", TODAY)).hasMessage(ReportMoney.RANGE);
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
