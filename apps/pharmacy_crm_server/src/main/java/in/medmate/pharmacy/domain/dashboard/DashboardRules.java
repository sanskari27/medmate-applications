package in.medmate.pharmacy.domain.dashboard;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;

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
    if (from != null && !from.isBlank() && to != null && !to.isBlank()) {
      try {
        LocalDate start = LocalDate.parse(from.trim());
        LocalDate end = LocalDate.parse(to.trim());
        if (end.isBefore(start)) {
          throw new ReportMoney.Invalid(ReportMoney.RANGE);
        }
        String key = raw == null || raw.isBlank() ? "custom" : raw.trim();
        return new Window(key, start, end);
      } catch (DateTimeParseException invalid) {
        throw new ReportMoney.Invalid(ReportMoney.RANGE);
      }
    }
    String value = raw == null ? "" : raw.trim();
    if (value.isEmpty()) {
      value = "month";
    }
    return switch (value) {
      case "7d" -> new Window("7d", today.minusDays(6), today);
      case "30d" -> new Window("30d", today.minusDays(29), today);
      case "12m" -> year(today);
      case "month" ->
          new Window(
              "month", today.withDayOfMonth(1), today.with(TemporalAdjusters.lastDayOfMonth()));
      default -> throw new ReportMoney.Invalid(ReportMoney.RANGE);
    };
  }

  private static Window year(LocalDate today) {
    YearMonth end = YearMonth.from(today);
    return new Window("12m", end.minusMonths(11).atDay(1), end.atEndOfMonth());
  }
}
