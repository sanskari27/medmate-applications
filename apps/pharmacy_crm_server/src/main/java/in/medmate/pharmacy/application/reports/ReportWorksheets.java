package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.PurchaseLines.Move;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Expense;
import in.medmate.pharmacy.application.reports.ReportBooks.HospitalReceipt;
import in.medmate.pharmacy.application.reports.ReportBooks.Line;
import in.medmate.pharmacy.application.reports.ReportBooks.Payment;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportBooks.Purchase;
import in.medmate.pharmacy.application.reports.ReportBooks.Repayment;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import in.medmate.pharmacy.application.reports.ReportSheet.Column;
import in.medmate.pharmacy.application.reports.SaleLines.Totals;
import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.offers.OfferWinner;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.reports.ReportMoney.Charge;
import in.medmate.pharmacy.domain.reports.ReportMoney.Open;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

public final class ReportWorksheets {

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

  public record View(
      List<Column> columns,
      List<Map<String, Object>> rows,
      Map<String, Object> totals,
      String note,
      List<ReportSheet.Kpi> kpis) {}

  ReportWorksheets() {}

  public static View build(
      String id, ReportBooks books, LocalDate from, LocalDate to, LocalDate today, ZoneId zone) {
    return switch (id) {
      case "gstr1" -> gstr1(books, from, to);
      case "gstr2" -> gstr2(books, from, to);
      case "gstr3b" -> gstr3b(books, from, to);
      case "sales-register" -> salesRegister(books, from, to);
      case "purchase-register" -> purchaseRegister(books, from, to);
      case "credit-notes" -> creditNotes(books, from, to);
      case "debit-notes" -> debitNotes(books, from, to);
      case "payable-outstanding" -> payableOutstanding(books);
      case "pnl" -> pnl(books, from, to);
      case "sales-summary" -> salesSummary(books, from, to);
      case "audit-trail" -> audit(books, from, to, zone);
      case "bill-wise-profit" -> billProfit(books, from, to);
      case "cash-bank" -> cashBank(books, from, to);
      case "daybook" -> daybook(books, from, to);
      case "expense-category" -> expenseCategory(books, from, to);
      case "expense-transaction" -> expenseTransaction(books, from, to);
      case "purchase-summary" -> purchaseSummary(books, from, to);
      case "item-by-party" -> itemParty(books, from, to, false);
      case "party-by-item" -> itemParty(books, from, to, true);
      case "item-sales-purchase" -> itemFlow(books, from, to);
      case "low-stock" -> lowStock(books);
      case "rate-list" -> rateList(books);
      case "stock-detail" -> stockDetail(books, today);
      case "stock-summary" -> stockSummary(books, today);
      case "receivable-ageing" -> ageing(books, today);
      case "party-ledger" -> partyLedger(books, from, to, today);
      case "party-outstanding" -> partyOutstanding(books, today);
      case "sales-category-wise" -> salesCategory(books, from, to);
      default -> {
        View extra = ReportMore.build(id, books, from, to, today, zone);
        if (extra == null) {
          throw new IllegalStateException(id);
        }
        yield extra;
      }
    };
  }

  static final String WORKING_PAPER = "Working paper, not for filing. ";

  private static View gstr1(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns = hsnColumns();
    Map<String, List<SaleLines.Move>> groups = new TreeMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      groups
          .computeIfAbsent(
              hsn(books, move.productId()) + "\n" + move.gst(), ignored -> new ArrayList<>())
          .add(move);
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    List<SaleLines.Move> all = new ArrayList<>();
    for (Map.Entry<String, List<SaleLines.Move>> entry : groups.entrySet()) {
      Totals totals = SaleLines.sum(entry.getValue());
      if (totals.qty() == 0 && totals.inclusive().signum() == 0) {
        continue;
      }
      int split = entry.getKey().indexOf('\n');
      rows.add(
          cells(
              columns,
              entry.getKey().substring(0, split),
              entry.getKey().substring(split + 1) + "%",
              totals.qty(),
              ReportMoney.text(totals.taxable()),
              ReportMoney.text(totals.cgst()),
              ReportMoney.text(totals.sgst()),
              ReportMoney.text(totals.igst()),
              ReportMoney.text(totals.tax()),
              ReportMoney.text(totals.inclusive())));
      all.addAll(entry.getValue());
    }
    Totals total = SaleLines.sum(all);
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : hsnTotal(columns, total),
        rows.isEmpty()
            ? "No outward supplies in this period."
            : WORKING_PAPER
                + "HSN summary for GSTR-1 Table 12. Use Sales register for invoice-wise working papers. Pharmacy counter sales are treated as B2C.",
        kpis(
            kpi("Taxable", total.taxable()),
            kpi("CGST", total.cgst()),
            kpi("SGST", total.sgst()),
            kpi("IGST", total.igst()),
            kpi("Invoice value", total.inclusive())));
  }

  private static View gstr2(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns = gstColumns();
    Map<Integer, List<Move>> groups = new TreeMap<>();
    for (Move move : PurchaseLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        groups.computeIfAbsent(move.gst(), ignored -> new ArrayList<>()).add(move);
      }
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    List<Move> all = new ArrayList<>();
    for (Map.Entry<Integer, List<Move>> entry : groups.entrySet()) {
      PurchaseLines.Totals totals = PurchaseLines.sum(entry.getValue());
      if (totals.qty() == 0) {
        continue;
      }
      rows.add(slab(columns, entry.getKey() + "%", totals));
      all.addAll(entry.getValue());
    }
    PurchaseLines.Totals total = PurchaseLines.sum(all);
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : slab(columns, "TOTAL", total),
        rows.isEmpty()
            ? "No inward supplies in this period."
            : "Slab summary of inward supplies. Use Purchase register to match supplier GSTIN and invoice numbers.",
        kpis(
            kpi("Taxable", total.taxable()),
            kpi("CGST", total.cgst()),
            kpi("SGST", total.sgst()),
            kpi("IGST", total.igst()),
            kpi("Invoice value", total.total())));
  }

  private static View gstr3b(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("description", "Description", false, false),
            column("taxable", "Taxable value", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false));
    Totals outward = SaleLines.sum(between(books, from, to));
    PurchaseLines.Totals inward = PurchaseLines.sum(purchased(books, from, to));
    BigDecimal expenseTax = ReportMoney.ZERO;
    BigDecimal expenseTaxable = ReportMoney.ZERO;
    for (Expense expense : books.expenses()) {
      if (!inRange(expense.spentOn(), from, to) || expense.gst() <= 0) {
        continue;
      }
      ReportMoney.Split split = ReportMoney.sale(expense.amount(), expense.gst());
      expenseTax = ReportMoney.money(expenseTax.add(split.tax()));
      expenseTaxable = ReportMoney.money(expenseTaxable.add(split.taxable()));
    }
    BigDecimal net = ReportMoney.money(outward.tax().subtract(inward.tax()));
    String label = net.signum() >= 0 ? "Net GST payable" : "Net GST credit";
    return view(
        columns,
        List.of(
            cells(
                columns,
                "3.1 Outward taxable supplies",
                ReportMoney.text(outward.taxable()),
                ReportMoney.text(outward.cgst()),
                ReportMoney.text(outward.sgst()),
                ReportMoney.text(outward.igst()),
                ReportMoney.text(outward.tax())),
            cells(
                columns,
                "4. Eligible ITC (inward)",
                ReportMoney.text(inward.taxable()),
                ReportMoney.text(inward.cgst()),
                ReportMoney.text(inward.sgst()),
                ReportMoney.text(inward.igst()),
                ReportMoney.text(inward.tax())),
            cells(
                columns,
                "Expense GST (review eligibility)",
                ReportMoney.text(expenseTaxable),
                ReportMoney.text(
                    ReportMoney.money(
                        expenseTax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP))),
                ReportMoney.text(
                    expenseTax.subtract(
                        ReportMoney.money(
                            expenseTax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP)))),
                ReportMoney.text(ReportMoney.ZERO),
                ReportMoney.text(expenseTax))),
        cells(columns, label, "", "", "", "", ReportMoney.text(net.abs())),
        "Net GST uses outward tax minus purchase ITC. Expense GST is listed for the CA and is not auto-claimed.",
        kpis(
            kpi("Output tax", outward.tax()),
            kpi("Purchase ITC", inward.tax()),
            kpi(label, net.abs())));
  }

  private static View pnl(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns = statement();
    Totals sales = SaleLines.sum(between(books, from, to));
    BigDecimal expenses = ReportMoney.ZERO;
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to)) {
        expenses = ReportMoney.money(expenses.add(expense.amount()));
      }
    }
    BigDecimal returns = ReportMoney.ZERO;
    for (SaleReturn returned : books.saleReturns()) {
      if (inRange(returned.on(), from, to)) {
        returns = ReportMoney.money(returns.add(returned.amount()));
      }
    }
    BigDecimal grossSales = ReportMoney.ZERO;
    BigDecimal fees = ReportMoney.ZERO;
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)) {
        grossSales = ReportMoney.money(grossSales.add(bill.payable()));
        fees = ReportMoney.money(fees.add(bill.fee()));
      }
    }
    BigDecimal gross = ReportMoney.money(sales.taxable().subtract(sales.cogs()));
    BigDecimal net = ReportMoney.money(gross.subtract(expenses));
    return view(
        columns,
        List.of(
            cells(columns, "Billed (incl. GST)", ReportMoney.text(grossSales)),
            cells(columns, "Fees", ReportMoney.text(fees)),
            cells(columns, "Sale returns", ReportMoney.text(returns)),
            cells(columns, "Taxable sales", ReportMoney.text(sales.taxable())),
            cells(columns, "Output GST", ReportMoney.text(sales.tax())),
            cells(columns, "COGS", ReportMoney.text(sales.cogs())),
            cells(columns, "Gross profit", ReportMoney.text(gross)),
            cells(columns, "Expenses", ReportMoney.text(expenses)),
            cells(columns, "Net profit", ReportMoney.text(net))),
        null,
        "Taxable sales are net of returns in the period. Fees stay off medicine GST. COGS uses the sold batch rate.",
        kpis(
            kpi("Taxable sales", sales.taxable()),
            kpi("Gross profit", gross),
            kpi("Net profit", net)));
  }

  private static View salesSummary(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns = statement();
    Map<String, BigDecimal> buckets = saleBuckets();
    int units = 0;
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        units += move.units();
      }
    }
    int bills = 0;
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      bills++;
      addSale(buckets, saleBucket(bill.channel(), bill.tender()), bill.payable());
    }
    Totals sales = SaleLines.sum(between(books, from, to));
    BigDecimal returns = ReportMoney.ZERO;
    int returnCount = 0;
    for (SaleReturn returned : books.saleReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      returns = ReportMoney.money(returns.add(returned.amount()));
      returnCount++;
      Bill bill = bill(books, returned.billId());
      String bucket =
          bill == null
              ? saleBucket("", returned.tender())
              : saleBucket(bill.channel(), bill.tender());
      addSale(buckets, bucket, returned.amount().negate());
    }
    BigDecimal cash = buckets.get("Cash sales");
    BigDecimal upi = buckets.get("UPI sales");
    BigDecimal card = buckets.get("Card sales");
    BigDecimal credit = buckets.get("Credit sales");
    BigDecimal online = buckets.get("Online sales");
    BigDecimal total = ReportMoney.money(cash.add(upi).add(card).add(credit).add(online));
    BigDecimal fees = ReportMoney.ZERO;
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)) {
        fees = ReportMoney.money(fees.add(bill.fee()));
      }
    }
    BigDecimal average =
        bills == 0
            ? ReportMoney.ZERO
            : ReportMoney.money(total.divide(BigDecimal.valueOf(bills), 2, RoundingMode.HALF_UP));
    return view(
        columns,
        List.of(
            cells(columns, "Cash sales", ReportMoney.text(cash)),
            cells(columns, "UPI sales", ReportMoney.text(upi)),
            cells(columns, "Card sales", ReportMoney.text(card)),
            cells(columns, "Credit sales", ReportMoney.text(credit)),
            cells(columns, "Online sales", ReportMoney.text(online)),
            cells(columns, "Total sales", ReportMoney.text(total)),
            cells(columns, "Fees", ReportMoney.text(fees)),
            cells(columns, "Taxable sales", ReportMoney.text(sales.taxable())),
            cells(columns, "Output GST", ReportMoney.text(sales.tax())),
            cells(columns, "Sale returns", ReportMoney.text(returns)),
            cells(columns, "Average bill", ReportMoney.text(average)),
            cells(columns, "Bills", String.valueOf(bills)),
            cells(columns, "Units", String.valueOf(units)),
            cells(columns, "Return documents", String.valueOf(returnCount))),
        null,
        bills + " bills · " + units + " units",
        kpis(
            kpi("Cash", cash),
            kpi("UPI", upi),
            kpi("Card", card),
            kpi("Credit", credit),
            kpi("Online", online)));
  }

  private static View audit(ReportBooks books, LocalDate from, LocalDate to, ZoneId zone) {
    List<Column> columns =
        List.of(
            column("time", "Time", false, false),
            column("document", "Document", false, false),
            column("type", "Type", false, false),
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("amount", "Amount", true, false),
            column("status", "Status", false, false),
            column("actor", "Actor", false, false));
    List<Event> events = new ArrayList<>();
    Map<String, String> names = names(books);
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)) {
        events.add(
            new Event(
                bill.soldAt(),
                bill.number(),
                time(bill.soldAt(), zone),
                bill.number(),
                "Sale",
                bill.party(),
                bill.phone(),
                bill.payable(),
                ReportMoney.mode(bill.tender()),
                bill.actorAccountId() == null ? "" : bill.actorAccountId().toString()));
      }
    }
    for (SaleReturn returned : books.saleReturns()) {
      if (inRange(returned.on(), from, to)) {
        events.add(
            new Event(
                returned.at(),
                returned.code(),
                time(returned.at(), zone),
                returned.code(),
                "Sale return",
                returned.party().isBlank() ? returned.billNumber() : returned.party(),
                returned.phone(),
                returned.amount(),
                "Return"));
      }
    }
    for (Purchase purchase : books.purchases()) {
      if (inRange(purchase.on(), from, to)) {
        events.add(
            new Event(
                purchase.at(),
                purchase.code(),
                time(purchase.at(), zone),
                purchase.code(),
                "Purchase",
                purchase.supplier(),
                "",
                BigDecimal.valueOf(purchase.ledger()),
                "Recorded"));
      }
    }
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (inRange(returned.on(), from, to)) {
        events.add(
            new Event(
                returned.at(),
                returned.code(),
                time(returned.at(), zone),
                returned.code(),
                "Purchase return",
                returned.supplier(),
                "",
                BigDecimal.valueOf(returned.ledger()),
                "Return"));
      }
    }
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to)) {
        Instant at = expense.spentOn().atStartOfDay(zone).toInstant();
        events.add(
            new Event(
                at,
                expense.number(),
                time(at, zone),
                expense.number(),
                "Expense",
                expense.party(),
                "",
                expense.amount(),
                ReportMoney.mode(expense.mode())));
      }
    }
    for (Repayment repayment : books.repayments()) {
      if (inRange(repayment.on(), from, to)) {
        events.add(
            new Event(
                repayment.at(),
                repayment.code(),
                time(repayment.at(), zone),
                repayment.code(),
                "Repayment",
                names.getOrDefault(repayment.phone(), repayment.phone()),
                repayment.phone(),
                repayment.amount(),
                ReportMoney.mode(repayment.mode())));
      }
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      if (inRange(receipt.on(), from, to)) {
        events.add(
            new Event(
                receipt.at(),
                receipt.code(),
                time(receipt.at(), zone),
                receipt.code(),
                "Repayment",
                receipt.party(),
                receipt.phone(),
                receipt.amount(),
                ReportMoney.mode(receipt.mode())));
      }
    }
    for (Payment payment : books.payments()) {
      if (inRange(payment.on(), from, to)) {
        events.add(
            new Event(
                payment.at(),
                payment.code(),
                time(payment.at(), zone),
                payment.code(),
                "Distributor payment",
                payment.party(),
                "",
                payment.amount(),
                ReportMoney.mode(payment.mode())));
      }
    }
    events.sort(Comparator.comparing(Event::at).reversed().thenComparing(Event::id));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Event event : events) {
      rows.add(
          cells(
              columns,
              event.when(),
              event.document(),
              event.type(),
              event.party(),
              ReportMoney.dash(event.phone()),
              ReportMoney.text(event.amount()),
              event.status(),
              ReportMoney.dash(event.actor())));
    }
    return view(
        columns,
        rows,
        null,
        rows.isEmpty() ? "No documents in this period." : null,
        kpis(kpiCount("Documents", rows.size())));
  }

  private static View billProfit(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("invoice", "Invoice", false, false),
            column("date", "Date", false, false),
            column("party", "Party", false, false),
            column("sale", "Sale (ex-GST)", true, false),
            column("cogs", "COGS", true, false),
            column("profit", "Profit", true, false),
            column("margin", "Margin", false, false),
            column("tender", "Tender", false, false),
            column("gst", "GST", true, false),
            column("payable", "Payable", true, false));
    List<Bill> bills = new ArrayList<>();
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)) {
        bills.add(bill);
      }
    }
    bills.sort(Comparator.comparing(Bill::soldOn).thenComparing(Bill::number));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal sale = ReportMoney.ZERO;
    BigDecimal cogs = ReportMoney.ZERO;
    BigDecimal profit = ReportMoney.ZERO;
    for (Bill bill : bills) {
      BigDecimal leftSale = ReportMoney.ZERO;
      BigDecimal leftCogs = ReportMoney.ZERO;
      BigDecimal leftTax = ReportMoney.ZERO;
      for (Line line : bill.lines()) {
        BigDecimal kept =
            ReportMoney.kept(
                line.amount(),
                line.qty(),
                line.returnedQty(),
                line.looseQty(),
                line.returnedLooseQty());
        ReportMoney.Split split = ReportMoney.sale(kept, line.gst());
        leftSale = ReportMoney.money(leftSale.add(split.taxable()));
        leftTax = ReportMoney.money(leftTax.add(split.tax()));
        int leftQty = line.qty() - line.returnedQty();
        if (leftQty < 0) {
          leftQty = 0;
        }
        int leftLoose = line.looseQty() - line.returnedLooseQty();
        if (leftLoose < 0) {
          leftLoose = 0;
        }
        leftCogs =
            ReportMoney.money(
                leftCogs.add(
                    ReportMoney.cogs(line.rate(), leftQty, leftLoose, line.unitsPerPack())));
      }
      BigDecimal lineProfit = ReportMoney.money(leftSale.subtract(leftCogs));
      rows.add(
          cells(
              columns,
              bill.number(),
              ReportMoney.day(bill.soldOn()),
              bill.party(),
              ReportMoney.text(leftSale),
              ReportMoney.text(leftCogs),
              ReportMoney.text(lineProfit),
              percent(lineProfit, leftSale),
              ReportMoney.mode(bill.tender()),
              ReportMoney.text(leftTax),
              ReportMoney.text(bill.payable())));
      sale = ReportMoney.money(sale.add(leftSale));
      cogs = ReportMoney.money(cogs.add(leftCogs));
      profit = ReportMoney.money(profit.add(lineProfit));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                ReportMoney.text(sale),
                ReportMoney.text(cogs),
                ReportMoney.text(profit),
                "",
                "",
                "",
                ""),
        rows.isEmpty()
            ? "No sales in this period."
            : "Profit is taxable sale minus COGS after returns. This sheet uses the invoice date after returned_qty; P&L uses the return date.",
        kpis(kpi("Sale", sale), kpi("COGS", cogs), kpi("Profit", profit)));
  }

  private static View cashBank(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("mode", "Payment mode", false, false),
            column("account", "Account", false, false),
            column("direction", "Direction", false, false),
            column("bills", "Documents", false, true),
            column("collected", "Amount", true, false));
    Map<String, CashAcc> inflow = new LinkedHashMap<>();
    Map<String, CashAcc> outflow = new LinkedHashMap<>();
    inflow.put("Cash sales", new CashAcc());
    inflow.put("UPI sales", new CashAcc());
    inflow.put("Card sales", new CashAcc());
    inflow.put("Online sales", new CashAcc());
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to) || ReportMoney.credit(bill.tender())) {
        continue;
      }
      addCash(inflow, saleBucket(bill.channel(), bill.tender()), bill.paid());
    }
    for (SaleReturn returned : books.saleReturns()) {
      if (!inRange(returned.on(), from, to) || returned.refunded().signum() == 0) {
        continue;
      }
      Bill bill = bill(books, returned.billId());
      String bucket =
          bill == null
              ? saleBucket("", returned.tender())
              : saleBucket(bill.channel(), bill.tender());
      addCash(outflow, "Sale return · " + bucket, returned.refunded());
    }
    for (Repayment repayment : books.repayments()) {
      if (inRange(repayment.on(), from, to)) {
        addCash(inflow, repayMode(repayment.mode()), repayment.amount());
      }
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      if (inRange(receipt.on(), from, to)) {
        addCash(inflow, repayMode(receipt.mode()), receipt.amount());
      }
    }
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to)) {
        addCash(outflow, "Expense · " + ReportMoney.mode(expense.mode()), expense.amount());
      }
    }
    for (Payment payment : books.payments()) {
      if (inRange(payment.on(), from, to)) {
        addCash(
            outflow, "Supplier payment · " + ReportMoney.mode(payment.mode()), payment.amount());
      }
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    int documents = 0;
    BigDecimal in = ReportMoney.ZERO;
    BigDecimal out = ReportMoney.ZERO;
    for (Map.Entry<String, CashAcc> entry : inflow.entrySet()) {
      rows.add(
          cells(
              columns,
              entry.getKey(),
              account(entry.getKey()),
              "In",
              entry.getValue().count,
              ReportMoney.text(entry.getValue().amount)));
      documents += entry.getValue().count;
      in = ReportMoney.money(in.add(entry.getValue().amount));
    }
    for (Map.Entry<String, CashAcc> entry : outflow.entrySet()) {
      rows.add(
          cells(
              columns,
              entry.getKey(),
              account(entry.getKey()),
              "Out",
              entry.getValue().count,
              ReportMoney.text(entry.getValue().amount)));
      documents += entry.getValue().count;
      out = ReportMoney.money(out.add(entry.getValue().amount));
    }
    BigDecimal net = ReportMoney.money(in.subtract(out));
    return view(
        columns,
        rows,
        cells(columns, "NET", "", "", documents, ReportMoney.text(net)),
        "Sales collections are split into Cash, UPI, Card, and Online. Credit sales stay off this cash book until collected.",
        kpis(kpi("In", in), kpi("Out", out), kpi("Net", net)));
  }

  private static View daybook(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("day", "Day", false, false),
            column("sales", "Billed sales", true, false),
            column("returns", "Sale returns", true, false),
            column("purchases", "Purchases", true, false),
            column("collected", "Collected on bills", true, false),
            column("receipts", "Credit collections", true, false),
            column("refunds", "Refunds paid", true, false),
            column("expenses", "Expenses", true, false),
            column("payments", "Payments out", true, false),
            column("flow", "Net movement", true, false));
    Map<LocalDate, BigDecimal> sales = new TreeMap<>();
    Map<LocalDate, BigDecimal> returns = new TreeMap<>();
    Map<LocalDate, BigDecimal> purchases = new TreeMap<>();
    Map<LocalDate, BigDecimal> expenses = new TreeMap<>();
    Map<LocalDate, BigDecimal> receipts = new TreeMap<>();
    Map<LocalDate, BigDecimal> payments = new TreeMap<>();
    Map<LocalDate, BigDecimal> collected = new TreeMap<>();
    Map<LocalDate, BigDecimal> refunds = new TreeMap<>();
    Set<UUID> online = new HashSet<>();
    for (Bill bill : books.bills()) {
      if (BillRules.ONLINE.equals(bill.channel())) {
        online.add(bill.id());
      }
    }
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to) && !online.contains(bill.id())) {
        collected.merge(
            bill.soldOn(), bill.paid(), (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (SaleReturn back : books.saleReturns()) {
      if (inRange(back.on(), from, to) && !online.contains(back.billId())) {
        refunds.merge(
            back.on(), back.refunded(), (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      if (move.inclusive().signum() < 0) {
        returns.merge(
            move.day(),
            move.inclusive().abs(),
            (left, right) -> ReportMoney.money(left.add(right)));
      } else {
        sales.merge(
            move.day(), move.inclusive(), (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (Move move : PurchaseLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        purchases.merge(
            move.day(),
            PurchaseLines.of(move).total(),
            (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to)) {
        expenses.merge(
            expense.spentOn(),
            expense.amount(),
            (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (Repayment repayment : books.repayments()) {
      if (inRange(repayment.on(), from, to)) {
        receipts.merge(
            repayment.on(),
            repayment.amount(),
            (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      if (inRange(receipt.on(), from, to)) {
        receipts.merge(
            receipt.on(), receipt.amount(), (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    for (Payment payment : books.payments()) {
      if (inRange(payment.on(), from, to)) {
        payments.merge(
            payment.on(), payment.amount(), (left, right) -> ReportMoney.money(left.add(right)));
      }
    }
    Set<LocalDate> daySet = new HashSet<>();
    daySet.addAll(sales.keySet());
    daySet.addAll(returns.keySet());
    daySet.addAll(purchases.keySet());
    daySet.addAll(expenses.keySet());
    daySet.addAll(receipts.keySet());
    daySet.addAll(payments.keySet());
    List<LocalDate> days = new ArrayList<>(daySet);
    days.sort(Comparator.naturalOrder());
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal sale = ReportMoney.ZERO;
    BigDecimal returned = ReportMoney.ZERO;
    BigDecimal purchase = ReportMoney.ZERO;
    BigDecimal expense = ReportMoney.ZERO;
    BigDecimal receipt = ReportMoney.ZERO;
    BigDecimal payment = ReportMoney.ZERO;
    BigDecimal taken = ReportMoney.ZERO;
    BigDecimal refund = ReportMoney.ZERO;
    for (LocalDate day : days) {
      BigDecimal daySales = sales.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayReturns = returns.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayPurchases = purchases.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayExpenses = expenses.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayReceipts = receipts.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayPayments = payments.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayCollected = collected.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal dayRefunds = refunds.getOrDefault(day, ReportMoney.ZERO);
      BigDecimal flow =
          ReportMoney.money(
              dayCollected
                  .add(dayReceipts)
                  .subtract(dayRefunds)
                  .subtract(dayExpenses)
                  .subtract(dayPayments));
      rows.add(
          cells(
              columns,
              ReportMoney.shortDay(day),
              ReportMoney.text(daySales),
              ReportMoney.text(dayReturns),
              ReportMoney.text(dayPurchases),
              ReportMoney.text(dayCollected),
              ReportMoney.text(dayReceipts),
              ReportMoney.text(dayRefunds),
              ReportMoney.text(dayExpenses),
              ReportMoney.text(dayPayments),
              ReportMoney.text(flow)));
      sale = ReportMoney.money(sale.add(daySales));
      returned = ReportMoney.money(returned.add(dayReturns));
      purchase = ReportMoney.money(purchase.add(dayPurchases));
      expense = ReportMoney.money(expense.add(dayExpenses));
      receipt = ReportMoney.money(receipt.add(dayReceipts));
      payment = ReportMoney.money(payment.add(dayPayments));
      taken = ReportMoney.money(taken.add(dayCollected));
      refund = ReportMoney.money(refund.add(dayRefunds));
    }
    BigDecimal flow =
        ReportMoney.money(taken.add(receipt).subtract(refund).subtract(expense).subtract(payment));
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                ReportMoney.text(sale),
                ReportMoney.text(returned),
                ReportMoney.text(purchase),
                ReportMoney.text(taken),
                ReportMoney.text(receipt),
                ReportMoney.text(refund),
                ReportMoney.text(expense),
                ReportMoney.text(payment),
                ReportMoney.text(flow)),
        rows.isEmpty()
            ? "No activity in this period."
            : "Net movement is money received − money paid: collected on bills + credit collections −"
                + " refunds − expenses − supplier payments. Online orders are left out, because the"
                + " platform holds that money.",
        kpis(kpi("Sales", sale), kpi("Purchases", purchase), kpi("Net movement", flow)));
  }

  private static View expenseCategory(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("category", "Category", false, false),
            column("entries", "Entries", false, true),
            column("taxable", "Taxable", true, false),
            column("gst", "GST", true, false),
            column("amount", "Amount", true, false));
    Map<String, ExpenseAcc> groups = new TreeMap<>();
    for (Expense expense : books.expenses()) {
      if (!inRange(expense.spentOn(), from, to)) {
        continue;
      }
      ExpenseAcc acc = groups.computeIfAbsent(expense.category(), ignored -> new ExpenseAcc());
      acc.count++;
      acc.tax =
          ReportMoney.money(acc.tax.add(ReportMoney.sale(expense.amount(), expense.gst()).tax()));
      acc.amount = ReportMoney.money(acc.amount.add(expense.amount()));
    }
    List<Map.Entry<String, ExpenseAcc>> entries = new ArrayList<>(groups.entrySet());
    entries.sort(
        Comparator.<Map.Entry<String, ExpenseAcc>, BigDecimal>comparing(
                entry -> entry.getValue().amount)
            .reversed()
            .thenComparing(Map.Entry::getKey));
    List<Map<String, Object>> rows = new ArrayList<>();
    ExpenseAcc total = new ExpenseAcc();
    for (Map.Entry<String, ExpenseAcc> entry : entries) {
      ExpenseAcc acc = entry.getValue();
      BigDecimal taxable = ReportMoney.money(acc.amount.subtract(acc.tax));
      rows.add(
          cells(
              columns,
              entry.getKey(),
              acc.count,
              ReportMoney.text(taxable),
              ReportMoney.text(acc.tax),
              ReportMoney.text(acc.amount)));
      total.count += acc.count;
      total.tax = ReportMoney.money(total.tax.add(acc.tax));
      total.amount = ReportMoney.money(total.amount.add(acc.amount));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                total.count,
                ReportMoney.text(total.amount.subtract(total.tax)),
                ReportMoney.text(total.tax),
                ReportMoney.text(total.amount)),
        rows.isEmpty() ? "No expenses recorded in this period." : null);
  }

  private static View expenseTransaction(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("number", "Expense no", false, false),
            column("date", "Date", false, false),
            column("party", "Paid to", false, false),
            column("category", "Category", false, false),
            column("mode", "Mode", false, false),
            column("gstRate", "GST %", false, false),
            column("taxable", "Taxable", true, false),
            column("gst", "GST", true, false),
            column("amount", "Amount", true, false));
    List<Expense> expenses = new ArrayList<>();
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to)) {
        expenses.add(expense);
      }
    }
    expenses.sort(
        Comparator.comparing(Expense::spentOn)
            .reversed()
            .thenComparing(Comparator.comparing(Expense::number).reversed()));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    for (Expense expense : expenses) {
      ReportMoney.Split split = ReportMoney.sale(expense.amount(), expense.gst());
      rows.add(
          cells(
              columns,
              expense.number(),
              ReportMoney.day(expense.spentOn()),
              expense.party(),
              expense.category(),
              ReportMoney.mode(expense.mode()),
              expense.gst() + "%",
              ReportMoney.text(split.taxable()),
              ReportMoney.text(split.tax()),
              ReportMoney.text(expense.amount())));
      total = ReportMoney.money(total.add(expense.amount()));
      tax = ReportMoney.money(tax.add(split.tax()));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                "",
                "",
                "",
                ReportMoney.text(total.subtract(tax)),
                ReportMoney.text(tax),
                ReportMoney.text(total)),
        rows.isEmpty() ? "No expenses recorded in this period." : null,
        kpis(kpi("Amount", total), kpi("GST", tax)));
  }

  private static View purchaseSummary(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("grn", "GRN", false, false),
            column("date", "Date", false, false),
            column("supplier", "Supplier", false, false),
            column("gstin", "GSTIN", false, false),
            column("invoice", "Invoice no", false, false),
            column("invoiceDate", "Invoice date", false, false),
            column("items", "Items", false, true),
            column("taxable", "Taxable", true, false),
            column("gst", "GST", true, false),
            column("total", "Total", true, false));
    List<Purchase> purchases = new ArrayList<>();
    for (Purchase purchase : books.purchases()) {
      if (inRange(purchase.on(), from, to)) {
        purchases.add(purchase);
      }
    }
    purchases.sort(Comparator.comparing(Purchase::on).thenComparing(Purchase::code));
    List<Map<String, Object>> rows = new ArrayList<>();
    int items = 0;
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal total = ReportMoney.ZERO;
    for (Purchase purchase : purchases) {
      List<Move> lines = new ArrayList<>();
      for (ReportBooks.PurchaseLine line : purchase.lines()) {
        lines.add(PurchaseLines.bought(purchase, line));
      }
      PurchaseLines.Totals sums = PurchaseLines.sum(lines);
      rows.add(
          cells(
              columns,
              purchase.code(),
              ReportMoney.day(purchase.on()),
              purchase.supplier(),
              ReportMoney.dash(purchase.gstin()),
              purchase.invoiceNo(),
              ReportMoney.day(purchase.invoiceDate()),
              purchase.lines().size(),
              ReportMoney.text(sums.taxable()),
              ReportMoney.text(sums.tax()),
              ReportMoney.text(sums.total())));
      items += purchase.lines().size();
      taxable = ReportMoney.money(taxable.add(sums.taxable()));
      tax = ReportMoney.money(tax.add(sums.tax()));
      total = ReportMoney.money(total.add(sums.total()));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                "",
                "",
                "",
                items,
                ReportMoney.text(taxable),
                ReportMoney.text(tax),
                ReportMoney.text(total)),
        rows.isEmpty() ? "No purchases in this period." : null,
        kpis(kpi("Taxable", taxable), kpi("GST", tax), kpi("Total", total)));
  }

  private static View itemParty(
      ReportBooks books, LocalDate from, LocalDate to, boolean partyFirst) {
    List<Column> columns =
        partyFirst
            ? List.of(
                column("party", "Party", false, false),
                column("item", "Item", false, false),
                column("qty", "Qty", false, true),
                column("value", "Value (ex-GST)", true, false))
            : List.of(
                column("item", "Item", false, false),
                column("party", "Party", false, false),
                column("qty", "Qty", false, true),
                column("value", "Value (ex-GST)", true, false));
    Map<String, PartyAcc> groups = new LinkedHashMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to) || move.productId().isEmpty()) {
        continue;
      }
      String phone = phoneKey(move.phone());
      String key = move.productId() + "\n" + phone;
      PartyAcc acc =
          groups.computeIfAbsent(
              key, ignored -> new PartyAcc(move.name(), partyName(phone, move.party())));
      acc.qty += move.units();
      acc.value = ReportMoney.money(acc.value.add(SaleLines.of(move).taxable()));
    }
    List<PartyAcc> entries = new ArrayList<>(groups.values());
    entries.sort(
        Comparator.comparing((PartyAcc acc) -> acc.value)
            .reversed()
            .thenComparing(acc -> partyFirst ? acc.party : acc.item));
    List<Map<String, Object>> rows = new ArrayList<>();
    int qty = 0;
    BigDecimal value = ReportMoney.ZERO;
    for (PartyAcc acc : entries) {
      rows.add(
          partyFirst
              ? cells(columns, acc.party, acc.item, acc.qty, ReportMoney.text(acc.value))
              : cells(columns, acc.item, acc.party, acc.qty, ReportMoney.text(acc.value)));
      qty += acc.qty;
      value = ReportMoney.money(value.add(acc.value));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", qty, ReportMoney.text(value)),
        rows.isEmpty() ? "No sales in this period." : null);
  }

  private static View itemFlow(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("soldQty", "Sold qty", false, true),
            column("sold", "Sold value", true, false),
            column("purchQty", "Purch qty", false, true),
            column("purch", "Purch value", true, false),
            column("stock", "In stock", false, true));
    Map<String, Flow> groups = new LinkedHashMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to) || move.productId().isEmpty()) {
        continue;
      }
      Flow flow =
          groups.computeIfAbsent(move.productId(), ignored -> new Flow(itemName(books, move)));
      flow.soldQty += move.units();
      flow.sold = ReportMoney.money(flow.sold.add(SaleLines.of(move).taxable()));
    }
    for (Move move : PurchaseLines.moves(books)) {
      if (!inRange(move.day(), from, to) || move.productId().isEmpty()) {
        continue;
      }
      Flow flow =
          groups.computeIfAbsent(
              move.productId(), ignored -> new Flow(itemName(books, move.productId(), "")));
      flow.purchQty += move.qty();
      flow.purch = ReportMoney.money(flow.purch.add(PurchaseLines.of(move).taxable()));
    }
    List<Map.Entry<String, Flow>> entries = new ArrayList<>(groups.entrySet());
    entries.sort(
        Comparator.<Map.Entry<String, Flow>, BigDecimal>comparing(entry -> entry.getValue().sold)
            .reversed()
            .thenComparing(entry -> entry.getValue().name));
    List<Map<String, Object>> rows = new ArrayList<>();
    int soldQty = 0;
    int purchQty = 0;
    BigDecimal sold = ReportMoney.ZERO;
    BigDecimal purch = ReportMoney.ZERO;
    for (Map.Entry<String, Flow> entry : entries) {
      Flow flow = entry.getValue();
      if (flow.soldQty == 0 && flow.purchQty == 0 && flow.sold.signum() == 0) {
        continue;
      }
      rows.add(
          cells(
              columns,
              flow.name,
              flow.soldQty,
              ReportMoney.text(flow.sold),
              flow.purchQty,
              ReportMoney.text(flow.purch),
              units(product(books, entry.getKey()))));
      soldQty += flow.soldQty;
      purchQty += flow.purchQty;
      sold = ReportMoney.money(sold.add(flow.sold));
      purch = ReportMoney.money(purch.add(flow.purch));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                soldQty,
                ReportMoney.text(sold),
                purchQty,
                ReportMoney.text(purch),
                ""),
        rows.isEmpty() ? "No item movement in this period." : null);
  }

  private static View lowStock(ReportBooks books) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("category", "Category", false, false),
            column("stock", "In stock", false, true),
            column("reorder", "Reorder level", false, true),
            column("rack", "Rack", false, false),
            column("status", "Status", false, false));
    List<Product> products = new ArrayList<>(books.products());
    products.sort(Comparator.comparing(Product::name));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Product product : products) {
      int onHand = units(product);
      if (!ReportMoney.low(onHand, product.reorder()) && !ReportMoney.out(onHand)) {
        continue;
      }
      rows.add(
          cells(
              columns,
              product.name(),
              ReportMoney.dash(product.type()),
              onHand,
              product.reorder(),
              ReportMoney.dash(product.rack()),
              ReportMoney.out(onHand) ? "Out of stock" : "Low"));
    }
    return view(columns, rows, null, rows.isEmpty() ? "No items at or below reorder level." : null);
  }

  private static View rateList(ReportBooks books) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("pack", "Pack", false, false),
            column("gst", "GST", false, false),
            column("mrp", "MRP", true, false),
            column("sale", "Sale price", true, false),
            column("rack", "Rack", false, false));
    List<OfferWinner.Candidate> offers = new ArrayList<>();
    for (ReportBooks.Offer offer : books.offers()) {
      offers.add(
          new OfferWinner.Candidate(
              offer.code(), offer.type(), offer.value(), offer.scope(), offer.productId()));
    }
    List<Product> products = new ArrayList<>(books.products());
    products.sort(Comparator.comparing(Product::name));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Product product : products) {
      Batch batch = earliest(product, true);
      if (batch == null) {
        batch = earliest(product, false);
      }
      BigDecimal mrp = batch == null ? ReportMoney.ZERO : ReportMoney.money(batch.mrp());
      OfferWinner.Saving saving = OfferWinner.choose(mrp, product.id(), offers);
      BigDecimal sale = saving == null ? mrp : saving.unitPrice();
      rows.add(
          cells(
              columns,
              product.name(),
              ReportMoney.dash(product.pack()),
              batch == null ? "—" : batch.gst() + "%",
              ReportMoney.text(mrp),
              ReportMoney.text(sale),
              ReportMoney.dash(product.rack())));
    }
    return view(columns, rows, null, rows.isEmpty() ? "No items in stock." : null);
  }

  private static View stockDetail(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("hsn", "HSN", false, false),
            column("batch", "Batch", false, false),
            column("gst", "GST", false, false),
            column("expiry", "Expiry", false, false),
            column("left", "To expiry", false, false),
            column("qty", "Qty", false, true),
            column("mrp", "MRP", true, false),
            column("ptr", "PTR", true, false),
            column("value", "Value", true, false));
    YearMonth month = YearMonth.from(today);
    List<Product> products = new ArrayList<>(books.products());
    products.sort(Comparator.comparing(Product::name));
    List<Map<String, Object>> rows = new ArrayList<>();
    int qty = 0;
    BigDecimal value = ReportMoney.ZERO;
    for (Product product : products) {
      List<Batch> batches = new ArrayList<>(product.batches());
      batches.sort(Comparator.comparing(Batch::batchNo));
      for (Batch batch : batches) {
        if (batch.units() <= 0) {
          continue;
        }
        BigDecimal line =
            ReportMoney.stockValue(
                batch.paidQty(),
                batch.rate(),
                batch.looseQty(),
                batch.loosePaid(),
                batch.unitsPerPack());
        rows.add(
            cells(
                columns,
                product.name(),
                ReportMoney.dash(product.hsn()),
                batch.batchNo(),
                batch.gst() + "%",
                ReportMoney.dash(batch.expiry()),
                toExpiry(batch.expiry(), month),
                batch.units(),
                ReportMoney.text(batch.mrp()),
                ReportMoney.text(batch.rate()),
                ReportMoney.text(line)));
        qty += batch.units();
        value = ReportMoney.money(value.add(line));
      }
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(columns, "TOTAL", "", "", "", "", "", qty, "", "", ReportMoney.text(value)),
        rows.isEmpty()
            ? "No batches in stock."
            : "Value is paid packs and paid loose units at purchase rate. Free stock is zero.",
        kpis(kpiCount("Batches", rows.size()), kpi("Stock value", value)));
  }

  private static View stockSummary(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("category", "Category", false, false),
            column("stock", "In stock", false, true),
            column("mrp", "MRP", true, false),
            column("value", "Stock value", true, false),
            column("status", "Status", false, false));
    YearMonth month = YearMonth.from(today);
    List<Product> products = new ArrayList<>(books.products());
    products.sort(Comparator.comparing(Product::name));
    List<Map<String, Object>> rows = new ArrayList<>();
    int stock = 0;
    BigDecimal value = ReportMoney.ZERO;
    for (Product product : products) {
      int onHand = units(product);
      Batch batch = earliest(product, true);
      BigDecimal line = ReportMoney.ZERO;
      for (Batch held : product.batches()) {
        if (held.units() > 0) {
          line =
              ReportMoney.money(
                  line.add(
                      ReportMoney.stockValue(
                          held.paidQty(),
                          held.rate(),
                          held.looseQty(),
                          held.loosePaid(),
                          held.unitsPerPack())));
        }
      }
      String status;
      if (ReportMoney.out(onHand)) {
        status = "Out";
      } else if (expired(batch.expiry(), month)) {
        status = "Expired";
      } else if (ReportMoney.low(onHand, product.reorder())) {
        status = "Low";
      } else {
        status = "OK";
      }
      rows.add(
          cells(
              columns,
              product.name(),
              ReportMoney.dash(product.type()),
              onHand,
              ReportMoney.text(batch == null ? ReportMoney.ZERO : batch.mrp()),
              ReportMoney.text(line),
              status));
      stock += onHand;
      value = ReportMoney.money(value.add(line));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", stock, "", ReportMoney.text(value), ""),
        rows.isEmpty() ? "No items in stock." : null);
  }

  private static View ageing(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("invoice", "Invoice", false, false),
            column("billed", "Billed on", false, false),
            column("outstanding", "Outstanding", true, false),
            column("age", "Age (days)", false, true),
            column("bucket", "Bucket", false, false));
    List<Open> open = new ArrayList<>(open(books, today));
    open.sort(Comparator.comparingInt(Open::ageDays).reversed().thenComparing(Open::number));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    Map<String, String> names = names(books);
    for (Open bill : open) {
      rows.add(
          cells(
              columns,
              names.getOrDefault(bill.phone(), bill.name()),
              ReportMoney.dash(bill.phone()),
              bill.number(),
              billedOn(books, bill.number()),
              ReportMoney.text(bill.outstanding()),
              bill.ageDays(),
              bill.bucket()));
      total = ReportMoney.money(total.add(bill.outstanding()));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(columns, "TOTAL", "", "", "", ReportMoney.text(total), "", ""),
        rows.isEmpty() ? "No outstanding receivables." : null,
        kpis(kpi("Outstanding", total), kpiCount("Open invoices", rows.size())));
  }

  private static View partyLedger(
      ReportBooks books, LocalDate from, LocalDate to, LocalDate today) {
    List<Column> columns =
        List.of(
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("bills", "Bills", false, true),
            column("billed", "Total billed", true, false),
            column("received", "Received", true, false),
            column("outstanding", "Outstanding", true, false));
    Map<String, Open> owed = owed(books, today);
    Map<String, String> names = names(books);
    Map<String, Ledger> ledgers = new LinkedHashMap<>();
    for (Bill bill : books.postedSales()) {
      String phone = phoneKey(bill.phone());
      ledgers.computeIfAbsent(phone, ignored -> ledger(phone, names, owed, bill.party()));
    }
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      String phone = phoneKey(move.phone());
      Ledger ledger =
          ledgers.computeIfAbsent(phone, ignored -> ledger(phone, names, owed, move.party()));
      ledger.billed = ReportMoney.money(ledger.billed.add(move.inclusive()));
      ledger.received = ReportMoney.money(ledger.received.add(move.collected()));
    }
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)) {
        ledgers.get(phoneKey(bill.phone())).bills++;
      }
    }
    for (Repayment repayment : books.repayments()) {
      if (!inRange(repayment.on(), from, to)) {
        continue;
      }
      String phone = phoneKey(repayment.phone());
      Ledger ledger =
          ledgers.computeIfAbsent(phone, ignored -> ledger(phone, names, owed, repayment.phone()));
      ledger.received = ReportMoney.money(ledger.received.add(repayment.amount()));
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      if (!inRange(receipt.on(), from, to) || receipt.phone().isBlank()) {
        continue;
      }
      Ledger ledger =
          ledgers.computeIfAbsent(
              receipt.phone(), ignored -> ledger(receipt.phone(), names, owed, receipt.party()));
      ledger.received = ReportMoney.money(ledger.received.add(receipt.amount()));
    }
    List<Ledger> source = new ArrayList<>();
    for (Ledger ledger : ledgers.values()) {
      if (ledger.bills > 0 || ledger.outstanding.signum() > 0) {
        source.add(ledger);
      }
    }
    source.sort(
        Comparator.comparing((Ledger ledger) -> ledger.billed)
            .reversed()
            .thenComparing(ledger -> ledger.name));
    List<Map<String, Object>> rows = new ArrayList<>();
    int bills = 0;
    BigDecimal billed = ReportMoney.ZERO;
    BigDecimal received = ReportMoney.ZERO;
    BigDecimal outstanding = ReportMoney.ZERO;
    for (Ledger ledger : source) {
      rows.add(
          cells(
              columns,
              ledger.name,
              ledger.phone,
              ledger.bills,
              ReportMoney.text(ledger.billed),
              ReportMoney.text(ledger.received),
              ReportMoney.text(ledger.outstanding)));
      bills += ledger.bills;
      billed = ReportMoney.money(billed.add(ledger.billed));
      received = ReportMoney.money(received.add(ledger.received));
      outstanding = ReportMoney.money(outstanding.add(ledger.outstanding));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                bills,
                ReportMoney.text(billed),
                ReportMoney.text(received),
                ReportMoney.text(outstanding)),
        rows.isEmpty() ? "No party activity in this period." : null);
  }

  private static View partyOutstanding(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("outstanding", "Outstanding", true, false),
            column("oldest", "Oldest due (days)", false, true));
    Map<String, List<Open>> byParty = new LinkedHashMap<>();
    Map<String, String> hospitalPhone = new LinkedHashMap<>();
    for (Open bill : open(books, today)) {
      String key = partyKey(books, bill);
      byParty.computeIfAbsent(key, ignored -> new ArrayList<>()).add(bill);
      hospitalPhone.putIfAbsent(key, bill.phone());
    }
    Map<String, String> names = names(books);
    List<Due> dues = new ArrayList<>();
    for (Map.Entry<String, List<Open>> entry : byParty.entrySet()) {
      BigDecimal outstanding = ReportMoney.ZERO;
      int oldest = 0;
      for (Open bill : entry.getValue()) {
        outstanding = ReportMoney.money(outstanding.add(bill.outstanding()));
        if (bill.ageDays() > oldest) {
          oldest = bill.ageDays();
        }
      }
      String phone = hospitalPhone.getOrDefault(entry.getKey(), entry.getKey());
      String name = names.getOrDefault(phone, entry.getValue().get(0).name());
      dues.add(new Due(name, phone, outstanding, oldest));
    }
    dues.sort(
        Comparator.comparing((Due due) -> due.outstanding)
            .reversed()
            .thenComparing(due -> due.name));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    for (Due due : dues) {
      rows.add(cells(columns, due.name, due.phone, ReportMoney.text(due.outstanding), due.oldest));
      total = ReportMoney.money(total.add(due.outstanding));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", ReportMoney.text(total), ""),
        rows.isEmpty() ? "No party has outstanding dues." : null);
  }

  private static View salesCategory(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("category", "Category", false, false),
            column("qty", "Qty", false, true),
            column("taxable", "Taxable", true, false),
            column("gst", "GST", true, false),
            column("total", "Total", true, false));
    Map<String, List<SaleLines.Move>> groups = new TreeMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      groups
          .computeIfAbsent(category(books, move.productId()), ignored -> new ArrayList<>())
          .add(move);
    }
    List<Map.Entry<String, List<SaleLines.Move>>> entries = new ArrayList<>(groups.entrySet());
    entries.sort(
        Comparator.<Map.Entry<String, List<SaleLines.Move>>, BigDecimal>comparing(
                entry -> SaleLines.sum(entry.getValue()).taxable())
            .reversed()
            .thenComparing(Map.Entry::getKey));
    List<Map<String, Object>> rows = new ArrayList<>();
    List<SaleLines.Move> all = new ArrayList<>();
    for (Map.Entry<String, List<SaleLines.Move>> entry : entries) {
      Totals totals = SaleLines.sum(entry.getValue());
      rows.add(
          cells(
              columns,
              entry.getKey(),
              totals.qty(),
              ReportMoney.text(totals.taxable()),
              ReportMoney.text(totals.tax()),
              ReportMoney.text(totals.inclusive())));
      all.addAll(entry.getValue());
    }
    Totals total = SaleLines.sum(all);
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                total.qty(),
                ReportMoney.text(total.taxable()),
                ReportMoney.text(total.tax()),
                ReportMoney.text(total.inclusive())),
        rows.isEmpty() ? "No sales in this period." : null);
  }

  private static View salesRegister(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("invoice", "Invoice", false, false),
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("channel", "Channel", false, false),
            column("tender", "Tender", false, false),
            column("hsn", "HSN", false, false),
            column("item", "Item", false, false),
            column("batch", "Batch", false, false),
            column("qty", "Qty", false, true),
            column("gstRate", "GST %", false, false),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false),
            column("total", "Total", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal igst = ReportMoney.ZERO;
    BigDecimal total = ReportMoney.ZERO;
    int qty = 0;
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      for (Line line : bill.lines()) {
        ReportMoney.Split split = ReportMoney.sale(line.amount(), line.gst(), bill.interstate());
        rows.add(
            cells(
                columns,
                ReportMoney.day(bill.soldOn()),
                bill.number(),
                bill.party(),
                ReportMoney.dash(bill.phone()),
                ReportMoney.dash(bill.channel()),
                ReportMoney.mode(bill.tender()),
                ReportMoney.dash(line.hsn().isBlank() ? hsn(books, line.productId()) : line.hsn()),
                line.name(),
                ReportMoney.dash(line.batchNo()),
                line.units(),
                line.gst() + "%",
                ReportMoney.text(split.taxable()),
                ReportMoney.text(split.cgst()),
                ReportMoney.text(split.sgst()),
                ReportMoney.text(split.igst()),
                ReportMoney.text(split.tax()),
                ReportMoney.text(split.total())));
        taxable = ReportMoney.money(taxable.add(split.taxable()));
        tax = ReportMoney.money(tax.add(split.tax()));
        igst = ReportMoney.money(igst.add(split.igst()));
        total = ReportMoney.money(total.add(split.total()));
        qty += line.units();
      }
    }
    BigDecimal billed = total;
    BigDecimal returned = ReportMoney.ZERO;
    for (SaleReturn note : books.saleReturns()) {
      if (!inRange(note.on(), from, to)) {
        continue;
      }
      Bill bill = bill(books, note.billId());
      for (ReportBooks.ReturnLine line : note.lines()) {
        Line sold = bill == null ? null : lineOf(bill, line.billPosition());
        ReportMoney.Split split =
            ReportMoney.sale(
                line.amount().negate(), sold == null ? 0 : sold.gst(), SaleLines.interstate(bill));
        rows.add(
            cells(
                columns,
                ReportMoney.day(note.on()),
                note.code(),
                note.party(),
                ReportMoney.dash(note.phone()),
                bill == null ? "—" : ReportMoney.dash(bill.channel()),
                ReportMoney.mode("return"),
                sold == null
                    ? "—"
                    : ReportMoney.dash(
                        sold.hsn().isBlank() ? hsn(books, sold.productId()) : sold.hsn()),
                sold == null ? "Return" : sold.name(),
                sold == null ? "—" : ReportMoney.dash(sold.batchNo()),
                -line.units(),
                (sold == null ? 0 : sold.gst()) + "%",
                ReportMoney.text(split.taxable()),
                ReportMoney.text(split.cgst()),
                ReportMoney.text(split.sgst()),
                ReportMoney.text(split.igst()),
                ReportMoney.text(split.tax()),
                ReportMoney.text(split.total())));
        taxable = ReportMoney.money(taxable.add(split.taxable()));
        tax = ReportMoney.money(tax.add(split.tax()));
        igst = ReportMoney.money(igst.add(split.igst()));
        total = ReportMoney.money(total.add(split.total()));
        returned = ReportMoney.money(returned.add(split.total().abs()));
        qty -= line.units();
      }
    }
    rows.sort(
        Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("date")))
            .thenComparing(row -> String.valueOf(row.get("invoice"))));
    ReportMoney.Split sum = ReportMoney.split(taxable, tax, igst, total);
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                qty,
                "",
                ReportMoney.text(taxable),
                ReportMoney.text(sum.cgst()),
                ReportMoney.text(sum.sgst()),
                ReportMoney.text(sum.igst()),
                ReportMoney.text(tax),
                ReportMoney.text(total)),
        rows.isEmpty()
            ? "No sales in this period."
            : "Billed "
                + ReportMoney.text(billed)
                + ", returned "
                + ReportMoney.text(returned)
                + ", net "
                + ReportMoney.text(total)
                + ". Return rows use the return date so this register bridges to GSTR-1.",
        kpis(kpi("Taxable", taxable), kpi("Tax", tax), kpi("Total", total)));
  }

  private static View purchaseRegister(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "GRN date", false, false),
            column("invoiceDate", "Invoice date", false, false),
            column("grn", "GRN", false, false),
            column("invoice", "Invoice no", false, false),
            column("supplier", "Supplier", false, false),
            column("gstin", "GSTIN", false, false),
            column("item", "Item", false, false),
            column("hsn", "HSN", false, false),
            column("qty", "Qty", false, true),
            column("free", "Free", false, true),
            column("gstRate", "GST %", false, false),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false),
            column("total", "Total", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal igst = ReportMoney.ZERO;
    BigDecimal total = ReportMoney.ZERO;
    int qty = 0;
    for (Purchase purchase : books.purchases()) {
      if (!inRange(purchase.on(), from, to)) {
        continue;
      }
      for (ReportBooks.PurchaseLine line : purchase.lines()) {
        PurchaseLines.Totals sums = PurchaseLines.of(PurchaseLines.bought(purchase, line));
        rows.add(
            cells(
                columns,
                ReportMoney.day(purchase.on()),
                ReportMoney.day(purchase.invoiceDate()),
                purchase.code(),
                purchase.invoiceNo(),
                purchase.supplier(),
                ReportMoney.dash(purchase.gstin()),
                itemName(books, line.productId(), line.productId()),
                hsn(books, line.productId()),
                line.qty(),
                line.freeQty(),
                line.gst() + "%",
                ReportMoney.text(sums.taxable()),
                ReportMoney.text(sums.cgst()),
                ReportMoney.text(sums.sgst()),
                ReportMoney.text(sums.igst()),
                ReportMoney.text(sums.tax()),
                ReportMoney.text(sums.total())));
        taxable = ReportMoney.money(taxable.add(sums.taxable()));
        tax = ReportMoney.money(tax.add(sums.tax()));
        igst = ReportMoney.money(igst.add(sums.igst()));
        total = ReportMoney.money(total.add(sums.total()));
        qty += line.qty();
      }
    }
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      Purchase purchase = purchaseOf(books, returned.purchaseCode());
      for (ReportBooks.PurchaseReturnLine line : returned.lines()) {
        ReportBooks.PurchaseLine source =
            purchase == null ? null : purchaseLine(purchase, line.position());
        if (source == null) {
          continue;
        }
        PurchaseLines.Totals sums =
            PurchaseLines.of(PurchaseLines.sentBack(returned.on(), line, purchase, source));
        rows.add(
            cells(
                columns,
                ReportMoney.day(returned.on()),
                ReportMoney.day(purchase.invoiceDate()),
                returned.code(),
                purchase.invoiceNo(),
                returned.supplier(),
                ReportMoney.dash(purchase.gstin()),
                itemName(books, source.productId(), source.productId()),
                hsn(books, source.productId()),
                -line.qty(),
                line.freeQty(),
                source.gst() + "%",
                ReportMoney.text(sums.taxable()),
                ReportMoney.text(sums.cgst()),
                ReportMoney.text(sums.sgst()),
                ReportMoney.text(sums.igst()),
                ReportMoney.text(sums.tax()),
                ReportMoney.text(sums.total())));
        taxable = ReportMoney.money(taxable.add(sums.taxable()));
        tax = ReportMoney.money(tax.add(sums.tax()));
        igst = ReportMoney.money(igst.add(sums.igst()));
        total = ReportMoney.money(total.add(sums.total()));
        qty -= line.qty();
      }
    }
    ReportMoney.Split sum = ReportMoney.split(taxable, tax, igst, total);
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                qty,
                "",
                "",
                ReportMoney.text(taxable),
                ReportMoney.text(sum.cgst()),
                ReportMoney.text(sum.sgst()),
                ReportMoney.text(sum.igst()),
                ReportMoney.text(tax),
                ReportMoney.text(total)),
        rows.isEmpty()
            ? "No purchases in this period."
            : "Match GSTIN and invoice number with GSTR-2A / 2B. Free qty is stock, not taxable. Period returns are included.",
        kpis(kpi("Taxable", taxable), kpi("ITC", tax), kpi("Total", total)));
  }

  private static View creditNotes(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("note", "Credit note", false, false),
            column("invoice", "Original invoice", false, false),
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("tender", "Tender", false, false),
            column("invoiceDate", "Original invoice date", false, false),
            column("qty", "Qty", false, true),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("amount", "Amount", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    BigDecimal taxable = ReportMoney.ZERO;
    int qty = 0;
    for (SaleReturn returned : books.saleReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      Bill bill = bill(books, returned.billId());
      int lineQty = 0;
      BigDecimal noteTaxable = ReportMoney.ZERO;
      BigDecimal noteTax = ReportMoney.ZERO;
      for (ReportBooks.ReturnLine line : returned.lines()) {
        lineQty += line.units();
        Line sold = bill == null ? null : lineOf(bill, line.billPosition());
        ReportMoney.Split split = ReportMoney.sale(line.amount(), sold == null ? 0 : sold.gst());
        noteTaxable = ReportMoney.money(noteTaxable.add(split.taxable()));
        noteTax = ReportMoney.money(noteTax.add(split.tax()));
      }
      ReportMoney.Split sum =
          ReportMoney.split(
              noteTaxable,
              noteTax,
              SaleLines.interstate(bill) ? noteTax : ReportMoney.ZERO,
              returned.amount());
      rows.add(
          cells(
              columns,
              ReportMoney.day(returned.on()),
              returned.code(),
              returned.billNumber(),
              ReportMoney.dash(returned.party()),
              ReportMoney.dash(returned.phone()),
              ReportMoney.mode("return"),
              bill == null ? "—" : ReportMoney.day(bill.soldOn()),
              lineQty,
              ReportMoney.text(noteTaxable),
              ReportMoney.text(sum.cgst()),
              ReportMoney.text(sum.sgst()),
              ReportMoney.text(sum.igst()),
              ReportMoney.text(returned.amount())));
      total = ReportMoney.money(total.add(returned.amount()));
      taxable = ReportMoney.money(taxable.add(noteTaxable));
      qty += lineQty;
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                "",
                "",
                "",
                "",
                "",
                qty,
                ReportMoney.text(taxable),
                "",
                "",
                "",
                ReportMoney.text(total)),
        rows.isEmpty() ? "No sale returns in this period." : null,
        kpis(kpi("Returned", total), kpi("Taxable", taxable), kpiCount("Notes", rows.size())));
  }

  private static View debitNotes(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("note", "Debit note", false, false),
            column("grn", "Original GRN", false, false),
            column("supplier", "Supplier", false, false),
            column("qty", "Qty", false, true),
            column("taxable", "Taxable", true, false),
            column("gst", "GST", true, false),
            column("amount", "Return total", true, false),
            column("ledger", "Ledger rupees", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    int qty = 0;
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      int lineQty = 0;
      for (ReportBooks.PurchaseReturnLine line : returned.lines()) {
        lineQty += line.qty();
      }
      rows.add(
          cells(
              columns,
              ReportMoney.day(returned.on()),
              returned.code(),
              returned.purchaseCode(),
              returned.supplier(),
              lineQty,
              ReportMoney.text(returned.taxable()),
              ReportMoney.text(returned.gst()),
              ReportMoney.text(returned.total()),
              ReportMoney.text(BigDecimal.valueOf(returned.ledger()))));
      total = ReportMoney.money(total.add(returned.total()));
      qty += lineQty;
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(columns, "TOTAL", "", "", "", qty, "", "", ReportMoney.text(total), ""),
        rows.isEmpty() ? "No purchase returns in this period." : null,
        kpis(kpi("Returned", total), kpiCount("Notes", rows.size())));
  }

  private static View payableOutstanding(ReportBooks books) {
    List<Column> columns =
        List.of(
            column("supplier", "Supplier", false, false),
            column("code", "Code", false, false),
            column("gstin", "GSTIN", false, false),
            column("phone", "Phone", false, false),
            column("outstanding", "Ledger rupees", true, false),
            column("paise", "Payable (paise)", true, false));
    List<ReportBooks.Supplier> suppliers = new ArrayList<>(books.suppliers());
    suppliers.sort(
        Comparator.comparingInt(ReportBooks.Supplier::outstandingRupees)
            .reversed()
            .thenComparing(ReportBooks.Supplier::name));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    for (ReportBooks.Supplier supplier : suppliers) {
      if (supplier.outstandingRupees() <= 0) {
        continue;
      }
      BigDecimal outstanding = BigDecimal.valueOf(supplier.outstandingRupees());
      BigDecimal paise = supplierPaise(books, supplier.name());
      rows.add(
          cells(
              columns,
              supplier.name(),
              supplier.code(),
              ReportMoney.dash(supplier.gstin()),
              ReportMoney.dash(supplier.phone()),
              ReportMoney.text(outstanding),
              ReportMoney.text(paise)));
      total = ReportMoney.money(total.add(outstanding));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", "", "", ReportMoney.text(total), ""),
        rows.isEmpty()
            ? "No supplier has an outstanding balance."
            : "Ledger rupees are HALF_UP rounded. Payable (paise) is GRN totals minus returns minus payments.",
        kpis(kpi("Payable", total), kpiCount("Suppliers", rows.size())));
  }

  private static List<SaleLines.Move> between(ReportBooks books, LocalDate from, LocalDate to) {
    List<SaleLines.Move> moves = new ArrayList<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        moves.add(move);
      }
    }
    return moves;
  }

  private static List<Move> purchased(ReportBooks books, LocalDate from, LocalDate to) {
    List<Move> moves = new ArrayList<>();
    for (Move move : PurchaseLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        moves.add(move);
      }
    }
    return moves;
  }

  public static BigDecimal udhaarOutstanding(ReportBooks books, LocalDate today) {
    return sumOpen(open(books, today));
  }

  public static BigDecimal patientOutstanding(ReportBooks books, LocalDate today) {
    return sumMatching(open(books, today), hospitalNumbers(books), false);
  }

  public static BigDecimal hospitalOutstanding(ReportBooks books, LocalDate today) {
    return sumMatching(open(books, today), hospitalNumbers(books), true);
  }

  private static BigDecimal sumOpen(List<Open> bills) {
    BigDecimal total = ReportMoney.ZERO;
    for (Open bill : bills) {
      total = ReportMoney.money(total.add(bill.outstanding()));
    }
    return total;
  }

  private static BigDecimal sumMatching(
      List<Open> bills, Set<String> hospitalBills, boolean hospitals) {
    BigDecimal total = ReportMoney.ZERO;
    for (Open bill : bills) {
      if (hospitalBills.contains(bill.number()) != hospitals) {
        continue;
      }
      total = ReportMoney.money(total.add(bill.outstanding()));
    }
    return total;
  }

  private static Set<String> hospitalNumbers(ReportBooks books) {
    Set<String> numbers = new HashSet<>();
    for (Bill bill : books.bills()) {
      if (BillRules.HOSPITAL.equals(bill.channel())) {
        numbers.add(bill.number());
      }
    }
    return numbers;
  }

  static List<Open> open(ReportBooks books, LocalDate today) {
    List<Charge> charges = new ArrayList<>();
    Map<String, ReportBooks.Udhaar> udhaar = new LinkedHashMap<>();
    for (ReportBooks.Udhaar bill : books.udhaar()) {
      udhaar.put(bill.number(), bill);
    }
    Map<UUID, BigDecimal> returnedByBill = new LinkedHashMap<>();
    for (SaleReturn returned : books.saleReturns()) {
      returnedByBill.merge(
          returned.billId(),
          returned.amount(),
          (left, right) -> ReportMoney.money(left.add(right)));
    }
    for (Bill bill : books.postedSales()) {
      ReportBooks.Udhaar credit = udhaar.get(bill.number());
      BigDecimal payable = credit == null ? bill.payable() : credit.payable();
      BigDecimal returned =
          credit == null
              ? returnedByBill.getOrDefault(bill.id(), ReportMoney.ZERO)
              : credit.returned();
      charges.add(
          new Charge(
              credit == null ? bill.tender() : ReportMoney.UDHAAR,
              bill.phone(),
              bill.party(),
              bill.number(),
              bill.soldOn(),
              payable,
              returned,
              bill.channel(),
              bill.hospitalId()));
    }
    Map<String, BigDecimal> repaid = new LinkedHashMap<>();
    for (Repayment repayment : books.repayments()) {
      repaid.merge(
          repayment.phone(),
          repayment.amount(),
          (left, right) -> ReportMoney.money(left.add(right)));
    }
    Map<UUID, BigDecimal> hospitalPaid = new LinkedHashMap<>();
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      hospitalPaid.merge(
          receipt.hospitalId(),
          receipt.amount(),
          (left, right) -> ReportMoney.money(left.add(right)));
    }
    return ReportMoney.udhaar(charges, repaid, hospitalPaid, today);
  }

  private static Map<String, Open> owed(ReportBooks books, LocalDate today) {
    Map<String, Open> rows = new LinkedHashMap<>();
    for (Open bill : open(books, today)) {
      Open prior = rows.get(bill.phone());
      BigDecimal outstanding =
          ReportMoney.money(
              (prior == null ? ReportMoney.ZERO : prior.outstanding()).add(bill.outstanding()));
      rows.put(
          bill.phone(),
          new Open(
              bill.phone(),
              bill.name(),
              bill.number(),
              outstanding,
              bill.ageDays(),
              bill.bucket()));
    }
    return rows;
  }

  private static Map<String, String> names(ReportBooks books) {
    Map<String, Instant> latest = new LinkedHashMap<>();
    Map<String, String> names = new LinkedHashMap<>();
    for (Bill bill : books.bills()) {
      Instant prior = latest.get(bill.phone());
      if (prior == null || bill.soldAt().isAfter(prior)) {
        latest.put(bill.phone(), bill.soldAt());
        names.put(bill.phone(), bill.party());
      }
    }
    return names;
  }

  private static String phoneKey(String phone) {
    if (phone == null || phone.isBlank()) {
      return "";
    }
    return phone;
  }

  private static String partyName(String phone, String name) {
    if (phone.isEmpty()) {
      return "Walk-in";
    }
    return name;
  }

  private static Ledger ledger(
      String phone, Map<String, String> names, Map<String, Open> owed, String fallback) {
    Open open = owed.get(phone);
    String resolved = names.get(phone);
    return new Ledger(
        phone,
        partyName(phone, resolved == null ? fallback : resolved),
        open == null ? ReportMoney.ZERO : open.outstanding());
  }

  private static Product product(ReportBooks books, String id) {
    for (Product product : books.products()) {
      if (product.id().equals(id)) {
        return product;
      }
    }
    return null;
  }

  private static String hsn(ReportBooks books, String productId) {
    Product product = product(books, productId);
    if (product == null) {
      return "—";
    }
    return ReportMoney.dash(product.hsn());
  }

  private static String category(ReportBooks books, String productId) {
    Product product = product(books, productId);
    if (product == null) {
      return "—";
    }
    return ReportMoney.dash(product.type());
  }

  private static String itemName(ReportBooks books, SaleLines.Move move) {
    return itemName(books, move.productId(), move.name());
  }

  private static String itemName(ReportBooks books, String productId, String fallback) {
    Product product = product(books, productId);
    String name = product == null ? null : product.name();
    if (name != null && !name.isBlank()) {
      return name;
    }
    if (!fallback.isBlank()) {
      return fallback;
    }
    return productId;
  }

  private static int units(Product product) {
    int total = 0;
    if (product == null) {
      return 0;
    }
    for (Batch batch : product.batches()) {
      if (batch.units() > 0) {
        total += batch.units();
      }
    }
    return total;
  }

  private static Batch earliest(Product product, boolean inStock) {
    Batch best = null;
    for (Batch batch : product.batches()) {
      if (inStock && batch.units() <= 0) {
        continue;
      }
      if (best == null || expiry(batch).compareTo(expiry(best)) < 0) {
        best = batch;
      }
    }
    return best;
  }

  private static YearMonth expiry(Batch batch) {
    try {
      return YearMonth.parse(batch.expiry());
    } catch (RuntimeException exception) {
      return YearMonth.of(1900, 1);
    }
  }

  private static boolean expired(String expiry, YearMonth today) {
    try {
      return YearMonth.parse(expiry).isBefore(today);
    } catch (RuntimeException exception) {
      return true;
    }
  }

  private static String toExpiry(String expiry, YearMonth today) {
    YearMonth month;
    try {
      month = YearMonth.parse(expiry);
    } catch (RuntimeException exception) {
      return "Expired";
    }
    if (month.isBefore(today)) {
      return "Expired";
    }
    int months =
        (month.getYear() - today.getYear()) * 12 + month.getMonthValue() - today.getMonthValue();
    return months + "mo";
  }

  private static String percent(BigDecimal profit, BigDecimal taxable) {
    if (taxable.signum() == 0) {
      return "0%";
    }
    return profit
            .multiply(new BigDecimal("100"))
            .divide(taxable, 0, RoundingMode.HALF_UP)
            .toPlainString()
        + "%";
  }

  private static boolean inRange(LocalDate day, LocalDate from, LocalDate to) {
    return !day.isBefore(from) && !day.isAfter(to);
  }

  private static List<Column> statement() {
    return List.of(
        column("particulars", "Particulars", false, false),
        column("amount", "Amount", true, false));
  }

  private static List<Column> gstColumns() {
    return List.of(
        column("slab", "GST slab", false, false),
        column("qty", "Qty", false, true),
        column("taxable", "Taxable", true, false),
        column("cgst", "CGST", true, false),
        column("sgst", "SGST", true, false),
        column("igst", "IGST", true, false),
        column("tax", "Total tax", true, false),
        column("total", "Total", true, false));
  }

  private static List<Column> hsnColumns() {
    List<Column> columns = new ArrayList<>();
    columns.add(column("hsn", "HSN", false, false));
    columns.addAll(gstColumns());
    return columns;
  }

  private static Map<String, Object> hsnTotal(List<Column> columns, Totals total) {
    return cells(
        columns,
        "TOTAL",
        "",
        total.qty(),
        ReportMoney.text(total.taxable()),
        ReportMoney.text(total.cgst()),
        ReportMoney.text(total.sgst()),
        ReportMoney.text(total.igst()),
        ReportMoney.text(total.tax()),
        ReportMoney.text(total.inclusive()));
  }

  private static Map<String, Object> slab(
      List<Column> columns, String label, PurchaseLines.Totals totals) {
    return cells(
        columns,
        label,
        totals.qty(),
        ReportMoney.text(totals.taxable()),
        ReportMoney.text(totals.cgst()),
        ReportMoney.text(totals.sgst()),
        ReportMoney.text(totals.igst()),
        ReportMoney.text(totals.tax()),
        ReportMoney.text(totals.total()));
  }

  private static Column column(String key, String label, boolean money, boolean num) {
    return new Column(key, label, money, num);
  }

  private static Map<String, Object> cells(List<Column> columns, Object... values) {
    Map<String, Object> row = new LinkedHashMap<>();
    for (int index = 0; index < columns.size(); index++) {
      row.put(columns.get(index).key(), values[index]);
    }
    return row;
  }

  private static View view(
      List<Column> columns,
      List<Map<String, Object>> rows,
      Map<String, Object> totals,
      String note) {
    return new View(columns, rows, totals, note, List.of());
  }

  private static View view(
      List<Column> columns,
      List<Map<String, Object>> rows,
      Map<String, Object> totals,
      String note,
      List<ReportSheet.Kpi> kpis) {
    return new View(columns, rows, totals, note, kpis);
  }

  private static List<ReportSheet.Kpi> kpis(ReportSheet.Kpi... items) {
    return List.of(items);
  }

  private static ReportSheet.Kpi kpi(String label, BigDecimal value) {
    return new ReportSheet.Kpi(label, ReportMoney.text(value), true);
  }

  private static ReportSheet.Kpi kpiCount(String label, int value) {
    return new ReportSheet.Kpi(label, String.valueOf(value), false);
  }

  private static void addCash(Map<String, CashAcc> groups, String mode, BigDecimal amount) {
    CashAcc acc = groups.computeIfAbsent(mode, ignored -> new CashAcc());
    acc.count++;
    acc.amount = ReportMoney.money(acc.amount.add(amount));
  }

  private static Map<String, BigDecimal> saleBuckets() {
    Map<String, BigDecimal> buckets = new LinkedHashMap<>();
    buckets.put("Cash sales", ReportMoney.ZERO);
    buckets.put("UPI sales", ReportMoney.ZERO);
    buckets.put("Card sales", ReportMoney.ZERO);
    buckets.put("Credit sales", ReportMoney.ZERO);
    buckets.put("Online sales", ReportMoney.ZERO);
    return buckets;
  }

  private static void addSale(Map<String, BigDecimal> buckets, String bucket, BigDecimal amount) {
    buckets.put(bucket, ReportMoney.money(buckets.get(bucket).add(amount)));
  }

  private static String saleBucket(String channel, String tender) {
    if (BillRules.ONLINE.equals(channel)) {
      return "Online sales";
    }
    if (ReportMoney.credit(tender) || BillRules.HOSPITAL.equals(channel)) {
      return "Credit sales";
    }
    if ("upi".equals(tender)) {
      return "UPI sales";
    }
    if ("card".equals(tender)) {
      return "Card sales";
    }
    return "Cash sales";
  }

  private static Bill bill(ReportBooks books, UUID id) {
    for (Bill bill : books.bills()) {
      if (bill.id().equals(id)) {
        return bill;
      }
    }
    return null;
  }

  private static Line lineOf(Bill bill, int position) {
    for (Line line : bill.lines()) {
      if (line.position() == position) {
        return line;
      }
    }
    return null;
  }

  private static Purchase purchaseOf(ReportBooks books, String code) {
    for (Purchase purchase : books.purchases()) {
      if (purchase.code().equals(code)) {
        return purchase;
      }
    }
    return null;
  }

  private static ReportBooks.PurchaseLine purchaseLine(Purchase purchase, int position) {
    for (ReportBooks.PurchaseLine line : purchase.lines()) {
      if (line.position() == position) {
        return line;
      }
    }
    return null;
  }

  private static String partyKey(ReportBooks books, Open bill) {
    for (Bill row : books.bills()) {
      if (row.number().equals(bill.number())
          && BillRules.HOSPITAL.equals(row.channel())
          && row.hospitalId() != null) {
        return "h:" + row.hospitalId();
      }
    }
    return bill.phone();
  }

  private static BigDecimal supplierPaise(ReportBooks books, String supplier) {
    BigDecimal total = ReportMoney.ZERO;
    for (Purchase purchase : books.purchases()) {
      if (!supplier.equals(purchase.supplier())) {
        continue;
      }
      for (ReportBooks.PurchaseLine line : purchase.lines()) {
        total =
            ReportMoney.money(
                total.add(PurchaseLines.of(PurchaseLines.bought(purchase, line)).total()));
      }
    }
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (supplier.equals(returned.supplier())) {
        total = ReportMoney.money(total.subtract(returned.total()));
      }
    }
    for (Payment payment : books.payments()) {
      if (supplier.equals(payment.party())) {
        total = ReportMoney.money(total.subtract(payment.amount()));
      }
    }
    return total.max(ReportMoney.ZERO);
  }

  private static String repayMode(String mode) {
    if ("cash".equals(mode)) {
      return "Cash repayments";
    }
    return ReportMoney.mode(mode);
  }

  private static String account(String mode) {
    String value = mode.toLowerCase(Locale.ROOT);
    if (value.contains("upi") || value.contains("card") || value.contains("bank")) {
      return "Bank";
    }
    return "Cash";
  }

  static String billedOn(ReportBooks books, String number) {
    for (Bill bill : books.bills()) {
      if (bill.number().equals(number)) {
        return ReportMoney.day(bill.soldOn());
      }
    }
    return "—";
  }

  private static String time(Instant instant, ZoneId zone) {
    return TIME.format(instant.atZone(zone));
  }

  private record Event(
      Instant at,
      String id,
      String when,
      String document,
      String type,
      String party,
      String phone,
      BigDecimal amount,
      String status,
      String actor) {
    Event(
        Instant at,
        String id,
        String when,
        String document,
        String type,
        String party,
        String phone,
        BigDecimal amount,
        String status) {
      this(at, id, when, document, type, party, phone, amount, status, "");
    }
  }

  private static final class CashAcc {
    private int count;
    private BigDecimal amount = ReportMoney.ZERO;
  }

  private static final class ExpenseAcc {
    private int count;
    private BigDecimal tax = ReportMoney.ZERO;
    private BigDecimal amount = ReportMoney.ZERO;
  }

  private static final class PartyAcc {
    private final String item;
    private final String party;
    private int qty;
    private BigDecimal value = ReportMoney.ZERO;

    private PartyAcc(String item, String party) {
      this.item = item;
      this.party = party;
    }
  }

  private static final class Flow {
    private final String name;
    private int soldQty;
    private int purchQty;
    private BigDecimal sold = ReportMoney.ZERO;
    private BigDecimal purch = ReportMoney.ZERO;

    private Flow(String name) {
      this.name = name;
    }
  }

  private static final class Ledger {
    private final String phone;
    private final String name;
    private int bills;
    private BigDecimal billed = ReportMoney.ZERO;
    private BigDecimal received = ReportMoney.ZERO;
    private final BigDecimal outstanding;

    private Ledger(String phone, String name, BigDecimal outstanding) {
      this.phone = phone;
      this.name = name;
      this.outstanding = outstanding;
    }
  }

  private record Due(String name, String phone, BigDecimal outstanding, int oldest) {}
}
