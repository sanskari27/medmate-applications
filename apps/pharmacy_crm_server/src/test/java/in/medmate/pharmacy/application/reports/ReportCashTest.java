package in.medmate.pharmacy.application.reports;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Expense;
import in.medmate.pharmacy.application.reports.ReportBooks.Line;
import in.medmate.pharmacy.application.reports.ReportBooks.Payment;
import in.medmate.pharmacy.application.reports.ReportBooks.Repayment;
import in.medmate.pharmacy.application.reports.ReportBooks.ReturnLine;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import in.medmate.pharmacy.application.reports.ReportBooks.Udhaar;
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

/** Money reports must agree with the money that really moved. */
class ReportCashTest {

  private static final LocalDate DAY = LocalDate.of(2026, 12, 10);
  private static final Instant AT = Instant.parse("2026-12-10T06:00:00Z");
  private static final String PHONE = "9800011122";

  private final Bill cash = bill("A1", "counter", "cash", "100.00", "100.00", "", false);
  private final Bill upi = bill("A2", "counter", "upi", "50.00", "50.00", "", false);
  private final Bill credit = bill("A3", "counter", "udhaar", "80.00", "0.00", "", false);
  private final Bill online = bill("A4", "online", "cod", "60.00", "60.00", "", false);

  @Test
  void theCashBookHoldsOnlyNotesAndCoins() {
    ReportBooks books =
        books(
            List.of(cash, upi, credit, online),
            List.of(back(cash, "20.00", "15.00"), back(online, "10.00", "10.00")),
            List.of(repaid("30.00", "cash"), repaid("5.00", "upi")),
            List.of(spent("7.00", "cash"), spent("9.00", "card")),
            List.of(paid("11.00", "cash"), paid("40.00", "bank_transfer")));
    View view = build("cash-book", books);
    // 100 sale + 30 collected - 15 refund - 7 expense - 11 supplier
    assertThat(view.totals().get("balance")).isEqualTo("97.00");
    assertThat(view.note()).contains("Only cash");
  }

  @Test
  void theDaybookCountsACreditSaleOnceWhenItIsPaid() {
    ReportBooks books =
        books(
            List.of(cash, credit),
            List.of(back(cash, "20.00", "15.00")),
            List.of(repaid("30.00", "upi")),
            List.of(spent("7.00", "cash")),
            List.of(paid("11.00", "cash")));
    Map<String, Object> total = build("daybook", books).totals();
    assertThat(total.get("sales")).isEqualTo("180.00");
    assertThat(total.get("collected")).isEqualTo("100.00");
    assertThat(total.get("refunds")).isEqualTo("15.00");
    assertThat(total.get("flow")).isEqualTo("97.00");
  }

  @Test
  void aCreditSaleFallsWhenThePatientPays() {
    ReportBooks books =
        books(List.of(credit), List.of(), List.of(repaid("30.00", "cash")), List.of(), List.of());
    View view = build("credit-sales", books);
    assertThat(view.rows().get(0).get("outstanding")).isEqualTo("50.00");
    assertThat(view.rows().get(0).get("paid")).isEqualTo("30.00");
    ReportBooks settled =
        books(List.of(credit), List.of(), List.of(repaid("80.00", "cash")), List.of(), List.of());
    assertThat(build("credit-sales", settled).rows()).isEmpty();
  }

  @Test
  void aReturnIsInOneSectionOfGstr1() {
    ReportBooks books =
        books(
            List.of(cash), List.of(back(cash, "20.00", "20.00")), List.of(), List.of(), List.of());
    View view = build("gstr1-pack", books);
    assertThat(view.rows()).noneMatch(row -> "CDNR".equals(row.get("section")));
    assertThat(row(view, "B2CS").get("total")).isEqualTo("80.00");
    assertThat(view.note()).contains("Working paper, not for filing");
  }

  @Test
  void aRegisteredBuyerIsListedByInvoiceWithIgst() {
    Bill hospital = bill("H1", "hospital", "udhaar", "112.00", "0.00", "27ABCDE1234F1Z9", true);
    ReportBooks books =
        books(
            List.of(hospital),
            List.of(back(hospital, "11.20", "0.00")),
            List.of(),
            List.of(),
            List.of());
    View view = build("gstr1-pack", books);
    Map<String, Object> invoice = row(view, "B2B");
    assertThat(invoice.get("hsn")).isEqualTo("H1 · 27ABCDE1234F1Z9");
    assertThat(invoice.get("taxable")).isEqualTo("100.00");
    assertThat(invoice.get("igst")).isEqualTo("12.00");
    assertThat(invoice.get("cgst")).isEqualTo("0.00");
    assertThat(row(view, "CDNR").get("igst")).isEqualTo("1.20");
    assertThat(view.rows()).noneMatch(row -> "B2CS".equals(row.get("section")));
  }

  @Test
  void onlineMoneyAndOtherDaysStayOutOfTheTill() {
    Bill doorstep = bill("A5", "counter", "cod", "10.00", "10.00", "", false);
    Bill unknown = bill("A6", "counter", null, "5.00", "5.00", "", false);
    ReportBooks base =
        books(
            List.of(cash, upi, credit, online, doorstep, unknown),
            List.of(
                back(upi, "20.00", "20.00"),
                back(credit, "6.00", "6.00"),
                back(online, "10.00", "10.00")),
            List.of(),
            List.of(),
            List.of());
    ReportBooks books = receipts(base, List.of(received("9.00", "cash"), received("8.00", "upi")));
    // 100 + 10 + 5 sales + 9 hospital - 6 refund on a settled credit bill
    assertThat(build("cash-book", books).totals().get("balance")).isEqualTo("118.00");
    Map<String, Object> day = build("daybook", books).totals();
    assertThat(day.get("collected")).isEqualTo("165.00");
    assertThat(day.get("refunds")).isEqualTo("26.00");
    for (String id : List.of("cash-book", "daybook")) {
      assertThat(
              ReportWorksheets.build(
                      id,
                      books,
                      DAY.plusDays(1),
                      DAY.plusDays(5),
                      DAY.plusDays(5),
                      ZoneId.of("Asia/Kolkata"))
                  .rows())
          .noneMatch(row -> row.toString().contains("A1") || row.toString().contains("118"));
    }
  }

  @Test
  void aRegisteredBuyerInTheSameStatePaysTwoHalves() {
    Bill hospital = bill("H2", "hospital", "udhaar", "112.00", "0.00", "29ABCDE1234F1Z5", false);
    SaleReturn lost =
        new SaleReturn(
            hospital.id(),
            "SRT-H2",
            "H2",
            "Asha",
            PHONE,
            "udhaar",
            AT,
            DAY,
            new BigDecimal("11.20"),
            List.of(new ReturnLine(9, 1, new BigDecimal("11.20"))),
            ReportMoney.ZERO);
    View view =
        build(
            "gstr1-pack", books(List.of(hospital), List.of(lost), List.of(), List.of(), List.of()));
    assertThat(row(view, "B2B").get("cgst")).isEqualTo("6.00");
    assertThat(row(view, "B2B").get("igst")).isEqualTo("0.00");
    assertThat(row(view, "CDNR").get("taxable")).isEqualTo("11.20");
  }

  @Test
  void taxBetweenStatesIsIgstInEveryGstReport() {
    Bill hospital = bill("H1", "hospital", "udhaar", "112.00", "0.00", "27ABCDE1234F1Z9", true);
    ReportBooks.PurchaseLine line =
        new ReportBooks.PurchaseLine(
            1, "p1", 10, 0, new BigDecimal("100.00"), 12, new BigDecimal("10"));
    ReportBooks base =
        books(
            List.of(hospital),
            List.of(back(hospital, "11.20", "0.00")),
            List.of(),
            List.of(),
            List.of());
    ReportBooks books =
        bought(
            base,
            List.of(
                new ReportBooks.Purchase(
                    "PUR-1",
                    "West Pharma",
                    "INV-1",
                    AT,
                    DAY,
                    1008,
                    List.of(line),
                    "27ABCDE1234F1Z9",
                    DAY,
                    true)),
            List.of(
                new ReportBooks.PurchaseReturn(
                    "RET-1",
                    "PUR-1",
                    "West Pharma",
                    AT,
                    DAY,
                    202,
                    List.of(new ReportBooks.PurchaseReturnLine(1, 2, 0)),
                    new BigDecimal("180.00"),
                    new BigDecimal("21.60"),
                    new BigDecimal("201.60"))));
    // Sold 100.00 and took 10.00 back. Bought 900.00 after discount and sent 180.00 back.
    for (String id : List.of("gstr1", "sales-register")) {
      assertHeads(build(id, books).totals(), "0.00", "10.80", "10.80");
    }
    for (String id : List.of("gstr2", "purchase-register", "purchase-hsn")) {
      assertThat(build(id, books).totals().get("taxable")).isEqualTo("720.00");
      assertHeads(build(id, books).totals(), "0.00", "86.40", "86.40");
    }
    View filing = build("gstr3b", books);
    assertHeads(filing.rows().get(0), "0.00", "10.80", "10.80");
    assertHeads(filing.rows().get(1), "0.00", "86.40", "86.40");
    View liability = build("gst-liability", books);
    assertHeads(liability.rows().get(1), "0.00", "1.20", "1.20");
    assertHeads(liability.rows().get(2), "0.00", "86.40", "86.40");
    assertHeads(liability.rows().get(3), "0.00", "21.60", "21.60");
    assertThat(liability.rows().get(5).get("tax")).isEqualTo("75.60");
    assertThat(build("credit-notes", books).rows().get(0).get("igst")).isEqualTo("1.20");
  }

  private static void assertHeads(Map<String, Object> row, String half, String igst, String tax) {
    assertThat(row.get("cgst")).isEqualTo(half);
    assertThat(row.get("sgst")).isEqualTo(half);
    assertThat(row.get("igst")).isEqualTo(igst);
    assertThat(row.get("tax")).isEqualTo(tax);
  }

  private static ReportBooks bought(
      ReportBooks at,
      List<ReportBooks.Purchase> purchases,
      List<ReportBooks.PurchaseReturn> returns) {
    return new ReportBooks(
        at.bills(),
        at.saleReturns(),
        purchases,
        returns,
        at.expenses(),
        at.repayments(),
        at.payments(),
        at.products(),
        at.offers(),
        at.udhaar(),
        at.hospitalReceipts(),
        at.suppliers(),
        at.movements(),
        at.cashOpening(),
        at.cashOpeningSet());
  }

  private static ReportBooks.HospitalReceipt received(String amount, String mode) {
    return new ReportBooks.HospitalReceipt(
        UUID.randomUUID(), "HR-" + mode, "City", PHONE, AT, DAY, new BigDecimal(amount), mode);
  }

  private static ReportBooks receipts(ReportBooks at, List<ReportBooks.HospitalReceipt> receipts) {
    return new ReportBooks(
        at.bills(),
        at.saleReturns(),
        at.purchases(),
        at.purchaseReturns(),
        at.expenses(),
        at.repayments(),
        at.payments(),
        at.products(),
        at.offers(),
        at.udhaar(),
        receipts,
        at.suppliers(),
        at.movements(),
        at.cashOpening(),
        at.cashOpeningSet());
  }

  private static Map<String, Object> row(View view, String section) {
    return view.rows().stream()
        .filter(row -> section.equals(row.get("section")))
        .findFirst()
        .orElseThrow();
  }

  private static View build(String id, ReportBooks books) {
    return ReportWorksheets.build(
        id, books, DAY.minusDays(5), DAY.plusDays(5), DAY, ZoneId.of("Asia/Kolkata"));
  }

  private static Bill bill(
      String number,
      String channel,
      String tender,
      String payable,
      String paid,
      String gstin,
      boolean interstate) {
    return new Bill(
        UUID.randomUUID(),
        number,
        "Asha",
        PHONE,
        channel,
        "hospital".equals(channel) ? UUID.randomUUID() : null,
        tender,
        AT,
        DAY,
        new BigDecimal(payable),
        new BigDecimal(paid),
        List.of(
            new Line(
                0, "p1", "Crocin", 10, 0, 12, new BigDecimal(payable), new BigDecimal("5.00"))),
        ReportMoney.ZERO,
        ReportMoney.ZERO,
        "",
        null,
        "",
        gstin,
        interstate);
  }

  private static SaleReturn back(Bill bill, String amount, String refunded) {
    return new SaleReturn(
        bill.id(),
        "SRT-" + bill.number(),
        bill.number(),
        bill.party(),
        bill.phone(),
        bill.tender(),
        AT,
        DAY,
        new BigDecimal(amount),
        List.of(new ReturnLine(0, 1, new BigDecimal(amount))),
        new BigDecimal(refunded));
  }

  private static Expense spent(String amount, String mode) {
    return new Expense("E-" + amount, DAY, "Shop", "Rent", mode, new BigDecimal(amount), 0);
  }

  private static ReportBooks books(
      List<Bill> bills,
      List<SaleReturn> returns,
      List<Repayment> repayments,
      List<Expense> expenses,
      List<Payment> payments) {
    List<Udhaar> dues =
        bills.stream()
            .filter(bill -> "udhaar".equals(bill.tender()) && bill.hospitalId() == null)
            .map(
                bill ->
                    new Udhaar(
                        PHONE, bill.number(), AT, DAY, bill.payable(), new BigDecimal("0.00")))
            .toList();
    return new ReportBooks(
        bills,
        returns,
        List.of(),
        List.of(),
        expenses,
        repayments,
        payments,
        List.of(),
        List.of(),
        dues,
        List.of());
  }

  private static Repayment repaid(String amount, String mode) {
    return new Repayment("R-" + amount, PHONE, AT, DAY, new BigDecimal(amount), mode);
  }

  private static Payment paid(String amount, String mode) {
    return new Payment("P-" + amount, "North", AT, DAY, new BigDecimal(amount), mode);
  }
}
