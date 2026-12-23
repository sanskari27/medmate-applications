package in.medmate.pharmacy.application.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.application.reports.ReportSheet.Column;
import in.medmate.pharmacy.application.reports.ReportWorksheets.View;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportWorksheetsTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final LocalDate TODAY = LocalDate.of(2026, 11, 13);
  private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
  private static final LocalDate TO = LocalDate.of(2026, 11, 30);
  private static final UUID BILL_1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID BILL_2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID BILL_3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
  private static final UUID BILL_H = UUID.fromString("00000000-0000-0000-0000-00000000000a");

  @Test
  void novemberBooksMatchTheWorksheetRules() {
    new ReportWorksheets();
    new SaleLines();
    new PurchaseLines();
    new ReportMore();
    new ReportSlice();
    ReportBooks books = books();
    assertThat(ReportSlice.keep(books, "hospital", null, null, null).bills()).isEmpty();
    assertThat(ReportSlice.keep(books, null, "cash", null, null).bills()).isNotEmpty();
    assertThat(ReportSlice.keep(books, null, null, "med-a", "Ada").bills()).hasSize(1);
    ReportBooks onlyReturns = ReportSlice.keep(books, null, "return", null, null);
    assertThat(onlyReturns.returnsOnly()).isTrue();
    assertThat(onlyReturns.postedSales()).isEmpty();
    assertThat(onlyReturns.saleReturns()).isNotEmpty();
    assertThat(
            build(
                    "sales-register",
                    onlyReturns,
                    LocalDate.of(2026, 12, 1),
                    LocalDate.of(2026, 12, 31))
                .rows())
        .isNotEmpty()
        .allMatch(row -> "Return".equals(row.get("tender")));
    View gstr1 = build("gstr1", books);
    assertThat(gstr1.rows()).hasSize(1);
    assertThat(gstr1.rows().get(0))
        .containsEntry("hsn", "300490")
        .containsEntry("slab", "18%")
        .containsEntry("qty", 3)
        .containsEntry("taxable", "300.00")
        .containsEntry("cgst", "27.00")
        .containsEntry("sgst", "27.00")
        .containsEntry("tax", "54.00")
        .containsEntry("total", "354.00");
    assertThat(gstr1.totals()).containsEntry("hsn", "TOTAL").containsEntry("total", "354.00");

    View later = build("gstr1", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(later.rows().get(0)).containsEntry("qty", -1).containsEntry("total", "-118.00");

    View gstr2 = build("gstr2", books);
    assertThat(gstr2.rows()).hasSize(1);
    assertThat(gstr2.rows().get(0))
        .containsEntry("slab", "12%")
        .containsEntry("qty", 10)
        .containsEntry("taxable", "100.00")
        .containsEntry("tax", "12.00")
        .containsEntry("total", "112.00");
    View gstr2Later = build("gstr2", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(gstr2Later.rows().get(0)).containsEntry("qty", -4).containsEntry("total", "-44.80");

    View net = build("gstr3b", books);
    assertThat(net.rows().get(0)).containsEntry("taxable", "300.00").containsEntry("tax", "54.00");
    assertThat(net.rows().get(1)).containsEntry("taxable", "100.00").containsEntry("tax", "12.00");
    assertThat(net.totals())
        .containsEntry("description", "Net GST payable")
        .containsEntry("tax", "42.00");
    View credit = build("gstr3b", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(credit.totals())
        .containsEntry("description", "Net GST credit")
        .containsEntry("tax", "13.20");

    View pnl = build("pnl", books);
    assertThat(amounts(pnl))
        .containsExactly(
            "354.00", "0.00", "0.00", "300.00", "54.00", "140.00", "160.00", "118.00", "42.00");
    assertThat(pnl.note()).contains("COGS uses the sold batch rate.");

    View sales = build("sales-summary", books);
    assertThat(sales.rows().get(0))
        .containsEntry("particulars", "Cash sales")
        .containsEntry("amount", "236.00");
    assertThat(sales.rows().get(1)).containsEntry("particulars", "UPI sales");
    assertThat(sales.rows().get(2)).containsEntry("particulars", "Card sales");
    assertThat(sales.rows().get(3))
        .containsEntry("particulars", "Credit sales")
        .containsEntry("amount", "118.00");
    assertThat(sales.rows().get(4)).containsEntry("particulars", "Online sales");
    assertThat(sales.rows().get(5))
        .containsEntry("particulars", "Total sales")
        .containsEntry("amount", "354.00");
    assertThat(sales.note()).isEqualTo("2 bills · 3 units");
    ReportBooks split =
        new ReportBooks(
            List.of(
                tenderBill("INV-U", "upi", "counter", "50.00"),
                tenderBill("INV-C", "card", "counter", "40.00"),
                tenderBill("INV-O", "upi", "online", "30.00"),
                tenderBill("INV-H", "hospital", "hospital", "20.00"),
                tenderBill("INV-D", "cod", "counter", "10.00")),
            List.of(
                new ReportBooks.SaleReturn(
                    UUID.fromString("00000000-0000-0000-0000-0000000000c1"),
                    "RET-U",
                    "INV-U",
                    "Ada",
                    "9",
                    "upi",
                    at("2026-11-03"),
                    LocalDate.parse("2026-11-03"),
                    new BigDecimal("10.00"),
                    List.of()),
                new ReportBooks.SaleReturn(
                    UUID.fromString("00000000-0000-0000-0000-0000000000c9"),
                    "RET-X",
                    "NONE",
                    "Ghost",
                    "8",
                    "card",
                    at("2026-11-03"),
                    LocalDate.parse("2026-11-03"),
                    new BigDecimal("5.00"),
                    List.of())),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    View splitSales = build("sales-summary", split);
    assertThat(splitSales.rows().get(0)).containsEntry("amount", "10.00");
    assertThat(splitSales.rows().get(1)).containsEntry("amount", "40.00");
    assertThat(splitSales.rows().get(2)).containsEntry("amount", "35.00");
    assertThat(splitSales.rows().get(3)).containsEntry("amount", "20.00");
    assertThat(splitSales.rows().get(4)).containsEntry("amount", "30.00");
    View splitCash = build("cash-bank", split);
    assertThat(splitCash.rows())
        .anyMatch(
            row -> "Online sales".equals(row.get("mode")) && "30.00".equals(row.get("collected")));
    assertThat(splitCash.rows())
        .anyMatch(
            row ->
                "Sale return · UPI sales".equals(row.get("mode"))
                    && "10.00".equals(row.get("collected")));
    assertThat(splitCash.rows())
        .anyMatch(row -> "Sale return · Card sales".equals(row.get("mode")));

    View profit = build("bill-wise-profit", books);
    assertThat(profit.rows()).hasSize(2);
    assertThat(profit.rows().get(0))
        .containsEntry("invoice", "INV-1")
        .containsEntry("date", "02 Nov 2026")
        .containsEntry("sale", "100.00")
        .containsEntry("cogs", "50.00")
        .containsEntry("profit", "50.00")
        .containsEntry("margin", "50%");
    assertThat(profit.rows().get(1))
        .containsEntry("invoice", "INV-3")
        .containsEntry("margin", "60%");

    View cash = build("cash-bank", books);
    assertThat(cash.rows())
        .anyMatch(
            row ->
                "Cash sales".equals(row.get("mode"))
                    && Integer.valueOf(1).equals(row.get("bills"))
                    && "236.00".equals(row.get("collected")));
    assertThat(cash.rows()).anyMatch(row -> "UPI sales".equals(row.get("mode")));
    assertThat(cash.rows()).anyMatch(row -> "Card sales".equals(row.get("mode")));
    assertThat(cash.rows()).anyMatch(row -> "Online sales".equals(row.get("mode")));
    assertThat(cash.rows())
        .anyMatch(row -> "UPI".equals(row.get("mode")) && "50.00".equals(row.get("collected")));
    assertThat(cash.totals()).containsEntry("mode", "NET");
    LocalDate laterFrom = LocalDate.of(2026, 12, 1);
    LocalDate laterTo = LocalDate.of(2026, 12, 31);
    build("cash-bank", books, laterFrom, laterTo);
    build("pnl", books, laterFrom, laterTo);
    build("audit-trail", books, laterFrom, laterTo);
    build("expense-category", books, laterFrom, laterTo);
    build("expense-transaction", books, laterFrom, laterTo);
    build("purchase-summary", books, laterFrom, laterTo);
    build("daybook", books, laterFrom, laterTo);
    build("gstr3b", books, laterFrom, laterTo);
    build("purchase-register", books, laterFrom, laterTo);
    View laterRegister = build("sales-register", books, laterFrom, laterTo);
    assertThat(laterRegister.rows())
        .anyMatch(
            row -> "RET-001".equals(row.get("invoice")) && "Return".equals(row.get("tender")));

    View daybook = build("daybook", books);
    assertThat(daybook.rows()).hasSize(6);
    assertThat(daybook.rows().get(0))
        .containsEntry("day", "02 Nov 26")
        .containsEntry("sales", "236.00")
        .containsEntry("flow", "236.00");
    assertThat(daybook.rows().get(1))
        .containsEntry("day", "03 Nov 26")
        .containsEntry("purchases", "112.00")
        .containsEntry("flow", "0.00");

    assertThat(build("expense-category", books).rows().get(0))
        .containsEntry("category", "Rent Expense")
        .containsEntry("taxable", "100.00")
        .containsEntry("gst", "18.00")
        .containsEntry("amount", "118.00");
    build("expense-category", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(build("expense-transaction", books).rows().get(0))
        .containsEntry("number", "EXP-1001")
        .containsEntry("mode", "Cash")
        .containsEntry("amount", "118.00");

    assertThat(build("purchase-summary", books).rows().get(0))
        .containsEntry("grn", "PUR-001")
        .containsEntry("supplier", "Bengaluru")
        .containsEntry("items", 1)
        .containsEntry("taxable", "100.00")
        .containsEntry("total", "112.00");

    assertThat(build("item-by-party", books).rows().get(0))
        .containsEntry("item", "Crocin")
        .containsEntry("party", "Ada")
        .containsEntry("qty", 2)
        .containsEntry("value", "200.00");
    assertThat(build("party-by-item", books).rows().get(0)).containsEntry("party", "Ada");
    assertThat(build("item-sales-purchase", books).rows().get(0))
        .containsEntry("soldQty", 3)
        .containsEntry("sold", "300.00")
        .containsEntry("purchQty", 10)
        .containsEntry("purch", "100.00")
        .containsEntry("stock", 5);
    assertThat(build("sales-category-wise", books).rows().get(0))
        .containsEntry("category", "Tablet")
        .containsEntry("taxable", "300.00");

    View low = build("low-stock", books);
    assertThat(low.rows()).extracting(row -> row.get("item")).containsExactly("Crocin", "Zinc");
    assertThat(low.rows().get(0)).containsEntry("status", "Low").containsEntry("stock", 5);
    assertThat(low.rows().get(1)).containsEntry("status", "Out of stock").containsEntry("stock", 0);

    View rates = build("rate-list", books);
    assertThat(rates.rows().get(0))
        .containsEntry("item", "Crocin")
        .containsEntry("pack", "10's")
        .containsEntry("gst", "18%")
        .containsEntry("mrp", "118.00")
        .containsEntry("sale", "112.00")
        .containsEntry("rack", "A1");
    assertThat(rates.rows())
        .anyMatch(row -> "Zinc".equals(row.get("item")) && "—".equals(row.get("gst")));

    View detail = build("stock-detail", books);
    assertThat(detail.rows().get(0))
        .containsEntry("item", "Crocin")
        .containsEntry("batch", "B1")
        .containsEntry("left", "7mo")
        .containsEntry("ptr", "999.00")
        .containsEntry("value", "4995.00");
    assertThat(detail.rows())
        .anyMatch(row -> "Old".equals(row.get("item")) && "Expired".equals(row.get("left")));

    View summary = build("stock-summary", books);
    assertThat(summary.rows())
        .anyMatch(row -> "Crocin".equals(row.get("item")) && "Low".equals(row.get("status")))
        .anyMatch(row -> "Old".equals(row.get("item")) && "Expired".equals(row.get("status")))
        .anyMatch(row -> "Ok".equals(row.get("item")) && "OK".equals(row.get("status")))
        .anyMatch(row -> "Zinc".equals(row.get("item")) && "Out".equals(row.get("status")));
    assertThat(summary.rows())
        .anyMatch(row -> "Crocin".equals(row.get("item")) && "4995.00".equals(row.get("value")));

    View ageing = build("receivable-ageing", books);
    assertThat(ageing.rows()).hasSize(2);
    assertThat(ageing.rows().get(0))
        .containsEntry("invoice", "INV-2")
        .containsEntry("outstanding", "68.00")
        .containsEntry("age", 43)
        .containsEntry("bucket", "31–60");
    assertThat(ageing.rows().get(1))
        .containsEntry("invoice", "INV-3")
        .containsEntry("bucket", "0–30");

    ReportBooks hospital = hospitalCredit();
    assertThat(ReportWorksheets.udhaarOutstanding(hospital, TODAY)).isEqualByComparingTo("110.00");
    assertThat(ReportWorksheets.patientOutstanding(hospital, TODAY)).isEqualByComparingTo("0.00");
    assertThat(ReportWorksheets.hospitalOutstanding(hospital, TODAY))
        .isEqualByComparingTo("110.00");
    View hospitalAgeing = build("receivable-ageing", hospital);
    assertThat(hospitalAgeing.rows()).hasSize(1);
    assertThat(hospitalAgeing.rows().get(0))
        .containsEntry("party", "City Hospital")
        .containsEntry("invoice", "INV-H")
        .containsEntry("outstanding", "110.00");
    View hospitalDue = build("party-outstanding", hospital);
    assertThat(hospitalDue.rows()).hasSize(1);
    assertThat(hospitalDue.rows().get(0))
        .containsEntry("party", "City Hospital")
        .containsEntry("phone", "9886098765")
        .containsEntry("outstanding", "110.00");
    View hospitalCash = build("cash-bank", hospital);
    assertThat(hospitalCash.rows())
        .anyMatch(
            row ->
                "Cash repayments".equals(row.get("mode")) && "50.00".equals(row.get("collected")));
    View hospitalLedger = build("party-ledger", hospital);
    assertThat(hospitalLedger.rows().get(0))
        .containsEntry("party", "City Hospital")
        .containsEntry("received", "50.00")
        .containsEntry("outstanding", "110.00");

    View due = build("party-outstanding", books);
    assertThat(due.rows()).hasSize(1);
    assertThat(due.rows().get(0))
        .containsEntry("party", "Beena")
        .containsEntry("phone", "9886011111")
        .containsEntry("outstanding", "186.00")
        .containsEntry("oldest", 43);

    View ledger = build("party-ledger", books);
    assertThat(ledger.rows().get(0))
        .containsEntry("party", "Ada")
        .containsEntry("billed", "236.00")
        .containsEntry("received", "236.00")
        .containsEntry("outstanding", "0.00");
    assertThat(ledger.rows().get(1))
        .containsEntry("party", "Beena")
        .containsEntry("bills", 1)
        .containsEntry("received", "50.00")
        .containsEntry("outstanding", "186.00");

    View audit = build("audit-trail", books);
    assertThat(audit.rows().get(0)).containsEntry("type", "Expense");
    assertThat(audit.columns().stream().map(Column::label)).contains("Actor");
    assertThat(audit.rows())
        .anyMatch(row -> "Sale".equals(row.get("type")) && "Udhaar".equals(row.get("status")));
    assertThat(audit.rows()).anyMatch(row -> "Distributor payment".equals(row.get("type")));

    View register = build("sales-register", books);
    assertThat(register.rows()).isNotEmpty();
    assertThat(build("cash-book", books).rows()).isNotEmpty();
    assertThat(build("gst-liability", books).rows()).hasSize(6);
    assertThat(build("gstr1-pack", books).rows()).isNotEmpty();
    assertThat(build("till", books).rows()).isNotEmpty();
    assertThat(build("trading-pnl", books).rows()).hasSize(6);
    assertThat(build("hospital-split", books).rows()).hasSize(2);
    assertThat(build("purchase-hsn", books).rows()).isNotEmpty();
    assertThat(build("hourly-sales", books).rows()).isNotEmpty();
    assertThat(build("doctor-sales", books).rows()).isNotEmpty();
    assertThat(build("prescription-register", books).rows()).isEmpty();
    assertThat(build("credit-sales", books).rows()).isNotEmpty();
    assertThat(build("supplier-ageing", books).rows()).isNotEmpty();
    assertThat(register.rows().get(0))
        .containsEntry("invoice", "INV-1")
        .containsEntry("item", "Crocin");
    View purchases = build("purchase-register", books);
    assertThat(purchases.rows().get(0))
        .containsEntry("grn", "PUR-001")
        .containsEntry("supplier", "Bengaluru")
        .containsEntry("invoice", "INV-9");
    assertThat(build("credit-notes", books).rows()).isEmpty();
    assertThat(build("debit-notes", books).rows()).isEmpty();
    assertThat(build("payable-outstanding", books).rows()).isEmpty();
    View laterCredit =
        build("credit-notes", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(laterCredit.rows().get(0))
        .containsEntry("note", "RET-001")
        .containsEntry("tender", "Return");
    View laterDebit =
        build("debit-notes", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(laterDebit.rows().get(0)).containsEntry("note", "RET-P");
    ReportBooks owed =
        new ReportBooks(
            books.bills(),
            books.saleReturns(),
            books.purchases(),
            books.purchaseReturns(),
            books.expenses(),
            books.repayments(),
            books.payments(),
            books.products(),
            books.offers(),
            books.udhaar(),
            books.hospitalReceipts(),
            List.of(
                new ReportBooks.Supplier("DST-001", "Bengaluru", "29ABCDE1234F1Z5", "999", 112),
                new ReportBooks.Supplier("DST-002", "Clear", "", "", 0)));
    View payable = build("payable-outstanding", owed);
    assertThat(payable.rows()).hasSize(1);
    assertThat(payable.rows().get(0))
        .containsEntry("supplier", "Bengaluru")
        .containsEntry("outstanding", "112.00");
    build("daybook", hospitalCredit());
    build("gstr3b", edges());
    build("cash-bank", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    build("cash-bank", hospitalCredit(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    build("daybook", hospitalCredit(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    ReportBooks hsnBooks =
        new ReportBooks(
            List.of(
                new ReportBooks.Bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000d1"),
                    "INV-HSN",
                    "Ada",
                    "9",
                    "hospital",
                    UUID.fromString("00000000-0000-0000-0000-0000000000d1"),
                    "cash",
                    at("2026-11-02"),
                    LocalDate.parse("2026-11-02"),
                    new BigDecimal("10.00"),
                    List.of(
                        new ReportBooks.Line(
                            0,
                            "med-a",
                            "Crocin",
                            1,
                            0,
                            0,
                            new BigDecimal("10.00"),
                            new BigDecimal("1.00"),
                            "300490",
                            "B1")))),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    assertThat(build("sales-register", hsnBooks).rows().get(0)).containsEntry("hsn", "300490");
    assertThat(build("sales-summary", hsnBooks).rows().get(3))
        .containsEntry("particulars", "Credit sales")
        .containsEntry("amount", "10.00");
    assertThat(ReportWorksheets.billedOn(ReportBooks.empty(), "MISSING")).isEqualTo("—");
  }

  @Test
  void blankPhonesAreOneWalkInParty() {
    ReportBooks books =
        new ReportBooks(
            List.of(
                bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000a1"),
                    "INV-W1",
                    "Ravi",
                    "",
                    "cash",
                    "2026-11-02",
                    "10.00",
                    line(0, "med-a", "Crocin", 1, 0, 0, "10.00", "1.00")),
                bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000a2"),
                    "INV-W2",
                    "Mina",
                    null,
                    "cash",
                    "2026-11-03",
                    "20.00",
                    line(0, "med-a", "Crocin", 2, 0, 0, "20.00", "1.00")),
                bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000a3"),
                    "INV-N",
                    "Ada",
                    "9886000001",
                    "cash",
                    "2026-11-04",
                    "5.00",
                    line(0, "med-b", "Zinc", 1, 0, 0, "5.00", "1.00"))),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());

    View ledger = build("party-ledger", books);
    assertThat(ledger.rows()).hasSize(2);
    assertThat(ledger.rows().get(0))
        .containsEntry("party", "Walk-in")
        .containsEntry("phone", "")
        .containsEntry("bills", 2)
        .containsEntry("billed", "30.00")
        .containsEntry("received", "30.00")
        .containsEntry("outstanding", "0.00");
    assertThat(ledger.rows().get(1))
        .containsEntry("party", "Ada")
        .containsEntry("phone", "9886000001");
    assertThat(build("party-outstanding", books).rows()).isEmpty();
    assertThat(build("receivable-ageing", books).rows()).isEmpty();

    View byParty = build("party-by-item", books);
    assertThat(byParty.rows())
        .anySatisfy(
            row ->
                assertThat(row)
                    .containsEntry("party", "Walk-in")
                    .containsEntry("item", "Crocin")
                    .containsEntry("qty", 3)
                    .containsEntry("value", "30.00"));
  }

  @Test
  void decemberReturnReversesNovemberSaleAndLooseFreeFeeStockStayHonest() {
    UUID billId = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    ReportBooks books =
        new ReportBooks(
            List.of(
                new ReportBooks.Bill(
                    billId,
                    "INV-NOV",
                    "Ada",
                    "9886012345",
                    "counter",
                    null,
                    "cash",
                    at("2026-11-20"),
                    LocalDate.parse("2026-11-20"),
                    new BigDecimal("128.00"),
                    new BigDecimal("128.00"),
                    List.of(
                        new ReportBooks.Line(
                            0,
                            "med-a",
                            "Crocin",
                            1,
                            1,
                            18,
                            new BigDecimal("118.00"),
                            new BigDecimal("50.00"),
                            "300490",
                            "B1",
                            0,
                            0,
                            10,
                            ReportMoney.ZERO,
                            "")),
                    new BigDecimal("10.00"),
                    ReportMoney.ZERO,
                    "",
                    null),
                new ReportBooks.Bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000e2"),
                    "INV-LOOSE",
                    "Ada",
                    "9886012345",
                    "counter",
                    null,
                    "cash",
                    at("2026-12-02"),
                    LocalDate.parse("2026-12-02"),
                    new BigDecimal("11.80"),
                    new BigDecimal("11.80"),
                    List.of(
                        new ReportBooks.Line(
                            0,
                            "med-a",
                            "Crocin",
                            0,
                            0,
                            18,
                            new BigDecimal("11.80"),
                            new BigDecimal("50.00"),
                            "300490",
                            "B1",
                            2,
                            0,
                            10,
                            ReportMoney.ZERO,
                            "")))),
            List.of(
                new ReportBooks.SaleReturn(
                    billId,
                    "RET-DEC",
                    "INV-NOV",
                    "Ada",
                    "9886012345",
                    "cash",
                    at("2026-12-03"),
                    LocalDate.parse("2026-12-03"),
                    new BigDecimal("118.00"),
                    List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("118.00"))))),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(
                product(
                    "med-a",
                    "Crocin",
                    "10's",
                    "Tablet",
                    20,
                    "A1",
                    "300490",
                    new ReportBooks.Batch(
                        "FREE",
                        "2027-06",
                        3,
                        new BigDecimal("539.00"),
                        new BigDecimal("118.00"),
                        18,
                        0,
                        0,
                        false,
                        10),
                    new ReportBooks.Batch(
                        "LOOSE",
                        "2027-06",
                        0,
                        new BigDecimal("50.00"),
                        new BigDecimal("118.00"),
                        18,
                        0,
                        62,
                        true,
                        10))),
            List.of(),
            List.of(),
            List.of());
    View december = build("gstr1", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(december.rows().get(0))
        .containsEntry("qty", 1)
        .containsEntry("taxable", "-90.00")
        .containsEntry("tax", "-16.20");
    View pnl = build("pnl", books, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    assertThat(amounts(pnl).get(0)).isEqualTo("11.80");
    assertThat(amounts(pnl).get(3)).isEqualTo("-90.00");
    assertThat(amounts(pnl).get(5)).isEqualTo("-40.00");
    View gstr1Nov = build("gstr1", books);
    assertThat(gstr1Nov.rows().get(0))
        .containsEntry("taxable", "100.00")
        .containsEntry("total", "118.00");
    View stock = build("stock-summary", books);
    assertThat(stock.rows().get(0)).containsEntry("stock", 65).containsEntry("value", "310.00");
    View low = build("low-stock", books);
    assertThat(low.rows()).isEmpty();
    assertThat(ReportMoney.kept(new BigDecimal("11.80"), 0, 0, 2, 0)).isEqualByComparingTo("11.80");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 0, 2, 10)).isEqualByComparingTo("10.00");
  }

  @Test
  void emptyPeriodAndTheOtherBranches() {
    ReportBooks empty = ReportBooks.empty();
    assertThat(build("gstr1", empty).note()).isEqualTo("No outward supplies in this period.");
    assertThat(build("gstr2", empty).note()).isEqualTo("No inward supplies in this period.");
    assertThat(build("pnl", empty).rows()).hasSize(9);
    assertThat(build("sales-summary", empty).note()).isEqualTo("0 bills · 0 units");
    assertThat(build("audit-trail", empty).note()).isEqualTo("No documents in this period.");
    assertThat(build("bill-wise-profit", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("cash-bank", empty).rows())
        .extracting(row -> row.get("mode"))
        .containsExactly("Cash sales", "UPI sales", "Card sales", "Online sales");
    assertThat(build("sales-register", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("purchase-register", empty).note()).isEqualTo("No purchases in this period.");
    assertThat(build("credit-notes", empty).note()).isEqualTo("No sale returns in this period.");
    assertThat(build("debit-notes", empty).note()).isEqualTo("No purchase returns in this period.");
    assertThat(build("payable-outstanding", empty).note())
        .isEqualTo("No supplier has an outstanding balance.");
    assertThat(build("daybook", empty).note()).isEqualTo("No activity in this period.");
    assertThat(build("expense-category", empty).note())
        .isEqualTo("No expenses recorded in this period.");
    assertThat(build("expense-transaction", empty).note())
        .isEqualTo("No expenses recorded in this period.");
    assertThat(build("purchase-summary", empty).note()).isEqualTo("No purchases in this period.");
    assertThat(build("item-by-party", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("party-by-item", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("item-sales-purchase", empty).note())
        .isEqualTo("No item movement in this period.");
    assertThat(build("low-stock", empty).note()).isEqualTo("No items at or below reorder level.");
    assertThat(build("rate-list", empty).note()).isEqualTo("No items in stock.");
    assertThat(build("stock-detail", empty).note()).isEqualTo("No batches in stock.");
    assertThat(build("stock-summary", empty).note()).isEqualTo("No items in stock.");
    assertThat(build("receivable-ageing", empty).note()).isEqualTo("No outstanding receivables.");
    assertThat(build("party-ledger", empty).note()).isEqualTo("No party activity in this period.");
    assertThat(build("party-outstanding", empty).note())
        .isEqualTo("No party has outstanding dues.");
    assertThat(build("sales-category-wise", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("gstr3b", empty).rows()).hasSize(3);
    assertThatThrownBy(() -> build("nope", empty)).isInstanceOf(IllegalStateException.class);
    assertThat(build("cash-book", empty).note()).contains("Opening cash not set");
    assertThat(build("gst-liability", empty).rows()).hasSize(6);
    assertThat(build("gstr1-pack", empty).note()).isEqualTo("No outward supplies in this period.");
    assertThat(build("expiry", empty).note()).isEqualTo("No batches in stock.");
    assertThat(build("stock-ledger", empty).note()).isEqualTo("No stock movements in this period.");
    assertThat(build("dead-stock", empty).note()).isEqualTo("No dead or slow stock.");
    assertThat(build("supplier-ageing", empty).note()).isEqualTo("No supplier GRN balances.");
    assertThat(build("credit-sales", empty).note()).isEqualTo("No unpaid or partial bills.");
    assertThat(build("till", empty).note()).isEqualTo("No till collections in this period.");
    assertThat(build("trading-pnl", empty).rows()).hasSize(6);
    assertThat(build("discount-analysis", empty).note()).isEqualTo("No discounts in this period.");
    assertThat(build("hospital-split", empty).rows()).hasSize(2);
    assertThat(build("purchase-hsn", empty).note()).isEqualTo("No inward supplies in this period.");
    assertThat(build("hourly-sales", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("doctor-sales", empty).note()).isEqualTo("No sales in this period.");
    assertThat(build("prescription-register", empty).note())
        .isEqualTo("No prescription medicines sold in this period.");

    View edges = build("gstr1", edges());
    assertThat(edges.rows()).isNotEmpty();
    View cancelled = build("gstr1", cancelled());
    assertThat(cancelled.rows())
        .anyMatch(row -> "—".equals(row.get("hsn")) && Integer.valueOf(0).equals(row.get("qty")));
    assertThat(cancelled.rows()).noneMatch(row -> "300490".equals(row.get("hsn")));

    View inward = build("gstr2", edges());
    assertThat(inward.rows()).noneMatch(row -> "28%".equals(row.get("slab")));
    assertThat(inward.rows()).anyMatch(row -> "5%".equals(row.get("slab")));

    View bank = build("cash-bank", edges());
    assertThat(bank.rows()).isNotEmpty();
    assertThat(bank.totals()).isNotNull();

    assertThat(build("daybook", edges()).rows())
        .anyMatch(row -> "02 Nov 26".equals(row.get("day")));
    assertThat(build("bill-wise-profit", edges()).rows())
        .anyMatch(row -> "0%".equals(row.get("margin")));
    assertThat(build("expense-category", edges()).rows()).hasSizeGreaterThan(1);
    assertThat(build("expense-transaction", edges()).rows()).hasSizeGreaterThan(1);
    assertThat(build("purchase-summary", edges()).rows()).hasSizeGreaterThan(1);
    assertThat(build("item-by-party", edges()).rows()).isNotEmpty();
    assertThat(build("party-by-item", edges()).rows()).isNotEmpty();
    View flow = build("item-sales-purchase", edges());
    assertThat(flow.rows()).anyMatch(row -> "Ghost".equals(row.get("item")));
    assertThat(flow.rows()).noneMatch(row -> "cancel".equals(row.get("item")));
    assertThat(build("low-stock", edges()).rows())
        .anyMatch(
            row -> "Gone".equals(row.get("item")) && "Out of stock".equals(row.get("status")));
    assertThat(build("rate-list", edges()).rows()).anyMatch(row -> "Gone".equals(row.get("item")));
    assertThat(build("stock-detail", edges()).rows())
        .anyMatch(row -> "Bad".equals(row.get("left")) || "Expired".equals(row.get("left")));
    assertThat(build("stock-summary", edges()).rows())
        .anyMatch(row -> "Bad".equals(row.get("item")));
    assertThat(build("audit-trail", edges()).rows())
        .anyMatch(row -> "Sale return".equals(row.get("type")) && "HDR".equals(row.get("party")));
    assertThat(build("party-ledger", edges()).rows())
        .noneMatch(row -> "9000000001".equals(row.get("phone")))
        .anyMatch(row -> "9000000002".equals(row.get("phone")));
    assertThat(build("party-outstanding", edges()).rows()).hasSizeGreaterThan(1);
    assertThat(build("receivable-ageing", edges()).rows()).hasSizeGreaterThan(1);
    assertThat(build("sales-category-wise", edges()).rows()).hasSizeGreaterThan(1);
    ReportSheet sheet =
        new ReportSheet(
            true,
            "These figures are a management worksheet, not a filed return.",
            "gstr1",
            "GSTR-1 (sales)",
            "Outward supplies by HSN, slab-wise",
            FROM,
            TO,
            "01 Nov 2026 – 30 Nov 2026",
            false,
            gstr1Columns(),
            List.of(Map.of("hsn", "A,B", "slab", "say \"x\"\n")),
            null,
            null);
    assertThat(sheet.csv()).contains("\"A,B\"").doesNotContain("worksheet");
    ReportSheet withTotal =
        new ReportSheet(
            true,
            sheet.disclaimer(),
            "gstr1",
            sheet.name(),
            sheet.description(),
            FROM,
            FROM,
            "01 Nov 2026",
            false,
            List.of(new Column("only", "Only", false, false)),
            List.of(Map.of("only", "1")),
            Map.of("only", "2"),
            null);
    assertThat(withTotal.csv()).isEqualTo("Only\n1\n2\n");
    ReportSheet missing =
        new ReportSheet(
            true,
            sheet.disclaimer(),
            "gstr1",
            sheet.name(),
            sheet.description(),
            FROM,
            TO,
            sheet.label(),
            false,
            List.of(new Column("only", "Only", false, false)),
            List.of(Map.of()),
            null,
            null);
    assertThat(missing.csv()).isEqualTo("Only\n\n");
    ReportSheet headed =
        new ReportSheet(
            true,
            sheet.disclaimer(),
            "gstr1",
            sheet.name(),
            sheet.description(),
            FROM,
            TO,
            sheet.label(),
            false,
            List.of(new Column("only", "Only", false, false)),
            List.of(Map.of("only", "1")),
            null,
            null,
            new ReportSheet.Firm("Care", "GST", "PAN", "Addr", "DL"),
            null,
            List.of());
    assertThat(headed.csv()).contains("Pharmacy,Care").doesNotContain("Generated,");
    View netted = build("gstr2", gaps());
    assertThat(netted.rows()).noneMatch(row -> "5%".equals(row.get("slab")));
    assertThat(netted.rows()).anyMatch(row -> "12%".equals(row.get("slab")));
    View gapsFlow = build("item-sales-purchase", gaps());
    assertThat(gapsFlow.rows()).noneMatch(row -> "Void".equals(row.get("item")));
    assertThat(gapsFlow.rows()).anyMatch(row -> "OnlyBuy".equals(row.get("item")));
    assertThat(build("party-ledger", gaps()).rows()).isNotEmpty();
    View due = build("party-outstanding", gaps());
    assertThat(due.rows().get(0).get("party")).isEqualTo("Ann");
    assertThat(due.rows().get(1).get("party")).isEqualTo("Bea");
    assertThat(build("stock-detail", gaps()).rows()).isNotEmpty();
    assertThat(build("rate-list", gaps()).rows()).isNotEmpty();
  }

  @Test
  void hospitalReceiptSettlesTheHospitalBillOnly() {
    UUID hospitalId = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    ReportBooks patientPaid = sharedPhone(hospitalId, "200.00", null);
    View ageing = build("receivable-ageing", patientPaid);
    assertThat(ageing.rows()).extracting(row -> row.get("invoice")).containsExactly("INV-H");
    assertThat(ageing.rows().get(0)).containsEntry("outstanding", "1000.00");

    ReportBooks hospitalPaid = sharedPhone(hospitalId, null, "1000.00");
    View left = build("receivable-ageing", hospitalPaid);
    assertThat(left.rows()).extracting(row -> row.get("invoice")).containsExactly("INV-P");
    assertThat(left.rows().get(0)).containsEntry("outstanding", "200.00");
    View cash = build("cash-bank", hospitalPaid);
    assertThat(cash.rows())
        .anyMatch(
            row ->
                "Cash repayments".equals(row.get("mode"))
                    && "1000.00".equals(row.get("collected")));

    UUID mixedHospital = UUID.fromString("00000000-0000-0000-0000-0000000000b4");
    ReportBooks mixed =
        new ReportBooks(
            List.of(
                new ReportBooks.Bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000b5"),
                    "INV-H",
                    "City Care",
                    "9999999999",
                    "hospital",
                    mixedHospital,
                    "udhaar",
                    at("2026-10-01"),
                    LocalDate.parse("2026-10-01"),
                    new BigDecimal("1000.00"),
                    List.of()),
                bill(
                    UUID.fromString("00000000-0000-0000-0000-0000000000b6"),
                    "INV-C",
                    "Ada",
                    "9000000001",
                    "cash",
                    "2026-11-02",
                    "10.00")),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(
                receipt(mixedHospital, "HR-A", "9000000001", "2026-11-04", "10.00", "cash"),
                receipt(mixedHospital, "HR-B", "9000000001", "2026-11-05", "5.00", "cash"),
                receipt(mixedHospital, "HR-OUT", "9000000001", "2026-10-01", "99.00", "cash"),
                receipt(mixedHospital, "HR-COD", "9000000003", "2026-11-06", "7.00", "cod"),
                receipt(mixedHospital, "HR-BLANK", "", "2026-11-07", "3.00", "cash")));
    assertThat(build("audit-trail", mixed).rows())
        .extracting(row -> row.get("document"))
        .contains("HR-A", "HR-B", "HR-COD", "HR-BLANK")
        .doesNotContain("HR-OUT");
    assertThat(build("cash-bank", mixed).rows())
        .anyMatch(
            row ->
                "Cash repayments".equals(row.get("mode")) && "18.00".equals(row.get("collected")));
    View mixedDue = build("receivable-ageing", mixed);
    assertThat(mixedDue.rows()).extracting(row -> row.get("invoice")).containsExactly("INV-H");
    assertThat(mixedDue.rows().get(0)).containsEntry("outstanding", "876.00");
    assertThat(build("party-ledger", mixed).rows())
        .anyMatch(
            row -> "9000000001".equals(row.get("phone")) && "15.00".equals(row.get("received")));
  }

  private static ReportBooks.HospitalReceipt receipt(
      UUID hospitalId, String code, String phone, String day, String amount, String mode) {
    return new ReportBooks.HospitalReceipt(
        hospitalId,
        code,
        "City Care",
        phone,
        at(day),
        LocalDate.parse(day),
        new BigDecimal(amount),
        mode);
  }

  private static ReportBooks sharedPhone(UUID hospitalId, String patientPaid, String hospitalPaid) {
    UUID patient = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    UUID hospitalBill = UUID.fromString("00000000-0000-0000-0000-0000000000b3");
    List<ReportBooks.Repayment> repayments =
        patientPaid == null
            ? List.of()
            : List.of(
                new ReportBooks.Repayment(
                    "CR-1",
                    "9999999999",
                    at("2026-11-03"),
                    LocalDate.parse("2026-11-03"),
                    new BigDecimal(patientPaid),
                    "cash"));
    List<ReportBooks.HospitalReceipt> receipts =
        hospitalPaid == null
            ? List.of()
            : List.of(
                new ReportBooks.HospitalReceipt(
                    hospitalId,
                    "HR-001",
                    "City Care",
                    "9999999999",
                    at("2026-11-04"),
                    LocalDate.parse("2026-11-04"),
                    new BigDecimal(hospitalPaid),
                    "cash"));
    return new ReportBooks(
        List.of(
            bill(patient, "INV-P", "Ada", "9999999999", "udhaar", "2026-11-02", "200.00"),
            new ReportBooks.Bill(
                hospitalBill,
                "INV-H",
                "City Care",
                "9999999999",
                "hospital",
                hospitalId,
                "udhaar",
                at("2026-10-01"),
                LocalDate.parse("2026-10-01"),
                new BigDecimal("1000.00"),
                List.of())),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        repayments,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        receipts);
  }

  private static ReportBooks gaps() {
    UUID sold = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    UUID odd = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    UUID wipe = UUID.fromString("00000000-0000-0000-0000-0000000000a3");
    UUID ann = UUID.fromString("00000000-0000-0000-0000-0000000000a4");
    UUID bea = UUID.fromString("00000000-0000-0000-0000-0000000000a5");
    return new ReportBooks(
        List.of(
            bill(
                sold,
                "INV-S",
                "Ada",
                "9886000101",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "sold", "Sold", 1, 0, 0, "10.00", "1.00")),
            bill(
                odd,
                "INV-O",
                "Ada",
                "9886000102",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "odd", "Odd", 1, 0, 0, "10.00", "1.00")),
            bill(
                wipe,
                "INV-W",
                "Ada",
                "9886000103",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "void", "Void", 1, 0, 0, "10.00", "1.00")),
            bill(
                ann,
                "INV-AN",
                "Ann",
                "9886000104",
                "udhaar",
                "2026-11-02",
                "10.00",
                line(0, "sold", "Sold", 1, 0, 0, "10.00", "1.00")),
            bill(
                bea,
                "INV-BE",
                "Bea",
                "9886000105",
                "udhaar",
                "2026-11-02",
                "10.00",
                line(0, "sold", "Sold", 1, 0, 0, "10.00", "1.00"))),
        List.of(
            new ReportBooks.SaleReturn(
                odd,
                "RET-O",
                "INV-O",
                "Ada",
                "9886000102",
                "cash",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                new BigDecimal("4.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("4.00")))),
            new ReportBooks.SaleReturn(
                wipe,
                "RET-W",
                "INV-W",
                "Ada",
                "9886000103",
                "cash",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                new BigDecimal("10.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("10.00")))),
            new ReportBooks.SaleReturn(
                UUID.randomUUID(),
                "RET-X",
                "NONE",
                "Stranger",
                "9886000199",
                "cash",
                at("2026-11-04"),
                LocalDate.parse("2026-11-04"),
                new BigDecimal("3.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("3.00"))))),
        List.of(
            new ReportBooks.Purchase(
                "PUR-5",
                "North",
                "5",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                10,
                List.of(new ReportBooks.PurchaseLine(0, "five", 1, 0, new BigDecimal("10.00"), 5))),
            new ReportBooks.Purchase(
                "PUR-12",
                "North",
                "12",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                10,
                List.of(
                    new ReportBooks.PurchaseLine(0, "twelve", 1, 0, new BigDecimal("10.00"), 12))),
            new ReportBooks.Purchase(
                "PUR-BUY",
                "North",
                "B",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                4,
                List.of(
                    new ReportBooks.PurchaseLine(0, "only-buy", 2, 0, new BigDecimal("2.00"), 0))),
            new ReportBooks.Purchase(
                "PUR-DRIFT",
                "North",
                "D",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                1,
                List.of(new ReportBooks.PurchaseLine(0, "drift", 1, 0, new BigDecimal("1.00"), 0))),
            new ReportBooks.Purchase(
                "PUR-OLD",
                "North",
                "O",
                at("2020-01-01"),
                LocalDate.parse("2020-01-01"),
                1,
                List.of(
                    new ReportBooks.PurchaseLine(0, "old-buy", 1, 0, new BigDecimal("1.00"), 0))),
            new ReportBooks.Purchase(
                "PUR-BLANK",
                "North",
                "Z",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                1,
                List.of(new ReportBooks.PurchaseLine(0, "", 1, 0, new BigDecimal("1.00"), 0)))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "RET-5",
                "PUR-5",
                "North",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                10,
                List.of(new ReportBooks.PurchaseReturnLine(0, 1, 0))),
            new ReportBooks.PurchaseReturn(
                "RET-D",
                "PUR-DRIFT",
                "North",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(0, 1, 1)))),
        List.of(),
        List.of(
            new ReportBooks.Repayment(
                "CR-OLD",
                "9886000101",
                at("2020-01-02"),
                LocalDate.parse("2020-01-02"),
                new BigDecimal("1.00"),
                "cash")),
        List.of(),
        List.of(
            product(
                "pair",
                "Pair",
                null,
                "Tablet",
                1,
                null,
                null,
                batch("A", "nope", 2, "1.00", "2.00", 0),
                batch("B", "2028-01", 2, "1.00", "3.00", 0)),
            product("only-buy", "OnlyBuy", null, "Tablet", 1, null, null)),
        List.of(),
        List.of(
            new ReportBooks.Udhaar(
                "9886000104",
                "INV-AN",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO),
            new ReportBooks.Udhaar(
                "9886000105",
                "INV-BE",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO)),
        List.of());
  }

  private static View build(String id, ReportBooks books) {
    return build(id, books, FROM, TO);
  }

  private static View build(String id, ReportBooks books, LocalDate from, LocalDate to) {
    return ReportWorksheets.build(id, books, from, to, TODAY, ZONE);
  }

  private static List<String> amounts(View view) {
    return view.rows().stream().map(row -> (String) row.get("amount")).toList();
  }

  private static List<Column> gstr1Columns() {
    return build("gstr1", ReportBooks.empty()).columns();
  }

  private static ReportBooks cancelled() {
    UUID id = UUID.fromString("00000000-0000-0000-0000-000000000099");
    return new ReportBooks(
        List.of(
            bill(
                id,
                "INV-C",
                "Ada",
                "9886000099",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "med-a", "Crocin", 1, 0, 18, "10.00", "1.00"))),
        List.of(
            new ReportBooks.SaleReturn(
                id,
                "RET-C",
                "INV-C",
                "Ada",
                "9886000099",
                "cash",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                new BigDecimal("10.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("10.00")))),
            new ReportBooks.SaleReturn(
                id,
                "RET-H",
                "HDR",
                "",
                "",
                "cash",
                at("2026-11-04"),
                LocalDate.parse("2026-11-04"),
                new BigDecimal("4.00"),
                List.of())),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(
            product(
                "med-a",
                "Crocin",
                null,
                "Tablet",
                1,
                null,
                "300490",
                batch("B1", "2027-06", 1, "1.00", "2.00", 18))),
        List.of(),
        List.of(),
        List.of());
  }

  private static ReportBooks hospitalCredit() {
    UUID hospitalId = UUID.fromString("00000000-0000-0000-0000-0000000000c8");
    return new ReportBooks(
        List.of(
            new ReportBooks.Bill(
                BILL_H,
                "INV-H",
                "City Hospital",
                "9886098765",
                "hospital",
                hospitalId,
                "udhaar",
                at("2026-11-01"),
                LocalDate.parse("2026-11-01"),
                new BigDecimal("200.00"),
                List.of(line(0, "med-a", "Crocin", 1, 0, 18, "200.00", "50.00")))),
        List.of(
            new ReportBooks.SaleReturn(
                BILL_H,
                "RET-H",
                "INV-H",
                "City Hospital",
                "9886098765",
                "hospital",
                at("2026-12-02"),
                LocalDate.parse("2026-12-02"),
                new BigDecimal("30.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("30.00")))),
            new ReportBooks.SaleReturn(
                BILL_H,
                "RET-H2",
                "INV-H",
                "City Hospital",
                "9886098765",
                "hospital",
                at("2026-12-03"),
                LocalDate.parse("2026-12-03"),
                new BigDecimal("10.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("10.00"))))),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(
            new ReportBooks.HospitalReceipt(
                hospitalId,
                "HR-001",
                "City Hospital",
                "9886098765",
                at("2026-11-10"),
                LocalDate.parse("2026-11-10"),
                new BigDecimal("50.00"),
                "cash")));
  }

  private static ReportBooks books() {
    return new ReportBooks(
        List.of(
            bill(
                BILL_1,
                "INV-1",
                "Ada",
                "9886012345",
                "cash",
                "2026-11-02",
                "236.00",
                line(0, "med-a", "Crocin", 2, 1, 18, "236.00", "50.00")),
            bill(
                BILL_2,
                "INV-2",
                "Beena",
                "9886011111",
                "udhaar",
                "2026-10-01",
                "118.00",
                line(0, "med-a", "Crocin", 1, 0, 18, "118.00", "40.00")),
            bill(
                BILL_3,
                "INV-3",
                "Beena",
                "9886011111",
                "udhaar",
                "2026-11-05",
                "118.00",
                line(0, "med-a", "Crocin", 1, 0, 18, "118.00", "40.00"))),
        List.of(
            new ReportBooks.SaleReturn(
                BILL_1,
                "RET-001",
                "INV-1",
                "Ada",
                "9886012345",
                "cash",
                at("2026-12-02"),
                LocalDate.parse("2026-12-02"),
                new BigDecimal("118.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("118.00"))))),
        List.of(
            new ReportBooks.Purchase(
                "PUR-001",
                "Bengaluru",
                "INV-9",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                112,
                List.of(
                    new ReportBooks.PurchaseLine(0, "med-a", 10, 2, new BigDecimal("10.00"), 12)))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "RET-P",
                "PUR-001",
                "Bengaluru",
                at("2026-12-02"),
                LocalDate.parse("2026-12-02"),
                45,
                List.of(new ReportBooks.PurchaseReturnLine(0, 4, 0)))),
        List.of(
            new ReportBooks.Expense(
                "EXP-1001",
                LocalDate.parse("2026-11-10"),
                "Landlord",
                "Rent Expense",
                "cash",
                new BigDecimal("118.00"),
                18)),
        List.of(
            new ReportBooks.Repayment(
                "CR-001",
                "9886011111",
                at("2026-11-06"),
                LocalDate.parse("2026-11-06"),
                new BigDecimal("50.00"),
                "upi")),
        List.of(
            new ReportBooks.Payment(
                "TXN-001",
                "Bengaluru",
                at("2026-11-07"),
                LocalDate.parse("2026-11-07"),
                new BigDecimal("20.00"),
                "cash")),
        List.of(
            product(
                "med-a",
                "Crocin",
                "10's",
                "Tablet",
                20,
                "A1",
                "300490",
                batch("B1", "2027-06", 5, "999.00", "118.00", 18)),
            product("zinc", "Zinc", null, null, 5, null, null),
            product(
                "old",
                "Old",
                null,
                "Syrup",
                1,
                null,
                null,
                batch("B9", "2026-10", 2, "10.00", "20.00", 5)),
            product(
                "ok",
                "Ok",
                null,
                "Tablet",
                1,
                null,
                null,
                batch("B2", "2028-01", 8, "4.00", "9.00", 0))),
        List.of(
            new ReportBooks.Offer("OFR-002", "flat", new BigDecimal("6.00"), "product", "med-a")),
        List.of(
            new ReportBooks.Udhaar(
                "9886011111",
                "INV-2",
                at("2026-10-01"),
                LocalDate.parse("2026-10-01"),
                new BigDecimal("118.00"),
                new BigDecimal("0.00")),
            new ReportBooks.Udhaar(
                "9886011111",
                "INV-3",
                at("2026-11-05"),
                LocalDate.parse("2026-11-05"),
                new BigDecimal("118.00"),
                new BigDecimal("0.00"))),
        List.of());
  }

  private static ReportBooks edges() {
    UUID same = UUID.fromString("00000000-0000-0000-0000-000000000010");
    UUID full = UUID.fromString("00000000-0000-0000-0000-000000000011");
    UUID ghost = UUID.fromString("00000000-0000-0000-0000-000000000012");
    UUID named = UUID.fromString("00000000-0000-0000-0000-000000000013");
    UUID older = UUID.fromString("00000000-0000-0000-0000-000000000014");
    UUID newer = UUID.fromString("00000000-0000-0000-0000-000000000015");
    UUID oldDue = UUID.fromString("00000000-0000-0000-0000-000000000016");
    UUID tieA = UUID.fromString("00000000-0000-0000-0000-000000000017");
    UUID tieB = UUID.fromString("00000000-0000-0000-0000-000000000018");
    return new ReportBooks(
        List.of(
            bill(
                same,
                "INV-A",
                "Ada",
                "9886000001",
                "cash",
                "2026-11-02",
                "20.00",
                line(0, "med-a", "Crocin", 1, 0, 0, "10.00", "1.00"),
                line(1, "other", "Other", 1, 0, 0, "10.00", "1.00")),
            bill(
                full,
                "INV-B",
                "Ada",
                "9886000001",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "med-a", "Crocin", 1, 2, 0, "10.00", "1.00")),
            bill(
                ghost,
                "INV-G",
                "Ghost",
                "9886000003",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "ghost", "Ghost", 1, 0, 0, "10.00", "1.00")),
            bill(
                named,
                "INV-N",
                "Blank",
                "9886000004",
                "cash",
                "2026-11-02",
                "10.00",
                line(0, "blank", "", 1, 0, 0, "10.00", "1.00")),
            bill(
                newer,
                "INV-NEW",
                "New Name",
                "9886000005",
                "udhaar",
                "2026-11-08",
                "10.00",
                line(0, "med-b", "Bee", 1, 0, 0, "10.00", "1.00")),
            bill(
                older,
                "INV-OLD",
                "Old Name",
                "9886000005",
                "udhaar",
                "2026-11-01",
                "10.00",
                line(0, "med-b", "Bee", 1, 0, 0, "10.00", "1.00")),
            bill(
                oldDue,
                "INV-DUE",
                "Due",
                "9000000002",
                "udhaar",
                "2026-08-01",
                "30.00",
                line(0, "med-c", "Cee", 1, 0, 5, "30.00", "1.00")),
            bill(
                tieA,
                "INV-T1",
                "Tie A",
                "9886000006",
                "cash",
                "2026-11-04",
                "10.00",
                line(0, "alpha", "Alpha", 1, 0, 0, "10.00", "1.00")),
            bill(
                tieB,
                "INV-T2",
                "Tie B",
                "9886000007",
                "cash",
                "2026-11-04",
                "10.00",
                line(0, "beta", "Beta", 1, 0, 0, "10.00", "1.00")),
            bill(
                UUID.randomUUID(),
                "INV-OUT",
                "Out",
                "9886000008",
                "cash",
                "2020-01-01",
                "5.00",
                line(0, "med-a", "Crocin", 1, 0, 0, "5.00", "1.00"))),
        List.of(
            new ReportBooks.SaleReturn(
                same,
                "RET-H",
                "HDR",
                "",
                "",
                "cash",
                at("2026-11-03"),
                LocalDate.parse("2026-11-03"),
                new BigDecimal("10.00"),
                List.of()),
            new ReportBooks.SaleReturn(
                same,
                "RET-Z",
                "INV-A",
                "Ada",
                "9886000001",
                "cash",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                new BigDecimal("118.00"),
                List.of(new ReportBooks.ReturnLine(9, 1, new BigDecimal("118.00")))),
            new ReportBooks.SaleReturn(
                UUID.randomUUID(),
                "RET-M",
                "",
                "",
                "",
                "cash",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                new BigDecimal("1.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, new BigDecimal("1.00")))),
            new ReportBooks.SaleReturn(
                ghost,
                "RET-C",
                "INV-G",
                "Ghost",
                "9886000003",
                "cash",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                new BigDecimal("10.00"),
                List.of())),
        List.of(
            new ReportBooks.Purchase(
                "PUR-A",
                "North",
                "A",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                10,
                List.of(
                    new ReportBooks.PurchaseLine(0, "med-a", 1, 3, new BigDecimal("4.00"), 5),
                    new ReportBooks.PurchaseLine(1, "unknown", 1, 0, new BigDecimal("4.00"), 5))),
            new ReportBooks.Purchase(
                "PUR-B",
                "South",
                "B",
                at("2026-11-02"),
                LocalDate.parse("2026-11-02"),
                10,
                List.of(
                    new ReportBooks.PurchaseLine(
                        0, "cancel-buy", 1, 0, new BigDecimal("1.00"), 0)))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "RET-X",
                "PUR-A",
                "North",
                at("2026-11-09"),
                LocalDate.parse("2026-11-09"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(8, 1, 0))),
            new ReportBooks.PurchaseReturn(
                "RET-Y",
                "MISSING",
                "MISSING",
                at("2026-11-09"),
                LocalDate.parse("2026-11-09"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(0, 1, 0)))),
        List.of(
            new ReportBooks.Expense(
                "EXP-1",
                LocalDate.parse("2026-11-11"),
                "A",
                "Alpha",
                "cod",
                new BigDecimal("10.00"),
                0),
            new ReportBooks.Expense(
                "EXP-2",
                LocalDate.parse("2026-11-11"),
                "B",
                "Beta",
                "bank_transfer",
                new BigDecimal("10.00"),
                28),
            new ReportBooks.Expense(
                "EXP-3",
                LocalDate.parse("2026-11-12"),
                "C",
                "Gamma",
                "card",
                new BigDecimal("5.00"),
                0)),
        List.of(
            new ReportBooks.Repayment(
                "CR-C",
                "9886000001",
                at("2026-11-06"),
                LocalDate.parse("2026-11-06"),
                new BigDecimal("1.00"),
                "cash"),
            new ReportBooks.Repayment(
                "CR-D",
                "9886000001",
                at("2026-11-06"),
                LocalDate.parse("2026-11-06"),
                new BigDecimal("2.00"),
                "card"),
            new ReportBooks.Repayment(
                "CR-E",
                "9886000001",
                at("2026-11-06"),
                LocalDate.parse("2026-11-06"),
                new BigDecimal("3.00"),
                "cod"),
            new ReportBooks.Repayment(
                "CR-F",
                "9000000001",
                at("2026-11-06"),
                LocalDate.parse("2026-11-06"),
                new BigDecimal("4.00"),
                "upi")),
        List.of(
            new ReportBooks.Payment(
                "TXN-A",
                "North",
                at("2026-11-07"),
                LocalDate.parse("2026-11-07"),
                new BigDecimal("1.00"),
                "cash"),
            new ReportBooks.Payment(
                "TXN-B",
                "North",
                at("2026-11-07"),
                LocalDate.parse("2026-11-07"),
                new BigDecimal("1.00"),
                "upi")),
        List.of(
            product(
                "med-a",
                "Crocin",
                "10's",
                "Tablet",
                20,
                "A1",
                "300490",
                batch("B1", "2027-06", 5, "50.00", "118.00", 18),
                batch("B0", "2029-01", 0, "1.00", "1.00", 0)),
            product(
                "blank", "  ", null, "  ", 1, " ", null, batch("B", "nope", 3, "2.00", "4.00", 5)),
            product(
                "gone",
                "Gone",
                null,
                null,
                1,
                null,
                null,
                batch("Z", "2024-01", 0, "0.00", "0.00", 0)),
            product(
                "bad",
                "Bad",
                null,
                "Drop",
                1,
                null,
                null,
                batch("A1", "2027-01", 2, "1.00", "2.00", 0),
                batch("A0", "2026-01", 2, "1.00", "2.00", 0)),
            product(
                "med-b",
                "Bee",
                null,
                "Syrup",
                1,
                null,
                null,
                batch("Q", "2028-01", 4, "1.00", "2.00", 0)),
            product("alpha", "Alpha", null, "Same", 1, null, null),
            product("beta", "Beta", null, "Same", 1, null, null)),
        List.of(new ReportBooks.Offer("OFR-1", "pct", new BigDecimal("10.00"), "all", null)),
        List.of(
            new ReportBooks.Udhaar(
                "9886000005",
                "INV-NEW",
                at("2026-11-08"),
                LocalDate.parse("2026-11-08"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO),
            new ReportBooks.Udhaar(
                "9886000005",
                "INV-OLD",
                at("2026-11-01"),
                LocalDate.parse("2026-11-01"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO),
            new ReportBooks.Udhaar(
                "9000000002",
                "INV-DUE",
                at("2026-08-01"),
                LocalDate.parse("2026-08-01"),
                new BigDecimal("30.00"),
                BigDecimal.ZERO),
            new ReportBooks.Udhaar(
                "9886000006",
                "INV-T1",
                at("2026-11-04"),
                LocalDate.parse("2026-11-04"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO),
            new ReportBooks.Udhaar(
                "9886000007",
                "INV-T2",
                at("2026-11-04"),
                LocalDate.parse("2026-11-04"),
                new BigDecimal("10.00"),
                BigDecimal.ZERO)),
        List.of());
  }

  private static ReportBooks.Bill tenderBill(
      String number, String tender, String channel, String payable) {
    UUID id =
        switch (number) {
          case "INV-U" -> UUID.fromString("00000000-0000-0000-0000-0000000000c1");
          case "INV-C" -> UUID.fromString("00000000-0000-0000-0000-0000000000c2");
          case "INV-O" -> UUID.fromString("00000000-0000-0000-0000-0000000000c3");
          case "INV-H" -> UUID.fromString("00000000-0000-0000-0000-0000000000c4");
          default -> UUID.fromString("00000000-0000-0000-0000-0000000000c5");
        };
    return new ReportBooks.Bill(
        id,
        number,
        "Ada",
        "9",
        channel,
        "hospital".equals(channel) ? id : null,
        tender,
        at("2026-11-02"),
        LocalDate.parse("2026-11-02"),
        new BigDecimal(payable),
        List.of(line(0, "med-a", "Crocin", 1, 0, 0, payable, "1.00")));
  }

  private static ReportBooks.Bill bill(
      UUID id,
      String number,
      String party,
      String phone,
      String tender,
      String day,
      String payable,
      ReportBooks.Line... lines) {
    return new ReportBooks.Bill(
        id,
        number,
        party,
        phone,
        "counter",
        null,
        tender,
        at(day),
        LocalDate.parse(day),
        new BigDecimal(payable),
        List.of(lines));
  }

  private static ReportBooks.Line line(
      int position,
      String productId,
      String name,
      int qty,
      int returned,
      int gst,
      String amount,
      String rate) {
    return new ReportBooks.Line(
        position,
        productId,
        name,
        qty,
        returned,
        gst,
        new BigDecimal(amount),
        new BigDecimal(rate));
  }

  private static ReportBooks.Product product(
      String id,
      String name,
      String pack,
      String type,
      int reorder,
      String rack,
      String hsn,
      ReportBooks.Batch... batches) {
    return new ReportBooks.Product(id, name, pack, type, reorder, rack, hsn, List.of(batches));
  }

  private static ReportBooks.Batch batch(
      String batchNo, String expiry, int qty, String rate, String mrp, int gst) {
    return new ReportBooks.Batch(
        batchNo, expiry, qty, new BigDecimal(rate), new BigDecimal(mrp), gst);
  }

  private static Instant at(String day) {
    return LocalDate.parse(day).atStartOfDay(ZONE).toInstant();
  }
}
