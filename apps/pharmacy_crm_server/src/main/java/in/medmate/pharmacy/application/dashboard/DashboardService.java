package in.medmate.pharmacy.application.dashboard;

import in.medmate.pharmacy.application.dashboard.DashboardHome.Snapshot;
import in.medmate.pharmacy.application.reports.ReportHome;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import in.medmate.pharmacy.domain.dashboard.DashboardRules.Window;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

  private final ReportService reports;
  private final AppClock clock;

  public DashboardService(ReportService reports, AppClock clock) {
    this.reports = reports;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Snapshot read(String range) {
    return read(range, null, null);
  }

  @Transactional(readOnly = true)
  public Snapshot read(String range, String from, String to) {
    Principal actor = CurrentPrincipal.require();
    if (!DashboardRules.member(actor)) {
      throw ApiException.forbidden(DashboardRules.CANNOT_READ);
    }
    Window window = check(() -> DashboardRules.window(range, from, to, clock.today()));
    ReportHome home = reports.home(window.from(), window.to());
    Snapshot all =
        DashboardHome.build(home.books(), home.distributorRupees(), window, clock.today());
    return AccessPolicy.pharmacy(actor, actor.pharmacyId(), ReportMoney.READ)
        ? all
        : DashboardHome.withoutProfit(all);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (ReportMoney.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
