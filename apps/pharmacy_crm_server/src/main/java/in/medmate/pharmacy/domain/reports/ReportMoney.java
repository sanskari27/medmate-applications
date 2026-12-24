package in.medmate.pharmacy.domain.reports;

import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ReportMoney {

  public static final String READ = "reports:read";
  public static final String EXPORT = "reports:export";
  public static final String CANNOT_READ = "Reports cannot be read";
  public static final String CANNOT_EXPORT = "Reports cannot be exported";
  public static final String MISSING = "This report is not available.";
  public static final String RANGE = "The date range is not valid.";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String DISCLAIMER =
      "These figures are a management worksheet, not a filed return.";
  public static final String UDHAAR = "udhaar";

  public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
  private static final DateTimeFormatter SHORT_DAY =
      DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH);
  private static final Map<String, Meta> CATALOG = catalog();

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Window(LocalDate from, LocalDate to) {}

  public record Meta(String id, String name, String description, boolean snapshot) {}

  public record Split(
      BigDecimal taxable,
      BigDecimal cgst,
      BigDecimal sgst,
      BigDecimal igst,
      BigDecimal tax,
      BigDecimal total) {}

  public record Charge(
      String tender,
      String phone,
      String name,
      String number,
      LocalDate soldOn,
      BigDecimal payable,
      BigDecimal returned,
      String channel,
      UUID hospitalId) {}

  public record Open(
      String phone,
      String name,
      String number,
      BigDecimal outstanding,
      int ageDays,
      String bucket) {}

  ReportMoney() {}

  public static Meta meta(String id) {
    return CATALOG.get(id);
  }

  public static boolean expenses(String id) {
    return "expense-category".equals(id) || "expense-transaction".equals(id);
  }

  public static Window window(String from, String to, LocalDate today) {
    String start = from == null ? "" : from.trim();
    String end = to == null ? "" : to.trim();
    if (start.isEmpty() && end.isEmpty()) {
      YearMonth month = YearMonth.from(today);
      return new Window(month.atDay(1), month.atEndOfMonth());
    }
    if (start.isEmpty() || end.isEmpty()) {
      throw new Invalid(RANGE);
    }
    LocalDate first;
    LocalDate last;
    try {
      first = LocalDate.parse(start);
      last = LocalDate.parse(end);
    } catch (DateTimeParseException exception) {
      throw new Invalid(RANGE);
    }
    if (first.isAfter(last)) {
      throw new Invalid(RANGE);
    }
    return new Window(first, last);
  }

  public static String label(LocalDate from, LocalDate to) {
    if (from.equals(to)) {
      return DAY.format(from);
    }
    return DAY.format(from) + " – " + DAY.format(to);
  }

  public static String day(LocalDate date) {
    return DAY.format(date);
  }

  public static String shortDay(LocalDate date) {
    return SHORT_DAY.format(date);
  }

  public static int bankSlot(String mode) {
    return switch (mode == null ? "" : mode) {
      case "cash" -> 0;
      case "upi" -> 1;
      case "card" -> 2;
      default -> -1;
    };
  }

  public static BigDecimal money(BigDecimal value) {
    if (value == null) {
      return ZERO;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  public static String text(BigDecimal value) {
    return money(value).toPlainString();
  }

  public static Split sale(BigDecimal inclusive, int gst) {
    return sale(inclusive, gst, false);
  }

  public static Split sale(BigDecimal inclusive, int gst, boolean interstate) {
    BigDecimal amount = money(inclusive);
    if (gst <= 0) {
      return new Split(amount, ZERO, ZERO, ZERO, ZERO, amount);
    }
    BigDecimal taxable =
        money(
            amount.divide(
                BigDecimal.ONE.add(BigDecimal.valueOf(gst).movePointLeft(2)),
                2,
                RoundingMode.HALF_UP));
    return finish(taxable, money(amount.subtract(taxable)), amount, interstate);
  }

  // freeQty is stock given away. Purchase GST is charged on paidQty only.
  @SuppressWarnings("unused")
  public static Split purchase(
      BigDecimal rate, int paidQty, int freeQty, int gst, BigDecimal discount, boolean interstate) {
    BigDecimal taxable = StockRules.charged(money(rate), paidQty, discount);
    if (gst <= 0) {
      return new Split(taxable, ZERO, ZERO, ZERO, ZERO, taxable);
    }
    BigDecimal tax =
        money(taxable.multiply(BigDecimal.valueOf(gst)).divide(HUNDRED, 2, RoundingMode.HALF_UP));
    return finish(taxable, tax, money(taxable.add(tax)), interstate);
  }

  public static BigDecimal cogs(BigDecimal frozenRate, int qty) {
    return cogs(frozenRate, qty, 0, null);
  }

  public static BigDecimal cogs(
      BigDecimal frozenRate, int qty, int looseQty, Integer unitsPerPack) {
    if (frozenRate == null || (qty == 0 && looseQty == 0)) {
      return ZERO;
    }
    BigDecimal packs = money(frozenRate.multiply(BigDecimal.valueOf(qty)));
    if (looseQty == 0 || unitsPerPack == null || unitsPerPack <= 0) {
      return packs;
    }
    BigDecimal tablets =
        money(
            frozenRate
                .multiply(BigDecimal.valueOf(looseQty))
                .divide(BigDecimal.valueOf(unitsPerPack), 2, RoundingMode.HALF_UP));
    return money(packs.add(tablets));
  }

  public static BigDecimal kept(BigDecimal inclusive, int qty, int returnedQty) {
    return kept(inclusive, qty, returnedQty, 0, 0);
  }

  public static BigDecimal kept(
      BigDecimal inclusive, int qty, int returnedQty, int looseQty, int returnedLooseQty) {
    BigDecimal amount = money(inclusive);
    int sold = qty + looseQty;
    int back = returnedQty + returnedLooseQty;
    if (sold <= 0 || back >= sold) {
      return ZERO;
    }
    if (back <= 0) {
      return amount;
    }
    if (looseQty == 0 && returnedLooseQty == 0) {
      return money(amount.subtract(BillRules.refund(amount, qty, 0, returnedQty)));
    }
    return money(
        amount
            .multiply(BigDecimal.valueOf(sold - back))
            .divide(BigDecimal.valueOf(sold), 2, RoundingMode.HALF_UP));
  }

  public static BigDecimal stockValue(
      int paidQty, BigDecimal rate, int looseQty, boolean loosePaid, Integer unitsPerPack) {
    BigDecimal cost = StockRules.shelfCost(paidQty, money(rate));
    if (looseQty > 0 && loosePaid && unitsPerPack != null && unitsPerPack > 0 && rate != null) {
      cost =
          cost.add(
              money(rate)
                  .multiply(BigDecimal.valueOf(looseQty))
                  .divide(BigDecimal.valueOf(unitsPerPack), 2, RoundingMode.HALF_UP));
    }
    return money(cost);
  }

  public static boolean low(long units, int reorderLevel) {
    return StockRules.low(units, reorderLevel);
  }

  public static boolean out(long units) {
    return StockRules.out(units);
  }

  public static int age(LocalDate soldOn, LocalDate today) {
    long days = ChronoUnit.DAYS.between(soldOn, today);
    if (days < 0) {
      return 0;
    }
    return (int) days;
  }

  public static String bucket(int ageDays) {
    if (ageDays <= 30) {
      return "0–30";
    }
    if (ageDays <= 60) {
      return "31–60";
    }
    if (ageDays <= 90) {
      return "61–90";
    }
    return "90+";
  }

  public static boolean credit(String tender) {
    return UDHAAR.equals(tender) || BillRules.HOSPITAL.equals(tender);
  }

  public static BigDecimal collected(BigDecimal payable, BigDecimal paid, BigDecimal inclusive) {
    if (payable == null || payable.signum() == 0 || inclusive == null) {
      return ZERO;
    }
    BigDecimal take = paid == null ? payable : paid;
    if (take.signum() <= 0) {
      return ZERO;
    }
    if (take.compareTo(payable) >= 0) {
      return money(inclusive);
    }
    return money(inclusive.multiply(take).divide(payable, 2, RoundingMode.HALF_UP));
  }

  public static List<Open> udhaar(
      List<Charge> charges, Map<String, BigDecimal> repaid, LocalDate today) {
    return udhaar(charges, repaid, Map.of(), today);
  }

  public static List<Open> udhaar(
      List<Charge> charges,
      Map<String, BigDecimal> repaid,
      Map<UUID, BigDecimal> hospitalPaid,
      LocalDate today) {
    Map<String, List<Charge>> byPhone = new LinkedHashMap<>();
    Map<UUID, List<Charge>> byHospital = new LinkedHashMap<>();
    List<Charge> hospitalWithoutId = new ArrayList<>();
    for (Charge charge : charges) {
      if (!credit(charge.tender())) {
        continue;
      }
      if (BillRules.HOSPITAL.equals(charge.channel())) {
        if (charge.hospitalId() == null) {
          hospitalWithoutId.add(charge);
        } else {
          byHospital.computeIfAbsent(charge.hospitalId(), ignored -> new ArrayList<>()).add(charge);
        }
      } else {
        byPhone.computeIfAbsent(charge.phone(), ignored -> new ArrayList<>()).add(charge);
      }
    }
    List<Open> open = new ArrayList<>();
    for (List<Charge> bills : byPhone.values()) {
      settle(bills, repaid.getOrDefault(bills.get(0).phone(), ZERO), open, today);
    }
    for (Map.Entry<UUID, List<Charge>> entry : byHospital.entrySet()) {
      settle(entry.getValue(), hospitalPaid.getOrDefault(entry.getKey(), ZERO), open, today);
    }
    for (Charge bill : hospitalWithoutId) {
      settle(List.of(bill), ZERO, open, today);
    }
    return List.copyOf(open);
  }

  private static void settle(
      List<Charge> bills, BigDecimal pool, List<Open> open, LocalDate today) {
    List<Charge> ordered = new ArrayList<>(bills);
    ordered.sort(Comparator.comparing(Charge::soldOn).thenComparing(Charge::number));
    BigDecimal leftPool = money(pool);
    for (Charge bill : ordered) {
      BigDecimal net = money(money(bill.payable()).subtract(money(bill.returned()))).max(ZERO);
      BigDecimal left = money(net.subtract(leftPool)).max(ZERO);
      leftPool = money(leftPool.subtract(net)).max(ZERO);
      if (left.signum() > 0) {
        int days = age(bill.soldOn(), today);
        open.add(new Open(bill.phone(), bill.name(), bill.number(), left, days, bucket(days)));
      }
    }
  }

  public static String dash(String value) {
    if (value == null || value.isBlank()) {
      return "—";
    }
    return value;
  }

  public static String mode(String mode) {
    String value = mode == null ? "" : mode;
    return switch (value) {
      case "cash" -> "Cash";
      case "upi" -> "UPI";
      case "card" -> "Card";
      case "cod" -> "Cash on Delivery";
      case "bank_transfer" -> "Bank transfer";
      case "udhaar" -> "Udhaar";
      case "return" -> "Return";
      default -> value.isBlank() ? "Recorded" : value;
    };
  }

  public static String csv(String value) {
    return Csv.cell(value);
  }

  private static Split finish(
      BigDecimal taxable, BigDecimal tax, BigDecimal total, boolean interstate) {
    return split(taxable, tax, interstate ? tax : ZERO, total);
  }

  /** The tax that is not IGST is half CGST and half SGST. */
  public static Split split(BigDecimal taxable, BigDecimal tax, BigDecimal igst, BigDecimal total) {
    BigDecimal local = money(tax.subtract(igst));
    BigDecimal cgst = money(local.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP));
    return new Split(taxable, cgst, money(local.subtract(cgst)), igst, tax, total);
  }

  private static Map<String, Meta> catalog() {
    Map<String, Meta> rows = new LinkedHashMap<>();
    add(rows, "gstr1", "GSTR-1 (sales)", "Outward supplies by HSN, slab-wise", false);
    add(rows, "gstr2", "GSTR-2 (purchase)", "Inward supplies, slab-wise", false);
    add(rows, "gstr3b", "GSTR-3B", "Output vs input — net GST", false);
    add(
        rows,
        "sales-register",
        "Sales register",
        "Invoice-wise outward supplies for the CA",
        false);
    add(
        rows,
        "purchase-register",
        "Purchase register",
        "Invoice-wise inward supplies with supplier GSTIN",
        false);
    add(rows, "credit-notes", "Credit notes", "Sale returns with original invoice", false);
    add(rows, "debit-notes", "Debit notes", "Purchase returns with original GRN", false);
    add(rows, "pnl", "Profit and loss report", "Income, COGS & gross profit", false);
    add(rows, "sales-summary", "Sales summary", "Cash, UPI, card, credit, and online sales", false);
    add(rows, "audit-trail", "Audit trail", "Every document, time-stamped", false);
    add(rows, "bill-wise-profit", "Bill wise profit", "Profit & margin per invoice", false);
    add(rows, "cash-bank", "Cash and bank report (all payments)", "Collections by mode", false);
    add(rows, "daybook", "Daybook", "Net sales vs purchases per day", false);
    add(rows, "expense-category", "Expense category report", "Expenses grouped by head", false);
    add(rows, "expense-transaction", "Expense transaction report", "Every expense entry", false);
    add(rows, "purchase-summary", "Purchase summary", "GRN-wise inward purchases", false);
    add(rows, "item-by-party", "Item report by party", "Who bought each item", false);
    add(rows, "party-by-item", "Party report by item", "What each party bought", false);
    add(
        rows,
        "item-sales-purchase",
        "Item sales and purchase summary",
        "Sold vs purchased per item",
        false);
    add(rows, "low-stock", "Low stock summary", "Items at/under reorder level", true);
    add(rows, "rate-list", "Rate list", "MRP & sale price per item", true);
    add(rows, "stock-detail", "Stock detail report", "Batch-wise stock & expiry", true);
    add(rows, "stock-summary", "Stock summary", "Stock & value per item", true);
    add(rows, "receivable-ageing", "Receivable ageing report", "Outstanding by age bucket", true);
    add(rows, "party-ledger", "Party statement (ledger)", "Billed, paid & outstanding", false);
    add(rows, "party-outstanding", "Party wise outstanding", "Dues per party", true);
    add(
        rows,
        "payable-outstanding",
        "Supplier outstanding",
        "Amount owed to each distributor",
        true);
    add(
        rows,
        "sales-category-wise",
        "Sales summary - category wise",
        "Sales grouped by category",
        false);
    add(
        rows,
        "cash-book",
        "Cash book",
        "Collections, refunds, expenses, and supplier payments",
        false);
    add(rows, "gst-liability", "GST liability worksheet", "Output GST, ITC, notes, and net", false);
    add(rows, "gstr1-pack", "GSTR-1 pack", "HSN, B2CS, and credit notes", false);
    add(rows, "expiry", "Expiry stock", "Batch qty, cost, and days to expiry", true);
    add(rows, "stock-ledger", "Stock ledger", "Inventory movements by document", false);
    add(rows, "dead-stock", "Dead and slow stock", "On-hand with no sale in 90 or 180 days", true);
    add(rows, "supplier-ageing", "Supplier ageing", "GRN outstanding by age bucket", true);
    add(rows, "credit-sales", "Credit sales register", "Unpaid and partial bills", true);
    add(rows, "till", "Till collections", "Sale paid by day and tender", false);
    add(
        rows,
        "trading-pnl",
        "Trading P&L",
        "Opening stock, purchases, closing stock, and profit",
        false);
    add(
        rows,
        "discount-analysis",
        "Discount analysis",
        "Line discounts, offers, and bill extra discount",
        false);
    add(rows, "hospital-split", "Hospital vs retail", "Sales, profit, and dues by channel", false);
    add(rows, "purchase-hsn", "Purchase HSN summary", "Inward supplies by HSN", false);
    add(rows, "hourly-sales", "Hourly sales", "Bills by hour of sale", false);
    add(rows, "doctor-sales", "Doctor and Rx sales", "Sales grouped by prescribed by", false);
    add(
        rows,
        "prescription-register",
        "Prescription register",
        "Each prescription medicine sold, with patient, doctor and batch",
        false);
    return Map.copyOf(rows);
  }

  private static void add(
      Map<String, Meta> rows, String id, String name, String description, boolean snapshot) {
    rows.put(id, new Meta(id, name, description, snapshot));
  }
}
