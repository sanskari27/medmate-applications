package in.medmate.pharmacy.application.notifications;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockDigestServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-21T02:30:00Z");
  private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000001");

  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final ReportService reports = mock(ReportService.class);
  private final PharmacyInboxService inbox = mock(PharmacyInboxService.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final StockDigestService digest =
      new StockDigestService(pharmacies, reports, inbox, clock);

  @Test
  void oneBrokenShopDoesNotStopTheOthers() {
    Pharmacy broken = mock(Pharmacy.class);
    when(broken.getId()).thenReturn(UUID.randomUUID());
    Pharmacy fine = mock(Pharmacy.class);
    when(fine.getId()).thenReturn(PHARMACY);
    when(fine.isLowStockAlerts()).thenReturn(true);
    when(pharmacies.findByVerificationStatus("approved")).thenReturn(List.of(broken, fine));
    when(reports.shelf(broken.getId())).thenThrow(new IllegalStateException("broken"));
    when(reports.shelf(PHARMACY)).thenReturn(books());
    digest.run();
    verify(inbox, org.mockito.Mockito.atLeastOnce())
        .record(eq(PHARMACY), any(), any(), any(), any(), any(), any());
  }

  @Test
  void writesDailyDigestsAndHonoursLowStockAlerts() {
    Pharmacy pharmacy = mock(Pharmacy.class);
    when(pharmacy.getId()).thenReturn(PHARMACY);
    when(pharmacy.isLowStockAlerts()).thenReturn(true);
    when(pharmacies.findByVerificationStatus("approved")).thenReturn(List.of(pharmacy));
    when(reports.shelf(PHARMACY)).thenReturn(books());

    digest.run();
    String day = LocalDate.of(2026, 12, 21).toString();
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.STOCK_LOW),
            eq("Low stock"),
            eq("1 product is low stock"),
            eq(day),
            eq("/inventory?filter=low"),
            eq("stock-low:" + day));
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.STOCK_OUT),
            eq("Out of stock"),
            eq("1 product is out of stock"),
            eq(day),
            eq("/inventory?filter=out"),
            eq("stock-out:" + day));
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.STOCK_EXPIRING),
            eq("Expiring batches"),
            eq("1 batch is expiring"),
            eq(day),
            eq("/inventory?filter=expiring"),
            eq("stock-expiring:" + day));
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.STOCK_EXPIRED),
            eq("Expired batches"),
            eq("1 batch is expired"),
            eq(day),
            eq("/inventory?filter=expired"),
            eq("stock-expired:" + day));

    when(pharmacy.isLowStockAlerts()).thenReturn(false);
    digest.digest(pharmacy, LocalDate.of(2026, 12, 21), YearMonth.of(2026, 12));
    verify(inbox, never())
        .record(
            eq(PHARMACY),
            eq(InboxRules.STOCK_LOW),
            any(),
            any(),
            any(),
            any(),
            eq("stock-low:" + day + "-again"));
  }

  @Test
  void skipsZeroCounts() {
    Pharmacy pharmacy = mock(Pharmacy.class);
    when(pharmacy.getId()).thenReturn(PHARMACY);
    when(pharmacy.isLowStockAlerts()).thenReturn(true);
    when(reports.shelf(PHARMACY)).thenReturn(ReportBooks.empty());
    digest.digest(pharmacy, clock.today(), clock.month());
    verify(inbox, never()).record(any(), any(), any(), any(), any(), any(), any());
    new StockDigestSweep(digest).sweep();
  }

  private static ReportBooks books() {
    Product low =
        new Product(
            "low",
            "Low",
            "strip",
            "drug",
            5,
            null,
            null,
            List.of(new Batch("B1", "2027-06", 2, BigDecimal.ONE, BigDecimal.TEN, 0)));
    Product out = new Product("out", "Out", "strip", "drug", 1, null, null, List.of());
    Product expiring =
        new Product(
            "exp",
            "Exp",
            "strip",
            "drug",
            0,
            null,
            null,
            List.of(new Batch("B2", "2026-12", 3, BigDecimal.ONE, BigDecimal.TEN, 0)));
    Product expired =
        new Product(
            "old",
            "Old",
            "strip",
            "drug",
            0,
            null,
            null,
            List.of(new Batch("B3", "2026-01", 3, BigDecimal.ONE, BigDecimal.TEN, 0)));
    return new ReportBooks(
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(low, out, expiring, expired),
        List.of(),
        List.of(),
        List.of());
  }
}
