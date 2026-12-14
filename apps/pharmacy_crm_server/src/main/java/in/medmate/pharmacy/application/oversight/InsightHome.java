package in.medmate.pharmacy.application.oversight;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class InsightHome {

  public static final String CANNOT_READ = "Pharmacy insights are not available.";
  public static final String FLAG_NOTE =
      "A flag count is not proof that invoicing or loose selling runs.";

  InsightHome() {}

  public record Profile(
      String city,
      String pharmacyType,
      String registrationType,
      boolean online,
      boolean kiosk,
      boolean lowStock,
      Instant createdAt,
      Instant submittedAt) {}

  public record Row(
      UUID pharmacyId,
      String name,
      String approvalStatus,
      Instant lastActivity,
      long openSupportCases,
      BigDecimal payable,
      boolean eInvoicing,
      boolean looseSelling,
      Profile profile) {}

  public record Outlet(
      UUID pharmacyId,
      String name,
      String approvalStatus,
      Instant lastActivity,
      long openSupportCases,
      int rank) {}

  public record FlagsEnabled(int eInvoicing, int looseSelling, String note) {}

  public record Slice(String label, int count) {}

  public record Rank(UUID pharmacyId, String name, String value) {}

  public record Quiet(UUID pharmacyId, String name) {}

  public record Board(
      int total,
      int approved,
      int pendingCompliance,
      int pendingAdmin,
      int rejected,
      int other,
      int onlineOrders,
      int kiosk,
      int eInvoicing,
      int looseSelling,
      int lowStockAlerts,
      int openSupport,
      int dormant,
      String daysToSubmit,
      List<Slice> byStatus,
      List<Slice> byType,
      List<Slice> byCity,
      List<Slice> byRegistration,
      List<Rank> payable,
      List<Rank> tickets,
      List<Quiet> quiet) {}

  public record Fleet(List<Outlet> outlets, FlagsEnabled flagsEnabled, Board board) {}

  public static boolean reader(Principal principal) {
    if (principal.disabled()) {
      return false;
    }
    return principal.kind() == AccountKind.ADMIN || principal.kind() == AccountKind.PLATFORM_STAFF;
  }

  public static Fleet fleet(List<Row> rows) {
    List<Row> ordered = new ArrayList<>(rows);
    ordered.sort(InsightHome::byPayable);
    List<Outlet> outlets = new ArrayList<>();
    int invoicing = 0;
    int loose = 0;
    int approved = 0;
    int pendingCompliance = 0;
    int pendingAdmin = 0;
    int rejected = 0;
    int other = 0;
    int online = 0;
    int kiosk = 0;
    int lowStock = 0;
    int openSupport = 0;
    int dormant = 0;
    int place = 1;
    Map<String, Integer> statuses = new LinkedHashMap<>();
    Map<String, Integer> types = new LinkedHashMap<>();
    Map<String, Integer> cities = new LinkedHashMap<>();
    Map<String, Integer> registrations = new LinkedHashMap<>();
    List<Long> submitDays = new ArrayList<>();
    List<Quiet> quiet = new ArrayList<>();
    List<Row> ticketRows = new ArrayList<>();
    for (Row row : ordered) {
      Profile profile = row.profile() == null ? EMPTY_PROFILE : row.profile();
      if (row.eInvoicing()) {
        invoicing++;
      }
      if (row.looseSelling()) {
        loose++;
      }
      if (profile.online()) {
        online++;
      }
      if (profile.kiosk()) {
        kiosk++;
      }
      if (profile.lowStock()) {
        lowStock++;
      }
      openSupport += (int) row.openSupportCases();
      switch (row.approvalStatus() == null ? "" : row.approvalStatus()) {
        case "approved" -> approved++;
        case "pending_compliance" -> pendingCompliance++;
        case "pending_admin" -> pendingAdmin++;
        case "rejected" -> rejected++;
        default -> other++;
      }
      bump(statuses, label(row.approvalStatus()));
      bump(types, label(profile.pharmacyType()));
      bump(cities, label(profile.city()));
      bump(registrations, label(profile.registrationType()));
      if (profile.createdAt() != null
          && profile.submittedAt() != null
          && !profile.submittedAt().isBefore(profile.createdAt())) {
        submitDays.add(ChronoUnit.DAYS.between(profile.createdAt(), profile.submittedAt()));
      }
      if ("approved".equals(row.approvalStatus()) && row.lastActivity() == null) {
        dormant++;
        if (quiet.size() < 5) {
          quiet.add(new Quiet(row.pharmacyId(), row.name()));
        }
      }
      if (row.openSupportCases() > 0) {
        ticketRows.add(row);
      }
      outlets.add(
          new Outlet(
              row.pharmacyId(),
              row.name(),
              row.approvalStatus(),
              row.lastActivity(),
              row.openSupportCases(),
              place));
      place++;
    }
    List<Rank> payable = new ArrayList<>();
    for (Row row : ordered) {
      if (payable.size() == 5) {
        break;
      }
      BigDecimal amount = money(row.payable());
      if (amount.signum() <= 0) {
        continue;
      }
      payable.add(new Rank(row.pharmacyId(), row.name(), ReportMoney.text(amount)));
    }
    ticketRows.sort(
        Comparator.comparingLong(Row::openSupportCases).reversed().thenComparing(Row::pharmacyId));
    List<Rank> tickets = new ArrayList<>();
    for (Row row : ticketRows) {
      if (tickets.size() == 5) {
        break;
      }
      tickets.add(new Rank(row.pharmacyId(), row.name(), Long.toString(row.openSupportCases())));
    }
    Board board =
        new Board(
            ordered.size(),
            approved,
            pendingCompliance,
            pendingAdmin,
            rejected,
            other,
            online,
            kiosk,
            invoicing,
            loose,
            lowStock,
            openSupport,
            dormant,
            medianDays(submitDays),
            slices(statuses),
            slices(types),
            slices(cities),
            slices(registrations),
            List.copyOf(payable),
            List.copyOf(tickets),
            List.copyOf(quiet));
    return new Fleet(List.copyOf(outlets), new FlagsEnabled(invoicing, loose, FLAG_NOTE), board);
  }

  private static BigDecimal money(BigDecimal value) {
    return value == null ? ReportMoney.ZERO : value;
  }

  private static final Profile EMPTY_PROFILE =
      new Profile(null, null, null, false, false, false, null, null);

  private static void bump(Map<String, Integer> counts, String label) {
    counts.merge(label, 1, Integer::sum);
  }

  private static String label(String raw) {
    if (raw == null || raw.isBlank()) {
      return "Unknown";
    }
    return raw.trim();
  }

  private static List<Slice> slices(Map<String, Integer> counts) {
    List<Map.Entry<String, Integer>> rows = new ArrayList<>(counts.entrySet());
    rows.sort(
        Comparator.comparing((Map.Entry<String, Integer> row) -> row.getValue())
            .reversed()
            .thenComparing(Map.Entry::getKey));
    List<Slice> slices = new ArrayList<>();
    int rest = 0;
    for (int index = 0; index < rows.size(); index++) {
      if (index < 5) {
        slices.add(new Slice(rows.get(index).getKey(), rows.get(index).getValue()));
      } else {
        rest += rows.get(index).getValue();
      }
    }
    if (rest > 0) {
      slices.add(new Slice("Other", rest));
    }
    return List.copyOf(slices);
  }

  private static String medianDays(List<Long> days) {
    if (days.isEmpty()) {
      return null;
    }
    List<Long> ordered = new ArrayList<>(days);
    ordered.sort(Comparator.naturalOrder());
    int mid = ordered.size() / 2;
    long median =
        ordered.size() % 2 == 1 ? ordered.get(mid) : (ordered.get(mid - 1) + ordered.get(mid)) / 2;
    return Long.toString(median);
  }

  static int byPayable(Row left, Row right) {
    int payable = money(right.payable()).compareTo(money(left.payable()));
    if (payable != 0) {
      return payable;
    }
    return left.pharmacyId().compareTo(right.pharmacyId());
  }
}
