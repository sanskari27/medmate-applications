package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.application.dashboard.DashboardHome;
import in.medmate.pharmacy.application.dashboard.DashboardHome.Stock;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockDigestService {

  private final PharmacyRepository pharmacies;
  private final ReportService reports;
  private final PharmacyInboxService inbox;
  private final AppClock clock;

  public StockDigestService(
      PharmacyRepository pharmacies,
      ReportService reports,
      PharmacyInboxService inbox,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.reports = reports;
    this.inbox = inbox;
    this.clock = clock;
  }

  @Transactional
  public void run() {
    LocalDate today = clock.today();
    YearMonth month = clock.month();
    for (Pharmacy pharmacy : pharmacies.findByVerificationStatus("approved")) {
      digest(pharmacy, today, month);
    }
  }

  void digest(Pharmacy pharmacy, LocalDate today, YearMonth month) {
    Stock stock = DashboardHome.stock(reports.load(pharmacy.getId()).books(), month);
    String day = today.toString();
    if (pharmacy.isLowStockAlerts()) {
      if (stock.low() > 0) {
        inbox.record(
            pharmacy.getId(),
            InboxRules.STOCK_LOW,
            "Low stock",
            InboxRules.stockBody(stock.low(), "product is low stock", "products are low stock"),
            day,
            InboxRules.stockHref("low"),
            "stock-low:" + day);
      }
      if (stock.out() > 0) {
        inbox.record(
            pharmacy.getId(),
            InboxRules.STOCK_OUT,
            "Out of stock",
            InboxRules.stockBody(
                stock.out(), "product is out of stock", "products are out of stock"),
            day,
            InboxRules.stockHref("out"),
            "stock-out:" + day);
      }
    }
    if (stock.expiring() > 0) {
      inbox.record(
          pharmacy.getId(),
          InboxRules.STOCK_EXPIRING,
          "Expiring batches",
          InboxRules.stockBody(stock.expiring(), "batch is expiring", "batches are expiring"),
          day,
          InboxRules.stockHref("expiring"),
          "stock-expiring:" + day);
    }
    if (stock.expired() > 0) {
      inbox.record(
          pharmacy.getId(),
          InboxRules.STOCK_EXPIRED,
          "Expired batches",
          InboxRules.stockBody(stock.expired(), "batch is expired", "batches are expired"),
          day,
          InboxRules.stockHref("expired"),
          "stock-expired:" + day);
    }
  }
}
