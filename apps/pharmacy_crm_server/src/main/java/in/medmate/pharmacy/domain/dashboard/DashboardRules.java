package in.medmate.pharmacy.domain.dashboard;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;

public final class DashboardRules {

  public static final String CANNOT_READ = "The dashboard cannot be read.";

  DashboardRules() {}

  public record Window(String range, LocalDate from, LocalDate to) {}

  public static boolean member(Principal principal) {
    if (principal.disabled()) {
      return false;
    }
    if (principal.pharmacyId() == null) {
      return false;
    }
    if (!"approved".equals(principal.verificationStatus())) {
      return false;
    }
    if (principal.kind() == AccountKind.PHARMACY_OWNER) {
      return true;
    }
    return principal.kind() == AccountKind.PHARMACY_STAFF;
  }

  public static Window window(String raw, LocalDate today) {
    String value = raw == null ? "" : raw.trim();
    if (value.isEmpty()) {
      value = "7d";
    }
    return switch (value) {
      case "7d" -> new Window("7d", today.minusDays(6), today);
      case "30d" -> new Window("30d", today.minusDays(29), today);
      case "12m" -> year(today);
      default -> throw new ReportMoney.Invalid(ReportMoney.RANGE);
    };
  }

  private static Window year(LocalDate today) {
    YearMonth end = YearMonth.from(today);
    return new Window("12m", end.minusMonths(11).atDay(1), end.atEndOfMonth());
  }
}
