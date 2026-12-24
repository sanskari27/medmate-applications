package in.medmate.pharmacy.application.dashboard;

import in.medmate.pharmacy.application.reports.PurchaseLines;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Expense;
import in.medmate.pharmacy.application.reports.ReportBooks.HospitalReceipt;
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
import java.time.temporal.ChronoUnit;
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

  /** Cost and profit are for people who may read the reports. */
  static Snapshot withoutProfit(Snapshot all) {
    Today day = all.today();
    RangeWindow window = all.window();
    return new Snapshot(
        all.worksheet(),
        all.disclaimer(),
        all.range(),
        all.from(),
        all.to(),
        new Today(
            withoutCost(day.sales()),
            day.purchases(),
            day.expenses(),
            day.netSales(),
            day.counterSales(),
            day.onlineSales(),
            day.cash(),
            day.udhaar(),
            day.averageBill(),
            day.returns()),
        new RangeWindow(
            withoutCost(window.sales()),
            window.purchases(),
            window.expenses(),
            window.returns(),
            null,
            window.collected(),
            window.expenseLines(),
            window.buckets()),
        all.month(),
        all.dues(),
        all.stock(),
        all.recent(),
        all.topSellers());
  }

  private static Sales withoutCost(Sales sales) {
    return new Sales(
        sales.taxable(),
        sales.cgst(),
        sales.sgst(),
        sales.igst(),
        sales.tax(),
        sales.inclusive(),
        null,
        sales.qty());
  }

  public record Today(
      Sales sales,
      Purchases purchases,
      String expenses,
      String netSales,
      String counterSales,
      String onlineSales,
      String cash,
      String udhaar,
      String averageBill,
      String returns) {}

  public record RangeWindow(
      Sales sales,
      Purchases purchases,
      String expenses,
      String returns,
      Profit profit,
      Collected collected,
      List<ExpenseLine> expenseLines,
      List<Bucket> buckets) {}

  public record Profit(String gross, String net, String margin) {}

  public record Collected(String cash, String upi, String card, String other, String udhaar) {}

  public record ExpenseLine(String category, String amount) {}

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
      String igst,
      String tax,
      String inclusive,
      String cogs,
      int qty) {}

  public record Purchases(
      String taxable, String cgst, String sgst, String igst, String tax, String total, int qty) {}

  public record Dues(String patients, String hospitals, long distributors) {}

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
        windowView(books, sales, purchases, window),
        new Month(
            money(inclusive(between(sales, month.atDay(1), month.atEndOfMonth()))),
            money(purchaseTotal(betweenPurchases(purchases, month.atDay(1), month.atEndOfMonth()))),
            expenses(books, month.atDay(1), month.atEndOfMonth())),
        new Dues(
            ReportMoney.text(ReportWorksheets.patientOutstanding(books, today)),
            ReportMoney.text(ReportWorksheets.hospitalOutstanding(books, today)),
            distributorRupees),
        stock(books, month),
        recent(books, window.from(), window.to()),
        sellers(between(sales, window.from(), window.to())));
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
        money(channelSales(moves, false)),
        money(channelSales(moves, true)),
        money(tender(moves, false)),
        money(tender(moves, true)),
        money(average),
        money(returned(books, day, day)));
  }

  private static BigDecimal channelSales(List<SaleLines.Move> moves, boolean online) {
    BigDecimal total = ReportMoney.ZERO;
    for (SaleLines.Move move : moves) {
      if (online == onlineChannel(move.channel())) {
        total = ReportMoney.money(total.add(move.inclusive()));
      }
    }
    return total;
  }

  private static boolean onlineChannel(String channel) {
    return "online".equalsIgnoreCase(channel);
  }

  private static Sales sold(SaleLines.Totals totals) {
    return new Sales(
        ReportMoney.text(totals.taxable()),
        ReportMoney.text(totals.cgst()),
        ReportMoney.text(totals.sgst()),
        ReportMoney.text(totals.igst()),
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
        ReportMoney.text(totals.igst()),
        ReportMoney.text(totals.tax()),
        ReportMoney.text(totals.total()),
        totals.qty());
  }

  private static RangeWindow windowView(
      ReportBooks books,
      List<SaleLines.Move> sales,
      List<PurchaseLines.Move> purchases,
      Window window) {
    Sales windowSales = sold(SaleLines.sum(between(sales, window.from(), window.to())));
    String spent = expenses(books, window.from(), window.to());
    return new RangeWindow(
        windowSales,
        bought(PurchaseLines.sum(betweenPurchases(purchases, window.from(), window.to()))),
        spent,
        money(returned(books, window.from(), window.to())),
        profit(windowSales, spent),
        collected(books, sales, window.from(), window.to()),
        expenseLines(books, window.from(), window.to()),
        buckets(books, sales, purchases, window));
  }

  private static Profit profit(Sales sales, String expenses) {
    BigDecimal taxable = new BigDecimal(sales.taxable());
    BigDecimal gross = ReportMoney.money(taxable.subtract(new BigDecimal(sales.cogs())));
    BigDecimal net = ReportMoney.money(gross.subtract(new BigDecimal(expenses)));
    BigDecimal margin = ReportMoney.ZERO;
    if (taxable.signum() > 0) {
      margin = gross.multiply(new BigDecimal("100")).divide(taxable, 2, RoundingMode.HALF_UP);
    }
    return new Profit(money(gross), money(net), money(margin));
  }

  private static Collected collected(
      ReportBooks books, List<SaleLines.Move> sales, LocalDate from, LocalDate to) {
    BigDecimal[] pots = {
      ReportMoney.ZERO, ReportMoney.ZERO, ReportMoney.ZERO, ReportMoney.ZERO, ReportMoney.ZERO
    };
    for (SaleLines.Move move : sales) {
      if (!inside(move.day(), from, to)) {
        continue;
      }
      BigDecimal take = move.collected();
      if (!ReportMoney.credit(move.tender())) {
        addLane(pots, move.tender(), take);
      }
      pots[4] = ReportMoney.money(pots[4].add(move.inclusive().subtract(take)));
    }
    for (ReportBooks.Repayment repayment : books.repayments()) {
      addPot(pots, repayment.mode(), repayment.amount(), repayment.on(), from, to);
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      addPot(pots, receipt.mode(), receipt.amount(), receipt.on(), from, to);
    }
    return new Collected(
        money(pots[0]), money(pots[1]), money(pots[2]), money(pots[3]), money(pots[4]));
  }

  private static void addPot(
      BigDecimal[] pots,
      String mode,
      BigDecimal amount,
      LocalDate day,
      LocalDate from,
      LocalDate to) {
    if (!inside(day, from, to)) {
      return;
    }
    addLane(pots, mode, amount);
  }

  private static void addLane(BigDecimal[] pots, String mode, BigDecimal amount) {
    int lane =
        switch (mode == null ? "" : mode.trim().toLowerCase(Locale.ENGLISH)) {
          case "cash" -> 0;
          case "upi" -> 1;
          case "card" -> 2;
          default -> 3;
        };
    pots[lane] = ReportMoney.money(pots[lane].add(amount));
  }

  private static List<ExpenseLine> expenseLines(ReportBooks books, LocalDate from, LocalDate to) {
    Map<String, BigDecimal> grouped = new LinkedHashMap<>();
    for (Expense expense : books.expenses()) {
      if (!inside(expense.spentOn(), from, to)) {
        continue;
      }
      String category = expense.category() == null ? "" : expense.category().trim();
      if (category.isEmpty()) {
        category = "Other";
      }
      grouped.merge(
          category,
          ReportMoney.money(expense.amount()),
          (left, right) -> ReportMoney.money(left.add(right)));
    }
    List<Map.Entry<String, BigDecimal>> rows = new ArrayList<>(grouped.entrySet());
    rows.sort(
        Comparator.comparing((Map.Entry<String, BigDecimal> row) -> row.getValue())
            .reversed()
            .thenComparing(Map.Entry::getKey));
    List<ExpenseLine> lines = new ArrayList<>();
    if (rows.size() <= 6) {
      for (Map.Entry<String, BigDecimal> row : rows) {
        lines.add(new ExpenseLine(row.getKey(), money(row.getValue())));
      }
      return lines;
    }
    // shortcut: a category already named Other can appear twice, fold the tail only past six
    // categories
    BigDecimal rest = ReportMoney.ZERO;
    for (int index = 0; index < rows.size(); index++) {
      if (index < 5) {
        lines.add(new ExpenseLine(rows.get(index).getKey(), money(rows.get(index).getValue())));
      } else {
        rest = ReportMoney.money(rest.add(rows.get(index).getValue()));
      }
    }
    lines.add(new ExpenseLine("Other", money(rest)));
    return lines;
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

  public static Stock stock(ReportBooks books, YearMonth month) {
    int low = 0;
    int out = 0;
    int expiring = 0;
    int expired = 0;
    for (Product product : books.products()) {
      long units = 0;
      for (Batch batch : product.batches()) {
        units += batch.units();
        if (StockRules.expiring(batch.units(), batch.expiry(), month)) {
          expiring++;
        }
        if (StockRules.expired(batch.units(), batch.expiry(), month)) {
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
    long days = ChronoUnit.DAYS.between(window.from(), window.to()) + 1;
    if ("12m".equals(window.range()) || days > 62) {
      YearMonth cursor = YearMonth.from(window.from());
      YearMonth end = YearMonth.from(window.to());
      while (!cursor.isAfter(end)) {
        LocalDate start = cursor.atDay(1);
        LocalDate stop = cursor.atEndOfMonth();
        if (start.isBefore(window.from())) {
          start = window.from();
        }
        if (stop.isAfter(window.to())) {
          stop = window.to();
        }
        rows.add(bucket(books, sales, purchases, start, stop, MONTH_LABEL.format(cursor)));
        cursor = cursor.plusMonths(1);
      }
      return rows;
    }
    DateTimeFormatter labels = "30d".equals(window.range()) || days > 7 ? DAY_LABEL : WEEKDAY;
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
        money(tender(moves, false)),
        money(tender(moves, true)),
        billCount(books, from, to, false),
        billCount(books, from, to, true),
        money(inclusive(moves)),
        money(purchaseTotal(betweenPurchases(purchases, from, to))));
  }

  private static List<RecentBill> recent(ReportBooks books, LocalDate from, LocalDate to) {
    List<Bill> bills = new ArrayList<>();
    for (Bill bill : books.bills()) {
      if (inside(bill.soldOn(), from, to)) {
        bills.add(bill);
      }
    }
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

  private static BigDecimal tender(List<SaleLines.Move> moves, boolean udhaar) {
    BigDecimal total = ReportMoney.ZERO;
    for (SaleLines.Move move : moves) {
      BigDecimal part = udhaar ? move.inclusive().subtract(move.collected()) : move.collected();
      total = ReportMoney.money(total.add(part));
    }
    return total;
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
      boolean credit =
          ReportMoney.credit(bill.tender()) || bill.paid().compareTo(bill.payable()) < 0;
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
