package in.medmate.pharmacy.domain.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.reports.ReportMoney.Charge;
import in.medmate.pharmacy.domain.reports.ReportMoney.Open;
import in.medmate.pharmacy.domain.reports.ReportMoney.Split;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportMoneyTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 13);

  @Test
  void saleSlabsBackOutGstAndSgstKeepsTheOddPaise() {
    new ReportMoney();
    assertThat(ReportMoney.meta("balance-sheet")).isNull();
    assertThat(ReportMoney.meta("gstr1").name()).isEqualTo("GSTR-1 (sales)");
    assertThat(ReportMoney.meta("gstr3b").name()).isEqualTo("GSTR-3B");
    assertThat(ReportMoney.meta("low-stock").snapshot()).isTrue();
    assertThat(ReportMoney.meta("party-ledger").snapshot()).isFalse();
    assertThat(ReportMoney.expenses("expense-category")).isTrue();
    assertThat(ReportMoney.expenses("expense-transaction")).isTrue();
    assertThat(ReportMoney.expenses("gstr2")).isFalse();

    assertSale("118.00", 0, "118.00", "0.00", "0.00", "118.00");
    assertSale("100.00", 5, "95.24", "2.38", "2.38", "100.00");
    assertSale("112.00", 12, "100.00", "6.00", "6.00", "112.00");
    assertSale("118.00", 18, "100.00", "9.00", "9.00", "118.00");
    assertSale("128.00", 28, "100.00", "14.00", "14.00", "128.00");
    assertSale("-118.00", 18, "-100.00", "-9.00", "-9.00", "-118.00");

    Split odd = ReportMoney.purchase(new BigDecimal("0.10"), 1, 0, 5, BigDecimal.ZERO, false);
    assertThat(ReportMoney.text(odd.tax())).isEqualTo("0.01");
    assertThat(ReportMoney.text(odd.cgst())).isEqualTo("0.01");
    assertThat(ReportMoney.text(odd.sgst())).isEqualTo("0.00");
  }

  @Test
  void purchaseGstIgnoresFreeQuantity() {
    Split charged =
        ReportMoney.purchase(new BigDecimal("10.00"), 10, 2, 12, BigDecimal.ZERO, false);
    assertThat(ReportMoney.text(charged.taxable())).isEqualTo("100.00");
    assertThat(ReportMoney.text(charged.tax())).isEqualTo("12.00");
    assertThat(ReportMoney.text(charged.total())).isEqualTo("112.00");
    Split freeOnly =
        ReportMoney.purchase(new BigDecimal("10.00"), 0, 5, 18, BigDecimal.ZERO, false);
    assertThat(freeOnly.taxable()).isEqualByComparingTo("0.00");
    assertThat(freeOnly.tax()).isEqualByComparingTo("0.00");
    Split exempt = ReportMoney.purchase(new BigDecimal("10.00"), 2, 1, 0, BigDecimal.ZERO, false);
    assertThat(exempt.taxable()).isEqualByComparingTo("20.00");
    assertThat(exempt.tax()).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.purchase(null, 1, 0, 5, BigDecimal.ZERO, false).taxable())
        .isEqualByComparingTo("0.00");
  }

  @Test
  void cogsUsesTheFrozenRate() {
    assertThat(ReportMoney.cogs(null, 4)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 0)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 2)).isEqualByComparingTo("100.00");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), -1)).isEqualByComparingTo("-50.00");
    assertThat(ReportMoney.kept(new BigDecimal("236.00"), 2, 1)).isEqualByComparingTo("118.00");
    assertThat(ReportMoney.kept(new BigDecimal("118.00"), 1, 0)).isEqualByComparingTo("118.00");
    assertThat(ReportMoney.kept(new BigDecimal("118.00"), 1, 1)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.kept(new BigDecimal("118.00"), 0, 0)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.kept(new BigDecimal("11.80"), 0, 0, 2, 0)).isEqualByComparingTo("11.80");
    assertThat(ReportMoney.kept(new BigDecimal("17.70"), 1, 0, 2, 1)).isEqualByComparingTo("11.80");
    assertThat(ReportMoney.kept(new BigDecimal("11.80"), 0, 0, 2, 1)).isEqualByComparingTo("5.90");
    assertThat(ReportMoney.kept(new BigDecimal("118.00"), 2, 0, 0, 1))
        .isEqualByComparingTo("59.00");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 1, 2, null)).isEqualByComparingTo("50.00");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 1, 2, 0)).isEqualByComparingTo("50.00");
    assertThat(ReportMoney.stockValue(1, new BigDecimal("10.00"), 2, false, 10))
        .isEqualByComparingTo("10.00");
    assertThat(ReportMoney.stockValue(1, new BigDecimal("10.00"), 2, true, null))
        .isEqualByComparingTo("10.00");
    assertThat(ReportMoney.stockValue(1, new BigDecimal("10.00"), 2, true, 0))
        .isEqualByComparingTo("10.00");
    assertThat(ReportMoney.stockValue(1, null, 2, true, 10)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.mode("return")).isEqualTo("Return");
    assertThat(ReportMoney.cogs(new BigDecimal("50.00"), 0, 2, 10)).isEqualByComparingTo("10.00");
    assertThat(ReportMoney.stockValue(0, new BigDecimal("539.00"), 0, false, 10))
        .isEqualByComparingTo("0.00");
    assertThat(ReportMoney.stockValue(0, new BigDecimal("50.00"), 62, true, 10))
        .isEqualByComparingTo("310.00");
    assertThat(ReportMoney.money(null)).isEqualByComparingTo("0.00");
    assertThat(ReportMoney.text(new BigDecimal("1.005"))).isEqualTo("1.01");
  }

  @Test
  void outstandingIsUdhaarOnlyAfterReturnsAndRepayments() {
    List<Open> open =
        ReportMoney.udhaar(
            List.of(
                charge("cash", "9886012345", "Ada", "INV-1", "2026-11-02", "236.00", "0.00"),
                charge("udhaar", "9886011111", "Beena", "INV-2", "2026-10-01", "118.00", "0.00"),
                charge("udhaar", "9886011111", "Beena", "INV-3", "2026-11-05", "118.00", "50.00"),
                charge("udhaar", "9000000000", "Cleared", "INV-9", "2026-01-01", "20.00", "0.00")),
            Map.of("9886011111", new BigDecimal("50.00"), "9000000000", new BigDecimal("100.00")),
            TODAY);
    assertThat(open).extracting(Open::number).containsExactly("INV-2", "INV-3");
    assertThat(open.get(0).outstanding()).isEqualByComparingTo("68.00");
    assertThat(open.get(0).ageDays()).isEqualTo(43);
    assertThat(open.get(0).bucket()).isEqualTo("31–60");
    assertThat(open.get(1).outstanding()).isEqualByComparingTo("68.00");
    assertThat(open.get(1).bucket()).isEqualTo("0–30");
    assertThat(ReportMoney.credit("udhaar")).isTrue();
    assertThat(ReportMoney.credit("hospital")).isTrue();
    assertThat(ReportMoney.credit("cash")).isFalse();
    assertThat(
            ReportMoney.collected(
                new BigDecimal("30.00"), new BigDecimal("10.00"), new BigDecimal("30.00")))
        .isEqualByComparingTo("10.00");
    assertThat(ReportMoney.collected(null, new BigDecimal("10.00"), new BigDecimal("30.00")))
        .isEqualByComparingTo("0.00");
    assertThat(
            ReportMoney.collected(
                new BigDecimal("0.00"), new BigDecimal("10.00"), new BigDecimal("30.00")))
        .isEqualByComparingTo("0.00");
    assertThat(ReportMoney.collected(new BigDecimal("30.00"), new BigDecimal("10.00"), null))
        .isEqualByComparingTo("0.00");
    assertThat(ReportMoney.collected(new BigDecimal("30.00"), null, new BigDecimal("30.00")))
        .isEqualByComparingTo("30.00");
    assertThat(
            ReportMoney.collected(
                new BigDecimal("30.00"), new BigDecimal("0.00"), new BigDecimal("30.00")))
        .isEqualByComparingTo("0.00");
    assertThat(
            ReportMoney.collected(
                new BigDecimal("30.00"), new BigDecimal("30.00"), new BigDecimal("30.00")))
        .isEqualByComparingTo("30.00");
    List<Open> hospitalTender =
        ReportMoney.udhaar(
            List.of(
                charge("hospital", "9886098765", "City", "INV-H", "2026-11-01", "200.00", "40.00"),
                charge("cash", "9886098765", "City", "INV-C", "2026-11-01", "10.00", "0.00")),
            Map.of("9886098765", new BigDecimal("50.00")),
            TODAY);
    assertThat(hospitalTender).extracting(Open::number).containsExactly("INV-H");
    assertThat(hospitalTender.get(0).outstanding()).isEqualByComparingTo("110.00");
    UUID hospitalId = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    List<Open> shared =
        ReportMoney.udhaar(
            List.of(
                charge(
                    "udhaar",
                    "9999999999",
                    "City Care",
                    "INV-H",
                    "2026-10-01",
                    "1000.00",
                    "0.00",
                    BillRules.HOSPITAL,
                    hospitalId),
                charge(
                    "udhaar",
                    "9999999999",
                    "Ada",
                    "INV-P",
                    "2026-11-01",
                    "200.00",
                    "0.00",
                    "counter",
                    null)),
            Map.of("9999999999", new BigDecimal("200.00")),
            Map.of(hospitalId, new BigDecimal("1000.00")),
            TODAY);
    assertThat(shared).isEmpty();
    List<Open> patientPaid =
        ReportMoney.udhaar(
            List.of(
                charge(
                    "udhaar",
                    "9999999999",
                    "City Care",
                    "INV-H",
                    "2026-10-01",
                    "1000.00",
                    "0.00",
                    BillRules.HOSPITAL,
                    hospitalId),
                charge(
                    "udhaar",
                    "9999999999",
                    "Ada",
                    "INV-P",
                    "2026-11-01",
                    "200.00",
                    "0.00",
                    "counter",
                    null)),
            Map.of("9999999999", new BigDecimal("200.00")),
            TODAY);
    assertThat(patientPaid).extracting(Open::number).containsExactly("INV-H");
    assertThat(patientPaid.get(0).outstanding()).isEqualByComparingTo("1000.00");
    List<Open> hospitalPaid =
        ReportMoney.udhaar(
            List.of(
                charge(
                    "udhaar",
                    "9999999999",
                    "City Care",
                    "INV-H",
                    "2026-10-01",
                    "1000.00",
                    "0.00",
                    BillRules.HOSPITAL,
                    hospitalId),
                charge(
                    "udhaar",
                    "9999999999",
                    "Ada",
                    "INV-P",
                    "2026-11-01",
                    "200.00",
                    "0.00",
                    "counter",
                    null)),
            Map.of(),
            Map.of(hospitalId, new BigDecimal("1000.00")),
            TODAY);
    assertThat(hospitalPaid).extracting(Open::number).containsExactly("INV-P");
    assertThat(hospitalPaid.get(0).outstanding()).isEqualByComparingTo("200.00");
    List<Open> noHospital =
        ReportMoney.udhaar(
            List.of(
                charge(
                    "udhaar",
                    "8888888888",
                    "Ward",
                    "INV-X",
                    "2026-10-01",
                    "50.00",
                    "0.00",
                    BillRules.HOSPITAL,
                    null)),
            Map.of(),
            Map.of(),
            TODAY);
    assertThat(noHospital).extracting(Open::number).containsExactly("INV-X");
    assertThat(noHospital.get(0).outstanding()).isEqualByComparingTo("50.00");
    assertThat(ReportMoney.age(LocalDate.of(2026, 11, 20), TODAY)).isZero();
    assertThat(ReportMoney.bucket(0)).isEqualTo("0–30");
    assertThat(ReportMoney.bucket(30)).isEqualTo("0–30");
    assertThat(ReportMoney.bucket(31)).isEqualTo("31–60");
    assertThat(ReportMoney.bucket(60)).isEqualTo("31–60");
    assertThat(ReportMoney.bucket(61)).isEqualTo("61–90");
    assertThat(ReportMoney.bucket(90)).isEqualTo("61–90");
    assertThat(ReportMoney.bucket(91)).isEqualTo("90+");
  }

  @Test
  void lowStockIsAboveZeroAndAtOrBelowReorder() {
    assertThat(ReportMoney.low(5, 20)).isTrue();
    assertThat(ReportMoney.low(20, 20)).isTrue();
    assertThat(ReportMoney.low(0, 5)).isFalse();
    assertThat(ReportMoney.low(21, 20)).isFalse();
    assertThat(ReportMoney.out(0)).isTrue();
    assertThat(ReportMoney.out(5)).isFalse();
  }

  @Test
  void windowLabelsModesAndCsv() {
    assertThat(ReportMoney.window(null, "  ", TODAY))
        .isEqualTo(new ReportMoney.Window(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
    assertThat(ReportMoney.window(" 2026-11-02 ", "2026-11-02", TODAY).from())
        .isEqualTo(LocalDate.of(2026, 11, 2));
    assertThat(ReportMoney.label(TODAY, TODAY)).isEqualTo("13 Nov 2026");
    assertThat(ReportMoney.label(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
        .isEqualTo("01 Nov 2026 – 30 Nov 2026");
    assertThat(ReportMoney.day(TODAY)).isEqualTo("13 Nov 2026");
    assertThat(ReportMoney.shortDay(TODAY)).isEqualTo("13 Nov 26");
    assertThatThrownBy(() -> ReportMoney.window("", "2026-11-01", TODAY))
        .isInstanceOf(ReportMoney.Invalid.class);
    assertThatThrownBy(() -> ReportMoney.window("2026-11-01", null, TODAY))
        .isInstanceOf(ReportMoney.Invalid.class)
        .hasMessage(ReportMoney.RANGE);
    assertThatThrownBy(() -> ReportMoney.window("2026-11-01", " ", TODAY))
        .isInstanceOf(ReportMoney.Invalid.class);
    assertThatThrownBy(() -> ReportMoney.window("nope", "2026-11-01", TODAY))
        .isInstanceOf(ReportMoney.Invalid.class);
    assertThatThrownBy(() -> ReportMoney.window("2026-11-30", "2026-11-01", TODAY))
        .isInstanceOf(ReportMoney.Invalid.class);
    assertThat(ReportMoney.dash(null)).isEqualTo("—");
    assertThat(ReportMoney.dash("  ")).isEqualTo("—");
    assertThat(ReportMoney.dash("A1")).isEqualTo("A1");
    assertThat(ReportMoney.mode(null)).isEqualTo("Recorded");
    assertThat(ReportMoney.mode("")).isEqualTo("Recorded");
    assertThat(ReportMoney.mode("cash")).isEqualTo("Cash");
    assertThat(ReportMoney.mode("upi")).isEqualTo("UPI");
    assertThat(ReportMoney.mode("card")).isEqualTo("Card");
    assertThat(ReportMoney.mode("cod")).isEqualTo("Cash on Delivery");
    assertThat(ReportMoney.mode("bank_transfer")).isEqualTo("Bank transfer");
    assertThat(ReportMoney.mode("udhaar")).isEqualTo("Udhaar");
    assertThat(ReportMoney.mode("paid")).isEqualTo("paid");
    assertThat(ReportMoney.bankSlot(null)).isEqualTo(-1);
    assertThat(ReportMoney.bankSlot("cash")).isZero();
    assertThat(ReportMoney.bankSlot("upi")).isEqualTo(1);
    assertThat(ReportMoney.bankSlot("card")).isEqualTo(2);
    assertThat(ReportMoney.bankSlot("cod")).isEqualTo(-1);
    assertThat(ReportMoney.csv(null)).isEmpty();
    assertThat(ReportMoney.csv("Ada")).isEqualTo("Ada");
    assertThat(ReportMoney.csv("A,B")).isEqualTo("\"A,B\"");
    assertThat(ReportMoney.csv("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
    assertThat(ReportMoney.csv("a\nb")).isEqualTo("\"a\nb\"");
    assertThat(ReportMoney.csv("a\rb")).isEqualTo("\"a\rb\"");
  }

  private static void assertSale(
      String inclusive, int gst, String taxable, String cgst, String sgst, String total) {
    Split split = ReportMoney.sale(new BigDecimal(inclusive), gst);
    assertThat(ReportMoney.text(split.taxable())).isEqualTo(taxable);
    assertThat(ReportMoney.text(split.cgst())).isEqualTo(cgst);
    assertThat(ReportMoney.text(split.sgst())).isEqualTo(sgst);
    assertThat(ReportMoney.text(split.total())).isEqualTo(total);
  }

  private static Charge charge(
      String tender,
      String phone,
      String name,
      String number,
      String day,
      String payable,
      String returned) {
    return charge(tender, phone, name, number, day, payable, returned, "counter", null);
  }

  private static Charge charge(
      String tender,
      String phone,
      String name,
      String number,
      String day,
      String payable,
      String returned,
      String channel,
      UUID hospitalId) {
    return new Charge(
        tender,
        phone,
        name,
        number,
        LocalDate.parse(day),
        new BigDecimal(payable),
        new BigDecimal(returned),
        channel,
        hospitalId);
  }

  @Test
  void theTaxOfAnotherStateIsAllIgst() {
    Split split =
        ReportMoney.purchase(new BigDecimal("100.00"), 10, 0, 12, new BigDecimal("10"), true);
    assertThat(split.taxable()).isEqualByComparingTo("900.00");
    assertThat(split.igst()).isEqualByComparingTo("108.00");
    assertThat(split.cgst()).isEqualByComparingTo("0.00");
    assertThat(split.sgst()).isEqualByComparingTo("0.00");
    assertThat(split.total()).isEqualByComparingTo("1008.00");
  }
}
