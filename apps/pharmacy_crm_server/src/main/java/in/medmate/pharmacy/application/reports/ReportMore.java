package in.medmate.pharmacy.application.reports;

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
import in.medmate.pharmacy.application.reports.ReportWorksheets.View;
import in.medmate.pharmacy.application.reports.SaleLines.Totals;
import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

final class ReportMore {

  ReportMore() {}

  static View build(
      String id, ReportBooks books, LocalDate from, LocalDate to, LocalDate today, ZoneId zone) {
    return switch (id) {
      case "cash-book" -> cashBook(books, from, to);
      case "gst-liability" -> gstLiability(books, from, to);
      case "gstr1-pack" -> gstr1Pack(books, from, to);
      case "expiry" -> expiry(books, today);
      case "stock-ledger" -> stockLedger(books, from, to);
      case "dead-stock" -> deadStock(books, today);
      case "supplier-ageing" -> supplierAgeing(books, today);
      case "credit-sales" -> creditSales(books, today);
      case "till" -> till(books, from, to);
      case "trading-pnl" -> tradingPnl(books, from, to);
      case "discount-analysis" -> discounts(books, from, to);
      case "hospital-split" -> hospitalSplit(books, from, to);
      case "purchase-hsn" -> purchaseHsn(books, from, to);
      case "hourly-sales" -> hourly(books, from, to, zone);
      case "doctor-sales" -> doctorSales(books, from, to);
      case "prescription-register" -> prescriptionRegister(books, from, to);
      default -> null;
    };
  }

  private static final String CASH_ONLY =
      "Only cash is counted here. UPI, card and bank are in the Cash and bank report. Riders collect"
          + " the cash of online orders for the platform.";

  /** Counter bills can also be paid on delivery, which is cash. */
  private static boolean cash(String mode) {
    return mode == null || "cash".equals(mode) || "cod".equals(mode);
  }

  private static View cashBook(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("document", "Document", false, false),
            column("type", "Type", false, false),
            column("in", "In", true, false),
            column("out", "Out", true, false),
            column("balance", "Balance", true, false));
    List<CashMove> moves = new ArrayList<>();
    for (Bill bill : books.postedSales()) {
      if (inRange(bill.soldOn(), from, to)
          && !BillRules.ONLINE.equals(bill.channel())
          && cash(bill.tender())) {
        moves.add(
            new CashMove(
                bill.soldOn(), bill.number(), "Sale collection", bill.paid(), ReportMoney.ZERO));
      }
    }
    for (SaleReturn returned : books.saleReturns()) {
      Bill bill = bill(books, returned.billId());
      boolean online = bill != null && BillRules.ONLINE.equals(bill.channel());
      // Money back on a settled credit bill leaves the till, because the bill has no other tender.
      if (inRange(returned.on(), from, to)
          && !online
          && returned.refunded().signum() > 0
          && (cash(returned.tender()) || ReportMoney.credit(returned.tender()))) {
        moves.add(
            new CashMove(
                returned.on(),
                returned.code(),
                "Sale refund",
                ReportMoney.ZERO,
                returned.refunded()));
      }
    }
    for (Repayment repayment : books.repayments()) {
      if (inRange(repayment.on(), from, to) && cash(repayment.mode())) {
        moves.add(
            new CashMove(
                repayment.on(),
                repayment.code(),
                "Credit collection",
                repayment.amount(),
                ReportMoney.ZERO));
      }
    }
    for (HospitalReceipt receipt : books.hospitalReceipts()) {
      if (inRange(receipt.on(), from, to) && cash(receipt.mode())) {
        moves.add(
            new CashMove(
                receipt.on(),
                receipt.code(),
                "Hospital collection",
                receipt.amount(),
                ReportMoney.ZERO));
      }
    }
    for (Expense expense : books.expenses()) {
      if (inRange(expense.spentOn(), from, to) && cash(expense.mode())) {
        moves.add(
            new CashMove(
                expense.spentOn(),
                expense.number(),
                "Expense",
                ReportMoney.ZERO,
                expense.amount()));
      }
    }
    for (Payment payment : books.payments()) {
      if (inRange(payment.on(), from, to) && cash(payment.mode())) {
        moves.add(
            new CashMove(
                payment.on(),
                payment.code(),
                "Supplier payment",
                ReportMoney.ZERO,
                payment.amount()));
      }
    }
    moves.sort(Comparator.comparing(CashMove::on).thenComparing(CashMove::document));
    BigDecimal opening = books.cashOpeningSet() ? books.cashOpening() : ReportMoney.ZERO;
    BigDecimal balance = opening;
    List<Map<String, Object>> rows = new ArrayList<>();
    rows.add(
        cells(
            columns,
            ReportMoney.day(from),
            books.cashOpeningSet() ? "OPEN" : "OPEN-UNSET",
            books.cashOpeningSet() ? "Opening cash" : "Opening cash not set",
            ReportMoney.text(opening),
            "",
            ReportMoney.text(opening)));
    BigDecimal in = ReportMoney.ZERO;
    BigDecimal out = ReportMoney.ZERO;
    for (CashMove move : moves) {
      balance = ReportMoney.money(balance.add(move.in()).subtract(move.out()));
      in = ReportMoney.money(in.add(move.in()));
      out = ReportMoney.money(out.add(move.out()));
      rows.add(
          cells(
              columns,
              ReportMoney.day(move.on()),
              move.document(),
              move.type(),
              ReportMoney.text(move.in()),
              ReportMoney.text(move.out()),
              ReportMoney.text(balance)));
    }
    return view(
        columns,
        rows,
        cells(
            columns,
            "CLOSE",
            "",
            "Closing cash",
            ReportMoney.text(in),
            ReportMoney.text(out),
            ReportMoney.text(balance)),
        books.cashOpeningSet()
            ? "Opening cash is the stored pharmacy count. " + CASH_ONLY
            : "Opening cash not set. Movements are shown from zero until a cash count is stored. "
                + CASH_ONLY,
        kpis(kpi("In", in), kpi("Out", out), kpi("Closing", balance)));
  }

  private static View gstLiability(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("line", "Line", false, false),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false));
    Totals outward = SaleLines.sum(between(books, from, to));
    PurchaseLines.Totals inward = PurchaseLines.sum(purchased(books, from, to));
    BigDecimal creditTaxable = ReportMoney.ZERO;
    BigDecimal creditTax = ReportMoney.ZERO;
    BigDecimal creditIgst = ReportMoney.ZERO;
    for (SaleReturn returned : books.saleReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      Bill bill = bill(books, returned.billId());
      for (ReportBooks.ReturnLine line : returned.lines()) {
        Line sold = bill == null ? null : lineOf(bill, line.billPosition());
        ReportMoney.Split split =
            ReportMoney.sale(
                line.amount(), sold == null ? 0 : sold.gst(), SaleLines.interstate(bill));
        creditTaxable = ReportMoney.money(creditTaxable.add(split.taxable()));
        creditTax = ReportMoney.money(creditTax.add(split.tax()));
        creditIgst = ReportMoney.money(creditIgst.add(split.igst()));
      }
    }
    BigDecimal debitTaxable = ReportMoney.ZERO;
    BigDecimal debitTax = ReportMoney.ZERO;
    BigDecimal debitIgst = ReportMoney.ZERO;
    Set<String> fromOtherStates = new HashSet<>();
    for (ReportBooks.Purchase purchase : books.purchases()) {
      if (purchase.interstate()) {
        fromOtherStates.add(purchase.code());
      }
    }
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (inRange(returned.on(), from, to)) {
        debitTaxable = ReportMoney.money(debitTaxable.add(returned.taxable()));
        debitTax = ReportMoney.money(debitTax.add(returned.gst()));
        if (fromOtherStates.contains(returned.purchaseCode())) {
          debitIgst = ReportMoney.money(debitIgst.add(returned.gst()));
        }
      }
    }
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
    BigDecimal netOutTax = ReportMoney.money(outward.tax());
    BigDecimal netItc = ReportMoney.money(inward.tax());
    BigDecimal net = ReportMoney.money(netOutTax.subtract(netItc));
    return view(
        columns,
        List.of(
            gstRow(
                columns,
                "Output GST (net of period returns)",
                outward.taxable(),
                outward.tax(),
                outward.igst()),
            gstRow(columns, "Credit notes in period", creditTaxable, creditTax, creditIgst),
            gstRow(
                columns,
                "Purchase ITC (net of period returns)",
                inward.taxable(),
                inward.tax(),
                inward.igst()),
            gstRow(columns, "Debit notes in period", debitTaxable, debitTax, debitIgst),
            gstRow(
                columns, "Expense GST (review only)", expenseTaxable, expenseTax, ReportMoney.ZERO),
            cells(
                columns,
                net.signum() >= 0 ? "Net GST payable" : "Net GST credit",
                "",
                "",
                "",
                "",
                ReportMoney.text(net.abs()))),
        null,
        ReportWorksheets.WORKING_PAPER
            + "Expense GST is review-only and is not claimed as ITC. IGST credit is used before CGST and SGST credit, so your CA splits the net amount.",
        kpis(
            kpi("Output GST", netOutTax),
            kpi("ITC", netItc),
            kpi(net.signum() >= 0 ? "Payable" : "Credit", net.abs())));
  }

  private static View gstr1Pack(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("section", "Section", false, false),
            column("hsn", "HSN / invoice", false, false),
            column("slab", "GST %", false, false),
            column("qty", "Qty", false, true),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false),
            column("total", "Total", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    Map<String, Bill> registered = new HashMap<>();
    for (Bill bill : books.bills()) {
      if (!bill.buyerGstin().isEmpty()) {
        registered.put(bill.number(), bill);
      }
    }
    Map<String, List<SaleLines.Move>> hsn = new TreeMap<>();
    Map<String, List<SaleLines.Move>> b2b = new TreeMap<>();
    Map<Integer, List<SaleLines.Move>> b2cs = new TreeMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      Bill buyer = registered.get(move.number());
      hsn.computeIfAbsent(
              hsnOf(books, move.productId())
                  + "\n"
                  + move.gst()
                  + "\n"
                  + (buyer != null && buyer.interstate()),
              ignored -> new ArrayList<>())
          .add(move);
      if (buyer == null) {
        b2cs.computeIfAbsent(move.gst(), ignored -> new ArrayList<>()).add(move);
      } else if (move.inclusive().signum() > 0) {
        b2b.computeIfAbsent(move.number() + "\n" + move.gst(), ignored -> new ArrayList<>())
            .add(move);
      }
    }
    for (Map.Entry<String, List<SaleLines.Move>> entry : hsn.entrySet()) {
      Totals totals = SaleLines.sum(entry.getValue());
      if (totals.qty() == 0 && totals.inclusive().signum() == 0) {
        continue;
      }
      String[] key = entry.getKey().split("\n");
      rows.add(pack(columns, "HSN", key[0], key[1] + "%", totals));
    }
    for (Map.Entry<String, List<SaleLines.Move>> entry : b2b.entrySet()) {
      String[] key = entry.getKey().split("\n");
      Bill bill = registered.get(key[0]);
      rows.add(
          pack(
              columns,
              "B2B",
              bill.number() + " · " + bill.buyerGstin(),
              key[1] + "%",
              SaleLines.sum(entry.getValue())));
    }
    for (Map.Entry<Integer, List<SaleLines.Move>> entry : b2cs.entrySet()) {
      Totals totals = SaleLines.sum(entry.getValue());
      if (totals.qty() == 0 && totals.inclusive().signum() == 0) {
        continue;
      }
      rows.add(pack(columns, "B2CS", "Unregistered buyers", entry.getKey() + "%", totals));
    }
    for (SaleReturn returned : books.saleReturns()) {
      if (!inRange(returned.on(), from, to)) {
        continue;
      }
      // Returns of unregistered buyers are already taken off in B2CS.
      Bill bill = registered.get(returned.billNumber());
      if (bill == null) {
        continue;
      }
      int qty = 0;
      BigDecimal taxable = ReportMoney.ZERO;
      BigDecimal tax = ReportMoney.ZERO;
      BigDecimal total = ReportMoney.ZERO;
      for (ReportBooks.ReturnLine line : returned.lines()) {
        qty += line.units();
        Line sold = lineOf(bill, line.billPosition());
        ReportMoney.Split split = ReportMoney.sale(line.amount(), sold == null ? 0 : sold.gst());
        taxable = ReportMoney.money(taxable.add(split.taxable()));
        tax = ReportMoney.money(tax.add(split.tax()));
        total = ReportMoney.money(total.add(split.total()));
      }
      ReportMoney.Split sum =
          ReportMoney.split(taxable, tax, bill.interstate() ? tax : ReportMoney.ZERO, total);
      rows.add(
          pack(
              columns,
              "CDNR",
              returned.billNumber() + " · " + bill.buyerGstin(),
              ReportMoney.day(bill.soldOn()),
              new Totals(
                  sum.taxable(),
                  sum.cgst(),
                  sum.sgst(),
                  sum.igst(),
                  sum.tax(),
                  sum.total(),
                  ReportMoney.ZERO,
                  qty)));
    }
    Totals total = SaleLines.sum(between(books, from, to));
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
                total.qty(),
                ReportMoney.text(total.taxable()),
                "",
                "",
                "",
                ReportMoney.text(total.tax()),
                ReportMoney.text(total.inclusive())),
        rows.isEmpty()
            ? "No outward supplies in this period."
            : ReportWorksheets.WORKING_PAPER
                + "HSN Table 12, B2B invoices with a buyer GSTIN, B2CS net of returns, and CDNR"
                + " credit notes for registered buyers.",
        kpis(kpi("Taxable", total.taxable()), kpi("Tax", total.tax())));
  }

  private static Map<String, Object> pack(
      List<Column> columns, String section, String label, String slab, Totals totals) {
    return cells(
        columns,
        section,
        label,
        slab,
        totals.qty(),
        ReportMoney.text(totals.taxable()),
        ReportMoney.text(totals.cgst()),
        ReportMoney.text(totals.sgst()),
        ReportMoney.text(totals.igst()),
        ReportMoney.text(totals.tax()),
        ReportMoney.text(totals.inclusive()));
  }

  private static View expiry(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("batch", "Batch", false, false),
            column("expiry", "Expiry", false, false),
            column("qty", "Qty", false, true),
            column("cost", "Cost", true, false),
            column("days", "Days", false, true),
            column("months", "Months", false, false),
            column("status", "Status", false, false));
    YearMonth month = YearMonth.from(today);
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal cost = ReportMoney.ZERO;
    int qty = 0;
    for (Product product : books.products()) {
      for (Batch batch : product.batches()) {
        if (batch.units() <= 0) {
          continue;
        }
        YearMonth expiry;
        try {
          expiry = YearMonth.parse(batch.expiry());
        } catch (RuntimeException exception) {
          expiry = month.minusMonths(1);
        }
        LocalDate last = expiry.atEndOfMonth();
        int days = (int) ChronoUnit.DAYS.between(today, last);
        int months =
            (expiry.getYear() - month.getYear()) * 12
                + expiry.getMonthValue()
                - month.getMonthValue();
        String status = expiry.isBefore(month) ? "Expired" : months <= 3 ? "Expiring" : "OK";
        BigDecimal value =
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
                batch.batchNo(),
                ReportMoney.dash(batch.expiry()),
                batch.units(),
                ReportMoney.text(value),
                days,
                months + "mo",
                status));
        qty += batch.units();
        cost = ReportMoney.money(cost.add(value));
      }
    }
    rows.sort(Comparator.comparingInt(row -> (Integer) row.get("days")));
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(columns, "TOTAL", "", "", qty, ReportMoney.text(cost), "", "", ""),
        rows.isEmpty()
            ? "No batches in stock."
            : "Qty includes loose units. Cost uses paid packs and paid loose only.",
        kpis(kpiCount("Batches", rows.size()), kpi("Stock cost", cost)));
  }

  private static View stockLedger(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("item", "Item", false, false),
            column("batch", "Batch", false, false),
            column("kind", "Kind", false, false),
            column("qty", "Qty", false, true),
            column("free", "Free", false, true),
            column("loosePaid", "Loose paid", false, true),
            column("looseFree", "Loose free", false, true),
            column("rate", "Rate", true, false),
            column("document", "Document", false, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (ReportBooks.Movement movement : books.movements()) {
      if (!inRange(movement.on(), from, to)) {
        continue;
      }
      rows.add(
          cells(
              columns,
              ReportMoney.day(movement.on()),
              itemName(books, movement.productId()),
              movement.batchNo(),
              movement.kind(),
              movement.qty(),
              movement.freeQty(),
              movement.loosePaidQty(),
              movement.looseFreeQty(),
              ReportMoney.text(movement.rate()),
              movement.documentCode()));
    }
    return view(
        columns,
        rows,
        null,
        rows.isEmpty()
            ? "No stock movements in this period."
            : "Each row is an inventory_movement posting.",
        kpis(kpiCount("Movements", rows.size())));
  }

  private static View deadStock(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("item", "Item", false, false),
            column("qty", "Qty", false, true),
            column("value", "Value", true, false),
            column("lastSold", "Last sold", false, false),
            column("idle", "Idle days", false, true),
            column("band", "Band", false, false));
    Map<String, LocalDate> last = new LinkedHashMap<>();
    for (Bill bill : books.bills()) {
      for (Line line : bill.lines()) {
        LocalDate previous = last.get(line.productId());
        if (previous == null || bill.soldOn().isAfter(previous)) {
          last.put(line.productId(), bill.soldOn());
        }
      }
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal value = ReportMoney.ZERO;
    for (Product product : books.products()) {
      int qty = 0;
      BigDecimal cost = ReportMoney.ZERO;
      for (Batch batch : product.batches()) {
        qty += batch.units();
        cost =
            ReportMoney.money(
                cost.add(
                    ReportMoney.stockValue(
                        batch.paidQty(),
                        batch.rate(),
                        batch.looseQty(),
                        batch.loosePaid(),
                        batch.unitsPerPack())));
      }
      if (qty <= 0) {
        continue;
      }
      LocalDate sold = last.get(product.id());
      int idle = sold == null ? 9999 : ReportMoney.age(sold, today);
      if (idle < 90) {
        continue;
      }
      rows.add(
          cells(
              columns,
              product.name(),
              qty,
              ReportMoney.text(cost),
              sold == null ? "Never" : ReportMoney.day(sold),
              idle,
              idle >= 180 ? "180+" : "90–179"));
      value = ReportMoney.money(value.add(cost));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", ReportMoney.text(value), "", "", ""),
        rows.isEmpty() ? "No dead or slow stock." : "On-hand items with no sale in 90 or 180 days.",
        kpis(kpiCount("Items", rows.size()), kpi("Value", value)));
  }

  private static View supplierAgeing(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("supplier", "Supplier", false, false),
            column("grn", "GRN", false, false),
            column("date", "GRN date", false, false),
            column("outstanding", "Outstanding", true, false),
            column("age", "Age (days)", false, true),
            column("bucket", "Bucket", false, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    for (Purchase purchase : books.purchases()) {
      BigDecimal billed = ReportMoney.ZERO;
      for (ReportBooks.PurchaseLine line : purchase.lines()) {
        billed =
            ReportMoney.money(
                billed.add(PurchaseLines.of(PurchaseLines.bought(purchase, line)).total()));
      }
      for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
        if (purchase.code().equals(returned.purchaseCode())) {
          billed = ReportMoney.money(billed.subtract(returned.total()));
        }
      }
      if (billed.signum() <= 0) {
        continue;
      }
      int age = ReportMoney.age(purchase.on(), today);
      rows.add(
          cells(
              columns,
              purchase.supplier(),
              purchase.code(),
              ReportMoney.day(purchase.on()),
              ReportMoney.text(billed),
              age,
              ReportMoney.bucket(age)));
      total = ReportMoney.money(total.add(billed));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", "", ReportMoney.text(total), "", ""),
        rows.isEmpty()
            ? "No supplier GRN balances."
            : "GRN totals minus returns, aged by GRN date. Supplier payments are not allocated to a GRN.",
        kpis(kpi("GRN outstanding", total), kpiCount("GRNs", rows.size())));
  }

  private static View creditSales(ReportBooks books, LocalDate today) {
    List<Column> columns =
        List.of(
            column("invoice", "Invoice", false, false),
            column("date", "Date", false, false),
            column("party", "Party", false, false),
            column("phone", "Phone", false, false),
            column("tender", "Tender", false, false),
            column("payable", "Payable", true, false),
            column("paid", "Paid", true, false),
            column("outstanding", "Outstanding", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    Map<String, Bill> bills = new HashMap<>();
    books.postedSales().forEach(bill -> bills.put(bill.number(), bill));
    // Payments are not tied to one bill, so the oldest bill is settled first.
    for (ReportMoney.Open open : ReportWorksheets.open(books, today)) {
      Bill bill = bills.get(open.number());
      BigDecimal left = open.outstanding();
      rows.add(
          cells(
              columns,
              bill.number(),
              ReportMoney.day(bill.soldOn()),
              bill.party(),
              ReportMoney.dash(bill.phone()),
              ReportMoney.mode(bill.tender()),
              ReportMoney.text(bill.payable()),
              ReportMoney.text(bill.payable().subtract(left)),
              ReportMoney.text(left)));
      total = ReportMoney.money(total.add(left));
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(columns, "TOTAL", "", "", "", "", "", "", ReportMoney.text(total)),
        rows.isEmpty()
            ? "No unpaid or partial bills."
            : "Unpaid and partial bills. Payments and returns lower the oldest bill of a party first.",
        kpis(kpi("Outstanding", total), kpiCount("Bills", rows.size())));
  }

  private static View till(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("tender", "Tender", false, false),
            column("bills", "Bills", false, true),
            column("collected", "Collected", true, false));
    Map<String, TillAcc> groups = new TreeMap<>();
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      String key = bill.soldOn() + "\n" + bill.tender();
      TillAcc acc = groups.computeIfAbsent(key, ignored -> new TillAcc());
      acc.count++;
      acc.amount = ReportMoney.money(acc.amount.add(bill.paid()));
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal total = ReportMoney.ZERO;
    int bills = 0;
    for (Map.Entry<String, TillAcc> entry : groups.entrySet()) {
      int split = entry.getKey().indexOf('\n');
      rows.add(
          cells(
              columns,
              ReportMoney.day(LocalDate.parse(entry.getKey().substring(0, split))),
              ReportMoney.mode(entry.getKey().substring(split + 1)),
              entry.getValue().count,
              ReportMoney.text(entry.getValue().amount)));
      total = ReportMoney.money(total.add(entry.getValue().amount));
      bills += entry.getValue().count;
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", "", bills, ReportMoney.text(total)),
        rows.isEmpty()
            ? "No till collections in this period."
            : "Sale paid amounts by day and tender. COD is its own mode.",
        kpis(kpi("Collected", total), kpiCount("Bills", bills)));
  }

  private static View tradingPnl(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("particulars", "Particulars", false, false),
            column("amount", "Amount", true, false));
    Totals sales = SaleLines.sum(between(books, from, to));
    PurchaseLines.Totals purchases = PurchaseLines.sum(purchased(books, from, to));
    BigDecimal closing = ReportMoney.ZERO;
    for (Product product : books.products()) {
      for (Batch batch : product.batches()) {
        closing =
            ReportMoney.money(
                closing.add(
                    ReportMoney.stockValue(
                        batch.paidQty(),
                        batch.rate(),
                        batch.looseQty(),
                        batch.loosePaid(),
                        batch.unitsPerPack())));
      }
    }
    BigDecimal opening = ReportMoney.money(closing.add(sales.cogs()).subtract(purchases.taxable()));
    BigDecimal gross = ReportMoney.money(sales.taxable().subtract(sales.cogs()));
    return view(
        columns,
        List.of(
            cells(columns, "Opening stock (reconstructed)", ReportMoney.text(opening)),
            cells(columns, "Purchases (taxable)", ReportMoney.text(purchases.taxable())),
            cells(columns, "Closing stock (as of today)", ReportMoney.text(closing)),
            cells(columns, "COGS", ReportMoney.text(sales.cogs())),
            cells(columns, "Taxable sales", ReportMoney.text(sales.taxable())),
            cells(columns, "Gross profit", ReportMoney.text(gross))),
        null,
        "Management trading account. Closing stock is current paid-qty valuation. Opening stock is reconstructed as closing + COGS − purchases.",
        kpis(
            kpi("Taxable sales", sales.taxable()),
            kpi("Gross profit", gross),
            kpi("Closing stock", closing)));
  }

  private static View discounts(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("invoice", "Invoice", false, false),
            column("item", "Item", false, false),
            column("offer", "Offer", false, false),
            column("lineDiscount", "Line discount", true, false),
            column("billDiscount", "Bill extra discount", true, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    BigDecimal lineTotal = ReportMoney.ZERO;
    BigDecimal billTotal = ReportMoney.ZERO;
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      billTotal = ReportMoney.money(billTotal.add(bill.discount()));
      for (Line line : bill.lines()) {
        if (line.discount().signum() == 0
            && (line.offerId() == null || line.offerId().isBlank())
            && bill.discount().signum() == 0) {
          continue;
        }
        rows.add(
            cells(
                columns,
                bill.number(),
                line.name(),
                ReportMoney.dash(line.offerId()),
                ReportMoney.text(line.discount()),
                ReportMoney.text(bill.discount())));
        lineTotal = ReportMoney.money(lineTotal.add(line.discount()));
      }
    }
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns, "TOTAL", "", "", ReportMoney.text(lineTotal), ReportMoney.text(billTotal)),
        rows.isEmpty()
            ? "No discounts in this period."
            : "Line discounts, offer ids, and header extra discount.",
        kpis(kpi("Line discount", lineTotal), kpi("Bill discount", billTotal)));
  }

  private static View hospitalSplit(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("channel", "Channel", false, false),
            column("bills", "Bills", false, true),
            column("taxable", "Taxable", true, false),
            column("cogs", "COGS", true, false),
            column("profit", "Profit", true, false),
            column("outstanding", "Outstanding", true, false));
    Map<String, SplitAcc> groups = new LinkedHashMap<>();
    groups.put("retail", new SplitAcc());
    groups.put("hospital", new SplitAcc());
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      SplitAcc acc = groups.get(hospital(bill.channel()) ? "hospital" : "retail");
      acc.bills++;
      acc.outstanding =
          ReportMoney.money(
              acc.outstanding.add(bill.payable().subtract(bill.paid()).max(ReportMoney.ZERO)));
    }
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      SplitAcc acc = groups.get(hospital(move.channel()) ? "hospital" : "retail");
      Totals one = SaleLines.of(move);
      acc.taxable = ReportMoney.money(acc.taxable.add(one.taxable()));
      acc.cogs = ReportMoney.money(acc.cogs.add(one.cogs()));
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map.Entry<String, SplitAcc> entry : groups.entrySet()) {
      SplitAcc acc = entry.getValue();
      rows.add(
          cells(
              columns,
              entry.getKey(),
              acc.bills,
              ReportMoney.text(acc.taxable),
              ReportMoney.text(acc.cogs),
              ReportMoney.text(ReportMoney.money(acc.taxable.subtract(acc.cogs))),
              ReportMoney.text(acc.outstanding)));
    }
    return view(
        columns,
        rows,
        null,
        "Hospital vs retail split. Profit is taxable sales minus COGS.",
        kpis(
            kpi("Retail taxable", groups.get("retail").taxable),
            kpi("Hospital taxable", groups.get("hospital").taxable)));
  }

  private static View purchaseHsn(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("hsn", "HSN", false, false),
            column("slab", "GST %", false, false),
            column("qty", "Qty", false, true),
            column("taxable", "Taxable", true, false),
            column("cgst", "CGST", true, false),
            column("sgst", "SGST", true, false),
            column("igst", "IGST", true, false),
            column("tax", "Tax", true, false),
            column("total", "Total", true, false));
    Map<String, List<PurchaseLines.Move>> groups = new TreeMap<>();
    for (PurchaseLines.Move move : PurchaseLines.moves(books)) {
      if (!inRange(move.day(), from, to)) {
        continue;
      }
      groups
          .computeIfAbsent(
              hsnOf(books, move.productId()) + "\n" + move.gst(), ignored -> new ArrayList<>())
          .add(move);
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    List<PurchaseLines.Move> all = new ArrayList<>();
    for (Map.Entry<String, List<PurchaseLines.Move>> entry : groups.entrySet()) {
      PurchaseLines.Totals totals = PurchaseLines.sum(entry.getValue());
      if (totals.qty() == 0) {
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
              ReportMoney.text(totals.total())));
      all.addAll(entry.getValue());
    }
    PurchaseLines.Totals total = PurchaseLines.sum(all);
    return view(
        columns,
        rows,
        rows.isEmpty()
            ? null
            : cells(
                columns,
                "TOTAL",
                "",
                total.qty(),
                ReportMoney.text(total.taxable()),
                ReportMoney.text(total.cgst()),
                ReportMoney.text(total.sgst()),
                ReportMoney.text(total.igst()),
                ReportMoney.text(total.tax()),
                ReportMoney.text(total.total())),
        rows.isEmpty()
            ? "No inward supplies in this period."
            : "Purchase HSN summary, net of period returns.",
        kpis(kpi("Taxable", total.taxable()), kpi("ITC", total.tax())));
  }

  private static View hourly(ReportBooks books, LocalDate from, LocalDate to, ZoneId zone) {
    List<Column> columns =
        List.of(
            column("hour", "Hour", false, false),
            column("bills", "Bills", false, true),
            column("billed", "Billed", true, false),
            column("collected", "Collected", true, false));
    int[] count = new int[24];
    BigDecimal[] billed = new BigDecimal[24];
    BigDecimal[] collected = new BigDecimal[24];
    for (int hour = 0; hour < 24; hour++) {
      billed[hour] = ReportMoney.ZERO;
      collected[hour] = ReportMoney.ZERO;
    }
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      int hour = bill.soldAt().atZone(zone).getHour();
      count[hour]++;
      billed[hour] = ReportMoney.money(billed[hour].add(bill.payable()));
      collected[hour] = ReportMoney.money(collected[hour].add(bill.paid()));
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    int bills = 0;
    BigDecimal total = ReportMoney.ZERO;
    for (int hour = 0; hour < 24; hour++) {
      if (count[hour] == 0) {
        continue;
      }
      rows.add(
          cells(
              columns,
              "%02d:00".formatted(hour),
              count[hour],
              ReportMoney.text(billed[hour]),
              ReportMoney.text(collected[hour])));
      bills += count[hour];
      total = ReportMoney.money(total.add(billed[hour]));
    }
    return view(
        columns,
        rows,
        rows.isEmpty() ? null : cells(columns, "TOTAL", bills, ReportMoney.text(total), ""),
        rows.isEmpty() ? "No sales in this period." : "Hour of bill.sold_at in Asia/Kolkata.",
        kpis(kpiCount("Bills", bills), kpi("Billed", total)));
  }

  private static View doctorSales(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("doctor", "Doctor / Rx", false, false),
            column("bills", "Bills", false, true),
            column("billed", "Billed", true, false),
            column("taxable", "Taxable", true, false));
    Map<String, SplitAcc> groups = new TreeMap<>();
    Map<String, BigDecimal> taxableByBill = new LinkedHashMap<>();
    for (SaleLines.Move move : SaleLines.moves(books)) {
      if (!inRange(move.day(), from, to) || move.inclusive().signum() < 0) {
        continue;
      }
      taxableByBill.merge(
          move.number(),
          SaleLines.of(move).taxable(),
          (left, right) -> ReportMoney.money(left.add(right)));
    }
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      String doctor =
          bill.prescribedBy() == null || bill.prescribedBy().isBlank()
              ? "No Rx"
              : bill.prescribedBy();
      SplitAcc acc = groups.computeIfAbsent(doctor, ignored -> new SplitAcc());
      acc.bills++;
      acc.outstanding = ReportMoney.money(acc.outstanding.add(bill.payable()));
      acc.taxable =
          ReportMoney.money(
              acc.taxable.add(taxableByBill.getOrDefault(bill.number(), ReportMoney.ZERO)));
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map.Entry<String, SplitAcc> entry : groups.entrySet()) {
      rows.add(
          cells(
              columns,
              entry.getKey(),
              entry.getValue().bills,
              ReportMoney.text(entry.getValue().outstanding),
              ReportMoney.text(entry.getValue().taxable)));
    }
    return view(
        columns,
        rows,
        null,
        rows.isEmpty() ? "No sales in this period." : "Grouped by bill.prescribed_by.",
        kpis(kpiCount("Doctors", rows.size())));
  }

  private static View prescriptionRegister(ReportBooks books, LocalDate from, LocalDate to) {
    List<Column> columns =
        List.of(
            column("date", "Date", false, false),
            column("bill", "Bill", false, false),
            column("patient", "Patient", false, false),
            column("phone", "Phone", false, false),
            column("medicine", "Medicine", false, false),
            column("batch", "Batch", false, false),
            column("packs", "Packs", false, true),
            column("loose", "Loose", false, true),
            column("returnedPacks", "Returned packs", false, true),
            column("returnedLoose", "Returned loose", false, true),
            column("doctor", "Doctor", false, false),
            column("prescription", "Prescription", false, false));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Bill bill : books.postedSales()) {
      if (!inRange(bill.soldOn(), from, to)) {
        continue;
      }
      for (ReportBooks.Line line : bill.lines()) {
        if (!line.prescription()) {
          continue;
        }
        rows.add(
            cells(
                columns,
                bill.soldOn().toString(),
                bill.number(),
                bill.party(),
                bill.phone(),
                line.name(),
                line.batchNo(),
                line.qty(),
                line.looseQty(),
                line.returnedQty(),
                line.returnedLooseQty(),
                bill.prescribedBy(),
                bill.prescriptionNumber()));
      }
    }
    return view(
        columns,
        rows,
        null,
        rows.isEmpty()
            ? "No prescription medicines sold in this period."
            : "All medicines marked as prescription only. The drug schedule (H, H1, X) is not stored,"
                + " so ask your pharmacist whether this meets the register rules.",
        kpis(kpiCount("Entries", rows.size())));
  }

  private static Map<String, Object> gstRow(
      List<Column> columns, String line, BigDecimal taxable, BigDecimal tax, BigDecimal igst) {
    ReportMoney.Split split = ReportMoney.split(taxable, tax, igst, ReportMoney.ZERO);
    return cells(
        columns,
        line,
        ReportMoney.text(taxable),
        ReportMoney.text(split.cgst()),
        ReportMoney.text(split.sgst()),
        ReportMoney.text(split.igst()),
        ReportMoney.text(tax));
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

  private static List<PurchaseLines.Move> purchased(
      ReportBooks books, LocalDate from, LocalDate to) {
    List<PurchaseLines.Move> moves = new ArrayList<>();
    for (PurchaseLines.Move move : PurchaseLines.moves(books)) {
      if (inRange(move.day(), from, to)) {
        moves.add(move);
      }
    }
    return moves;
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

  private static String hsnOf(ReportBooks books, String productId) {
    for (Product product : books.products()) {
      if (product.id().equals(productId) && product.hsn() != null && !product.hsn().isBlank()) {
        return product.hsn();
      }
    }
    return "—";
  }

  private static String itemName(ReportBooks books, String productId) {
    for (Product product : books.products()) {
      if (product.id().equals(productId)) {
        return product.name();
      }
    }
    return productId;
  }

  private static boolean hospital(String channel) {
    return channel != null && channel.toLowerCase().contains("hospital");
  }

  private static boolean inRange(LocalDate day, LocalDate from, LocalDate to) {
    return !day.isBefore(from) && !day.isAfter(to);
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

  private record CashMove(
      LocalDate on, String document, String type, BigDecimal in, BigDecimal out) {}

  private static final class TillAcc {
    private int count;
    private BigDecimal amount = ReportMoney.ZERO;
  }

  private static final class SplitAcc {
    private int bills;
    private BigDecimal taxable = ReportMoney.ZERO;
    private BigDecimal cogs = ReportMoney.ZERO;
    private BigDecimal outstanding = ReportMoney.ZERO;
  }
}
