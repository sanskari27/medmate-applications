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
    return window(raw, null, null, today);
  }

  public static Window window(String raw, String from, String to, LocalDate today) {
    String start = from == null ? "" : from.trim();
    String end = to == null ? "" : to.trim();
    String value = raw == null ? "" : raw.trim();
    if ("custom".equals(value) && start.isEmpty() && end.isEmpty()) {
      throw new ReportMoney.Invalid(ReportMoney.RANGE);
    }
    if (!start.isEmpty() || !end.isEmpty()) {
      ReportMoney.Window dates = ReportMoney.window(start, end, today);
      String label = value.isEmpty() ? "custom" : value;
      if (!label.equals("today")
          && !label.equals("month")
          && !label.equals("7d")
          && !label.equals("30d")
          && !label.equals("12m")
          && !label.equals("custom")) {
        throw new ReportMoney.Invalid(ReportMoney.RANGE);
      }
      return new Window(label, dates.from(), dates.to());
    }
    if (value.isEmpty()) {
      value = "month";
    }
    return switch (value) {
      case "today" -> new Window("today", today, today);
      case "month" -> month(today);
      case "7d" -> new Window("7d", today.minusDays(6), today);
      case "30d" -> new Window("30d", today.minusDays(29), today);
      case "12m" -> year(today);
      default -> throw new ReportMoney.Invalid(ReportMoney.RANGE);
    };
  }

  private static Window month(LocalDate today) {
    YearMonth current = YearMonth.from(today);
    return new Window("month", current.atDay(1), current.atEndOfMonth());
  }

  private static Window year(LocalDate today) {
    YearMonth end = YearMonth.from(today);
    return new Window("12m", end.minusMonths(11).atDay(1), end.atEndOfMonth());
  }
}
