package in.medmate.pharmacy.application.oversight;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class InsightHome {

  public static final String CANNOT_READ = "Pharmacy insights are not available.";
  public static final String FLAG_NOTE =
      "A flag count is not proof that invoicing or loose selling runs.";

  InsightHome() {}

  public record Row(
      UUID pharmacyId,
      String name,
      String approvalStatus,
      Instant lastActivity,
      long openSupportCases,
      BigDecimal payable,
      boolean eInvoicing,
      boolean looseSelling) {}

  public record Outlet(
      UUID pharmacyId,
      String name,
      String approvalStatus,
      Instant lastActivity,
      long openSupportCases,
      int rank) {}

  public record FlagsEnabled(int eInvoicing, int looseSelling, String note) {}

  public record Fleet(List<Outlet> outlets, FlagsEnabled flagsEnabled) {}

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
    int place = 1;
    for (Row row : ordered) {
      if (row.eInvoicing()) {
        invoicing++;
      }
      if (row.looseSelling()) {
        loose++;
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
    return new Fleet(List.copyOf(outlets), new FlagsEnabled(invoicing, loose, FLAG_NOTE));
  }

  static int byPayable(Row left, Row right) {
    int payable = right.payable().compareTo(left.payable());
    if (payable != 0) {
      return payable;
    }
    return left.pharmacyId().compareTo(right.pharmacyId());
  }
}
