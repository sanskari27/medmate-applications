package in.medmate.pharmacy.application.oversight;

import in.medmate.pharmacy.application.dashboard.DashboardHome;
import in.medmate.pharmacy.application.dashboard.DashboardHome.Snapshot;
import in.medmate.pharmacy.application.oversight.InsightHome.Fleet;
import in.medmate.pharmacy.application.oversight.InsightHome.Row;
import in.medmate.pharmacy.application.reports.ReportHome;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.LatestSale;
import in.medmate.pharmacy.persistence.billing.PayableTotal;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.support.OpenCase;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InsightService {

  private final PharmacyRepository pharmacies;
  private final BillRepository bills;
  private final SupportCaseRepository cases;
  private final ReportService reports;
  private final AppClock clock;

  public InsightService(
      PharmacyRepository pharmacies,
      BillRepository bills,
      SupportCaseRepository cases,
      ReportService reports,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.bills = bills;
    this.cases = cases;
    this.reports = reports;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Fleet list() {
    Principal reader = require(StaffRight.PHARMACIES_READ);
    Map<UUID, Instant> activity = activity();
    // The order and the rank come from this total, so without the right it is not even loaded.
    Map<UUID, BigDecimal> payable =
        StaffRight.PHARMACY_TRADING_READ.allows(reader) ? payable() : Map.of();
    Map<UUID, Long> open = openCases();
    List<Row> rows = new ArrayList<>();
    for (Pharmacy pharmacy : pharmacies.findAll()) {
      UUID id = pharmacy.getId();
      rows.add(
          new Row(
              id,
              pharmacy.getName(),
              pharmacy.reviewStatus(),
              activity.get(id),
              open.getOrDefault(id, 0L),
              payable.getOrDefault(id, ReportMoney.ZERO),
              pharmacy.isEInvoicing(),
              pharmacy.isLooseSelling(),
              new InsightHome.Profile(
                  pharmacy.getCity(),
                  pharmacy.getPharmacyType(),
                  pharmacy.getRegistrationType(),
                  pharmacy.isAcceptOnlineOrders(),
                  pharmacy.isSelfOrderKiosk(),
                  pharmacy.isLowStockAlerts(),
                  pharmacy.getCreatedAt(),
                  pharmacy.getSubmittedAt())));
    }
    return InsightHome.fleet(rows);
  }

  @Transactional(readOnly = true)
  public Snapshot one(UUID pharmacyId) {
    require(StaffRight.PHARMACY_TRADING_READ);
    ReportHome home = reports.load(pharmacyId);
    LocalDate today = clock.today();
    return DashboardHome.build(
        home.books(), home.distributorRupees(), DashboardRules.window("30d", today), today);
  }

  private static Principal require(StaffRight right) {
    Principal principal = CurrentPrincipal.require();
    if (!right.allows(principal)) {
      throw ApiException.forbidden(InsightHome.CANNOT_READ);
    }
    return principal;
  }

  private Map<UUID, Instant> activity() {
    Map<UUID, Instant> activity = new HashMap<>();
    for (LatestSale sale : bills.latestSales()) {
      activity.put(sale.pharmacyId(), sale.soldAt());
    }
    return activity;
  }

  private Map<UUID, BigDecimal> payable() {
    Map<UUID, BigDecimal> payable = new HashMap<>();
    for (PayableTotal total : bills.payableTotals()) {
      payable.put(total.pharmacyId(), total.total());
    }
    return payable;
  }

  private Map<UUID, Long> openCases() {
    Map<UUID, Long> open = new HashMap<>();
    for (OpenCase row : cases.openCases()) {
      open.put(row.pharmacyId(), row.total());
    }
    return open;
  }
}
