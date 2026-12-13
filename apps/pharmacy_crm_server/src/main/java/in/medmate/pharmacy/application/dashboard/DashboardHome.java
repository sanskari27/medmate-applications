package in.medmate.pharmacy.application.dashboard;

import in.medmate.pharmacy.application.reports.PurchaseLines;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Expense;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import in.medmate.pharmacy.application.reports.ReportWorksheets;
import in.medmate.pharmacy.application.reports.SaleLines;
import in.medmate.pharmacy.domain.dashboard.DashboardRules.Window;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.stock.StockRules;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DashboardHome {

  private static final DateTimeFormatter WEEKDAY =
      DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);
  private static final DateTimeFormatter DAY_LABEL =
      DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
  private static final DateTimeFormatter MONTH_LABEL =
      DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);

  DashboardHome() {}

  public record Snapshot(
      boolean worksheet,
      String disclaimer,
      String range,
      LocalDate from,
      LocalDate to,
      Today today,
      RangeWindow window,
      Month month,
      Dues dues,
      Stock stock,
      List<RecentBill> recent,
      List<Seller> topSellers) {}

  public record Today(
      Sales sales,
      Purchases purchases,
      String expenses,
      String netSales,
      String cash,
      String udhaar,
      String averageBill,
      String returns) {}

  public record RangeWindow(
      Sales sales, Purchases purchases, String expenses, List<Bucket> buckets) {}

  public record Month(String netSales, String purchases, String expenses) {}

  public record Bucket(
      String label,
      String cash,
      String udhaar,
      int cashBills,
      int udhaarBills,
      String sales,
      String purchases) {}

  public record RecentBill(String number, String patient, String tender, String payable) {}

  public record Seller(String name, int qty, String amount) {}

  public record Sales(
      String taxable,
      String cgst,
      String sgst,
      String tax,
      String inclusive,
      String cogs,
      int qty) {}

  public record Purchases(
      String taxable, String cgst, String sgst, String tax, String total, int qty) {}

  public record Dues(String patients, long distributors) {}

  public record Stock(int low, int out, int expiring, int expired) {}

  public static Snapshot build(
      ReportBooks books, long distributorRupees, Window window, LocalDate today) {
    List<SaleLines.Move> sales = SaleLines.moves(books);
    List<PurchaseLines.Move> purchases = PurchaseLines.moves(books);
    YearMonth month = YearMonth.from(today);
    return new Snapshot(
        true,
        ReportMoney.DISCLAIMER,
        window.range(),
        window.from(),
        window.to(),
        today(books, sales, purchases, today),
        new RangeWindow(
            sold(SaleLines.sum(between(sales, window.from(), window.to()))),
            bought(PurchaseLines.sum(betweenPurchases(purchases, window.from(), window.to()))),
            expenses(books, window.from(), window.to()),
            buckets(books, sales, purchases, window)),
        new Month(
            money(inclusive(between(sales, month.atDay(1), month.atEndOfMonth()))),
            money(purchaseTotal(betweenPurchases(purchases, month.atDay(1), month.atEndOfMonth()))),
            expenses(books, month.atDay(1), month.atEndOfMonth())),
        new Dues(
            ReportMoney.text(ReportWorksheets.udhaarOutstanding(books, today)), distributorRupees),
        stock(books, month),
        recent(books),
        sellers(sales));
  }

  private static Today today(
      ReportBooks books,
      List<SaleLines.Move> sales,
      List<PurchaseLines.Move> purchases,
      LocalDate day) {
    List<SaleLines.Move> moves = between(sales, day, day);
    BigDecimal net = inclusive(moves);
    int bills = billCount(books, day, day, null);
    BigDecimal average =
        bills == 0
            ? ReportMoney.ZERO
            : ReportMoney.money(net.divide(BigDecimal.valueOf(bills), 2, RoundingMode.HALF_UP));
    return new Today(
        sold(SaleLines.sum(moves)),
        bought(PurchaseLines.sum(betweenPurchases(purchases, day, day))),
        expenses(books, day, day),
        money(net),
        money(inclusive(tender(moves, false))),
        money(inclusive(tender(moves, true))),
        money(average),
        money(returned(books, day, day)));
  }

  private static Sales sold(SaleLines.Totals totals) {
    return new Sales(
        ReportMoney.text(totals.taxable()),
        ReportMoney.text(totals.cgst()),
        ReportMoney.text(totals.sgst()),
        ReportMoney.text(totals.tax()),
        ReportMoney.text(totals.inclusive()),
        ReportMoney.text(totals.cogs()),
        totals.qty());
  }

  private static Purchases bought(PurchaseLines.Totals totals) {
    return new Purchases(
        ReportMoney.text(totals.taxable()),
        ReportMoney.text(totals.cgst()),
        ReportMoney.text(totals.sgst()),
        ReportMoney.text(totals.tax()),
        ReportMoney.text(totals.total()),
        totals.qty());
  }

  private static String expenses(ReportBooks books, LocalDate from, LocalDate to) {
    BigDecimal total = ReportMoney.ZERO;
    for (Expense expense : books.expenses()) {
      if (inside(expense.spentOn(), from, to)) {
        total = ReportMoney.money(total.add(expense.amount()));
      }
    }
    return ReportMoney.text(total);
  }

  private static Stock stock(ReportBooks books, YearMonth month) {
    int low = 0;
    int out = 0;
    int expiring = 0;
    int expired = 0;
    for (Product product : books.products()) {
      long units = 0;
      for (Batch batch : product.batches()) {
        units += batch.qty();
        if (StockRules.expiring(batch.qty(), batch.expiry(), month)) {
          expiring++;
        }
        if (StockRules.expired(batch.qty(), batch.expiry(), month)) {
          expired++;
        }
      }
      if (StockRules.low(units, product.reorder())) {
        low++;
      }
      if (StockRules.out(units)) {
        out++;
      }
    }
    return new Stock(low, out, expiring, expired);
  }

  private static List<Bucket> buckets(
      ReportBooks books,
      List<SaleLines.Move> sales,
      List<PurchaseLines.Move> purchases,
      Window window) {
    List<Bucket> rows = new ArrayList<>();
    if ("12m".equals(window.range())) {
      YearMonth cursor = YearMonth.from(window.from());
      YearMonth end = YearMonth.from(window.to());
      while (!cursor.isAfter(end)) {
        rows.add(
            bucket(
                books,
                sales,
                purchases,
                cursor.atDay(1),
                cursor.atEndOfMonth(),
                MONTH_LABEL.format(cursor)));
        cursor = cursor.plusMonths(1);
      }
      return rows;
    }
    DateTimeFormatter labels = "30d".equals(window.range()) ? DAY_LABEL : WEEKDAY;
    LocalDate day = window.from();
    while (!day.isAfter(window.to())) {
      rows.add(bucket(books, sales, purchases, day, day, labels.format(day)));
      day = day.plusDays(1);
    }
    return rows;
  }

  private static Bucket bucket(
      ReportBooks books,
      List<SaleLines.Move> sales,
      List<PurchaseLines.Move> purchases,
      LocalDate from,
      LocalDate to,
      String label) {
    List<SaleLines.Move> moves = between(sales, from, to);
    return new Bucket(
        label,
        money(inclusive(tender(moves, false))),
        money(inclusive(tender(moves, true))),
        billCount(books, from, to, false),
        billCount(books, from, to, true),
        money(inclusive(moves)),
        money(purchaseTotal(betweenPurchases(purchases, from, to))));
  }

  private static List<RecentBill> recent(ReportBooks books) {
    List<Bill> bills = new ArrayList<>(books.bills());
    bills.sort(
        Comparator.comparing(Bill::soldAt)
            .reversed()
            .thenComparing(Comparator.comparing(Bill::number).reversed()));
    List<RecentBill> rows = new ArrayList<>();
    for (Bill bill : bills) {
      if (rows.size() == 6) {
        break;
      }
      rows.add(
          new RecentBill(
              bill.number(), bill.party(), bill.tender(), ReportMoney.text(bill.payable())));
    }
    return rows;
  }

  private static List<Seller> sellers(List<SaleLines.Move> sales) {
    Map<String, SellerAcc> grouped = new LinkedHashMap<>();
    for (SaleLines.Move move : sales) {
      if (move.productId() == null || move.productId().isBlank()) {
        continue;
      }
      SellerAcc acc = grouped.computeIfAbsent(move.productId(), id -> new SellerAcc(move.name()));
      acc.qty += move.qty();
      acc.amount = ReportMoney.money(acc.amount.add(move.inclusive()));
      if (acc.name.isBlank() && move.name() != null && !move.name().isBlank()) {
        acc.name = move.name();
      }
    }
    List<SellerAcc> rows = new ArrayList<>();
    for (SellerAcc acc : grouped.values()) {
      if (acc.amount.signum() > 0) {
        rows.add(acc);
      }
    }
    rows.sort(
        Comparator.comparing((SellerAcc acc) -> acc.amount)
            .reversed()
            .thenComparing(acc -> acc.name));
    List<Seller> sellers = new ArrayList<>();
    for (SellerAcc acc : rows) {
      if (sellers.size() == 5) {
        break;
      }
      String name = acc.name.isBlank() ? "\u2014" : acc.name;
      sellers.add(new Seller(name, acc.qty, money(acc.amount)));
    }
    return sellers;
  }

  private static List<SaleLines.Move> between(
      List<SaleLines.Move> moves, LocalDate from, LocalDate to) {
    List<SaleLines.Move> matched = new ArrayList<>();
    for (SaleLines.Move move : moves) {
      if (inside(move.day(), from, to)) {
        matched.add(move);
      }
    }
    return matched;
  }

  private static List<PurchaseLines.Move> betweenPurchases(
      List<PurchaseLines.Move> moves, LocalDate from, LocalDate to) {
    List<PurchaseLines.Move> matched = new ArrayList<>();
    for (PurchaseLines.Move move : moves) {
      if (inside(move.day(), from, to)) {
        matched.add(move);
      }
    }
    return matched;
  }

  private static List<SaleLines.Move> tender(List<SaleLines.Move> moves, boolean udhaar) {
    List<SaleLines.Move> matched = new ArrayList<>();
    for (SaleLines.Move move : moves) {
      if (udhaar == ReportMoney.UDHAAR.equals(move.tender())) {
        matched.add(move);
      }
    }
    return matched;
  }

  private static BigDecimal inclusive(List<SaleLines.Move> moves) {
    BigDecimal total = ReportMoney.ZERO;
    for (SaleLines.Move move : moves) {
      total = ReportMoney.money(total.add(move.inclusive()));
    }
    return total;
  }

  private static BigDecimal purchaseTotal(List<PurchaseLines.Move> moves) {
    BigDecimal total = ReportMoney.ZERO;
    for (PurchaseLines.Move move : moves) {
      total = ReportMoney.money(total.add(PurchaseLines.of(move).total()));
    }
    return total;
  }

  private static BigDecimal returned(ReportBooks books, LocalDate from, LocalDate to) {
    BigDecimal total = ReportMoney.ZERO;
    for (SaleReturn row : books.saleReturns()) {
      if (inside(row.on(), from, to)) {
        total = ReportMoney.money(total.add(row.amount()));
      }
    }
    return total;
  }

  private static int billCount(ReportBooks books, LocalDate from, LocalDate to, Boolean udhaar) {
    int count = 0;
    for (Bill bill : books.bills()) {
      if (!inside(bill.soldOn(), from, to)) {
        continue;
      }
      boolean credit = ReportMoney.UDHAAR.equals(bill.tender());
      if (udhaar == null || udhaar == credit) {
        count++;
      }
    }
    return count;
  }

  private static String money(BigDecimal amount) {
    return ReportMoney.text(amount);
  }

  private static boolean inside(LocalDate day, LocalDate from, LocalDate to) {
    return day != null && !day.isBefore(from) && !day.isAfter(to);
  }

  private static final class SellerAcc {
    private String name;
    private int qty;
    private BigDecimal amount = ReportMoney.ZERO;

    private SellerAcc(String name) {
      this.name = name == null ? "" : name;
    }
  }
}
