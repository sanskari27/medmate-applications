package in.medmate.pharmacy.application.reports;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.reports.ReportWorksheets.View;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportCoverageTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final LocalDate TODAY = LocalDate.of(2026, 11, 13);
  private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
  private static final LocalDate TO = LocalDate.of(2026, 11, 30);
  private static final UUID BILL = UUID.fromString("00000000-0000-0000-0000-000000000101");
  private static final UUID CREDIT = UUID.fromString("00000000-0000-0000-0000-000000000102");
  private static final UUID HOSPITAL = UUID.fromString("00000000-0000-0000-0000-000000000103");
  private static final UUID MISSING = UUID.fromString("00000000-0000-0000-0000-000000000199");

  @Test
  void newWorksheetsCoverReturnsStockAndFilters() {
    new SaleLines.Move(
        FROM,
        "INV-C",
        "9",
        "Ada",
        "cash",
        "med-a",
        "Crocin",
        1,
        18,
        money("118.00"),
        money("40.00"),
        money("118.00"));
    ReportBooks books = books();
    assertThat(build("cash-book", books).note()).contains("Opening cash is the stored");
    assertThat(build("cash-book", books).rows())
        .anyMatch(row -> "Sale refund".equals(row.get("type")))
        .anyMatch(row -> "Hospital collection".equals(row.get("type")));
    View gst = build("gst-liability", books);
    assertThat(gst.rows()).hasSize(6);
    assertThat(gst.totals()).isNull();
    View pack = build("gstr1-pack", books);
    assertThat(pack.rows()).noneMatch(row -> "CDNR".equals(row.get("section")));
    View expiry = build("expiry", books);
    assertThat(expiry.rows())
        .anyMatch(row -> "Expired".equals(row.get("status")))
        .anyMatch(row -> "Expiring".equals(row.get("status")))
        .anyMatch(row -> "OK".equals(row.get("status")));
    assertThat(build("stock-ledger", books).rows()).isNotEmpty();
    View dead = build("dead-stock", books);
    assertThat(dead.rows())
        .anyMatch(row -> "Never".equals(row.get("lastSold")))
        .anyMatch(row -> "90–179".equals(row.get("band")))
        .anyMatch(row -> "180+".equals(row.get("band")));
    assertThat(build("supplier-ageing", books).rows()).isNotEmpty();
    assertThat(build("discount-analysis", books).rows()).isNotEmpty();
    assertThat(build("purchase-hsn", books).rows()).isNotEmpty();
    assertThat(build("doctor-sales", books).rows())
        .anyMatch(row -> "Dr Rao".equals(row.get("doctor")))
        .anyMatch(row -> "No Rx".equals(row.get("doctor")));
    assertThat(build("hourly-sales", books).rows()).isNotEmpty();
    assertThat(build("hospital-split", books).rows()).hasSize(2);

    ReportBooks sliced = ReportSlice.keep(books, "retail", "cash", "med-a", "Ada");
    assertThat(sliced.bills()).isNotEmpty();
    assertThat(ReportSlice.keep(books, null, null, "missing", null).bills()).isEmpty();
    assertThat(ReportSlice.keep(books, null, null, "missing", null).purchases()).isEmpty();
    assertThat(ReportSlice.keep(books, "  ", "  ", "  ", "  ").bills()).isEqualTo(books.bills());
    ReportBooks returns = ReportSlice.keep(books, null, "return", null, null);
    assertThat(returns.returnsOnly()).isTrue();
    assertThat(build("sales-register", returns).rows())
        .allMatch(row -> "Return".equals(row.get("tender")));
    assertThat(build("gstr1", returns).rows()).isNotEmpty();

    ReportBooks edges = edges();
    assertThat(build("gstr1-pack", edges).rows())
        .noneMatch(row -> "CDNR".equals(row.get("section")));
    assertThat(build("gst-liability", edges).rows().get(5).get("line").toString())
        .contains("payable");
    assertThat(build("expiry", edges).rows()).isNotEmpty();
    assertThat(build("stock-ledger", edges).note()).contains("No stock");
    assertThat(build("dead-stock", edges).rows()).isEmpty();
    assertThat(build("supplier-ageing", edges).rows()).isEmpty();
    assertThat(build("discount-analysis", edges).note()).contains("No discounts");
    assertThat(build("purchase-hsn", edges).note()).contains("No inward");
    assertThat(build("cash-book", edges).note()).contains("not set");
    ReportBooks creditGst =
        new ReportBooks(
            List.of(),
            List.of(),
            List.of(
                new ReportBooks.Purchase(
                    "PUR-C",
                    "North",
                    "C",
                    at("2026-11-02T04:30:00Z"),
                    LocalDate.parse("2026-11-02"),
                    11,
                    List.of(new ReportBooks.PurchaseLine(0, "five", 1, 0, money("10.00"), 5)))),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            money("0.00"),
            false,
            false);
    assertThat(build("gst-liability", creditGst).rows().get(5).get("line").toString())
        .contains("credit");

    ReportBooks gaps = gaps();
    assertThat(build("audit-trail", books).rows()).isNotEmpty();
    assertThat(build("audit-trail", gaps).rows()).isNotEmpty();
    assertThat(build("bill-wise-profit", gaps).rows()).isNotEmpty();
    assertThat(build("sales-register", gaps).rows())
        .anyMatch(row -> "RET-X".equals(row.get("invoice")))
        .anyMatch(row -> "RET-P".equals(row.get("invoice")));
    assertThat(build("purchase-register", gaps).rows()).isNotEmpty();
    assertThat(build("credit-notes", gaps).rows())
        .anyMatch(row -> "RET-X".equals(row.get("note")))
        .anyMatch(row -> "RET-P".equals(row.get("note")));
    assertThat(build("payable-outstanding", gaps).rows()).isNotEmpty();
    assertThat(build("cash-book", gaps).rows()).isNotEmpty();
    assertThat(build("gstr1-pack", gaps).rows()).isNotEmpty();
    assertThat(build("dead-stock", gaps).rows()).isNotEmpty();
    assertThat(build("discount-analysis", gaps).rows()).isNotEmpty();
    assertThat(build("hospital-split", gaps).rows()).isNotEmpty();
    assertThat(build("party-ledger", gaps).rows()).isNotEmpty();
    assertThat(build("party-outstanding", gaps).rows()).isNotEmpty();
    assertThat(build("daybook", gaps).rows()).isNotEmpty();
    assertThat(build("gst-liability", gaps).rows()).hasSize(6);
    assertThat(build("gstr1", gaps).rows()).isNotEmpty();
    assertThat(ReportSlice.keep(gaps, null, null, null, "North").purchases()).isNotEmpty();
    assertThat(ReportSlice.keep(gaps, null, null, "five", null).purchases()).isNotEmpty();
    assertThat(ReportSlice.keep(gaps, null, null, "missing", null).purchases()).isEmpty();
    assertThat(ReportSlice.keep(gaps, null, null, null, "29ABCDE").purchases()).isNotEmpty();
    assertThat(ReportSlice.keep(gaps, null, "cash", null, null).bills()).isNotEmpty();
  }

  private static View build(String id, ReportBooks books) {
    return build(id, books, FROM, TO);
  }

  private static View build(String id, ReportBooks books, LocalDate from, LocalDate to) {
    return ReportWorksheets.build(id, books, from, to, TODAY, ZONE);
  }

  private static ReportBooks books() {
    ReportBooks.Line sold =
        new ReportBooks.Line(
            0,
            "med-a",
            "Crocin",
            2,
            0,
            18,
            money("236.00"),
            money("40.00"),
            "300490",
            "B1",
            0,
            0,
            10,
            money("5.00"),
            "OFR-1");
    ReportBooks.Line blankHsn =
        new ReportBooks.Line(1, "zinc", "Zinc", 1, 0, 0, money("10.00"), money("4.00"), "", "Z1");
    return new ReportBooks(
        List.of(
            new ReportBooks.Bill(
                BILL,
                "INV-C",
                "Ada",
                "9886012345",
                "counter",
                null,
                "cash",
                at("2026-11-02T04:30:00Z"),
                LocalDate.parse("2026-11-02"),
                money("246.00"),
                money("246.00"),
                List.of(sold, blankHsn),
                money("0.00"),
                money("2.00"),
                "Dr Rao",
                UUID.fromString("00000000-0000-0000-0000-0000000000aa")),
            new ReportBooks.Bill(
                CREDIT,
                "INV-U",
                "Beena",
                "9886011111",
                "counter",
                null,
                "udhaar",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                money("118.00"),
                money("0.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "med-a", "Crocin", 1, 0, 18, money("118.00"), money("40.00"))),
                money("0.00"),
                money("0.00"),
                "",
                null),
            new ReportBooks.Bill(
                HOSPITAL,
                "INV-H",
                "City Care",
                "9999999999",
                "hospital",
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "hospital",
                at("2026-11-04T04:30:00Z"),
                LocalDate.parse("2026-11-04"),
                money("50.00"),
                money("0.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "med-a", "Crocin", 1, 0, 18, money("50.00"), money("40.00"))),
                money("0.00"),
                money("0.00"),
                null,
                null),
            new ReportBooks.Bill(
                UUID.fromString("00000000-0000-0000-0000-000000000104"),
                "INV-I",
                "Ada",
                "9886012345",
                "counter",
                null,
                "cash",
                at("2026-07-16T04:30:00Z"),
                LocalDate.parse("2026-07-16"),
                money("10.00"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "idle", "Idle", 1, 0, 0, money("10.00"), money("6.00"))))),
        List.of(
            new ReportBooks.SaleReturn(
                BILL,
                "RET-C",
                "INV-C",
                "Ada",
                "9886012345",
                "cash",
                at("2026-11-05T04:30:00Z"),
                LocalDate.parse("2026-11-05"),
                money("118.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, money("118.00")))),
            new ReportBooks.SaleReturn(
                CREDIT,
                "RET-U",
                "INV-U",
                "Beena",
                "9886011111",
                "udhaar",
                at("2026-11-06T04:30:00Z"),
                LocalDate.parse("2026-11-06"),
                money("20.00"),
                List.of(new ReportBooks.ReturnLine(0, 0, money("20.00"), 1))),
            new ReportBooks.SaleReturn(
                MISSING,
                "RET-X",
                "NONE",
                "Ghost",
                "9000000000",
                "cash",
                at("2026-11-07T04:30:00Z"),
                LocalDate.parse("2026-11-07"),
                money("5.00"),
                List.of(new ReportBooks.ReturnLine(9, 1, money("5.00"))))),
        List.of(
            new ReportBooks.Purchase(
                "PUR-1",
                "North",
                "INV-9",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                112,
                List.of(new ReportBooks.PurchaseLine(0, "med-a", 10, 2, money("10.00"), 12)),
                "29ABCDE1234F1Z5",
                LocalDate.parse("2026-11-03")),
            new ReportBooks.Purchase(
                "PUR-0",
                "North",
                "INV-0",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                0,
                List.of(new ReportBooks.PurchaseLine(0, "void", 0, 1, money("10.00"), 12)))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "PRET-1",
                "PUR-1",
                "North",
                at("2026-11-08T04:30:00Z"),
                LocalDate.parse("2026-11-08"),
                45,
                List.of(new ReportBooks.PurchaseReturnLine(0, 4, 0)),
                money("40.00"),
                money("4.80"),
                money("44.80")),
            new ReportBooks.PurchaseReturn(
                "PRET-X",
                "PUR-MISSING",
                "North",
                at("2026-11-08T04:30:00Z"),
                LocalDate.parse("2026-11-08"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(3, 1, 0)),
                money("1.00"),
                money("0.00"),
                money("1.00"))),
        List.of(
            new ReportBooks.Expense(
                "EXP-1",
                LocalDate.parse("2026-11-10"),
                "Landlord",
                "Rent Expense",
                "cash",
                money("118.00"),
                18),
            new ReportBooks.Expense(
                "EXP-0",
                LocalDate.parse("2026-11-10"),
                "Power",
                "Utilities",
                "cash",
                money("50.00"),
                0),
            new ReportBooks.Expense(
                "EXP-OLD",
                LocalDate.parse("2026-10-01"),
                "Old",
                "Rent Expense",
                "cash",
                money("10.00"),
                18)),
        List.of(
            new ReportBooks.Repayment(
                "CR-1",
                "9886011111",
                at("2026-11-06T04:30:00Z"),
                LocalDate.parse("2026-11-06"),
                money("50.00"),
                "upi")),
        List.of(
            new ReportBooks.Payment(
                "TXN-1",
                "North",
                at("2026-11-07T04:30:00Z"),
                LocalDate.parse("2026-11-07"),
                money("20.00"),
                "cash")),
        List.of(
            product(
                "med-a",
                "Crocin",
                "300490",
                batch("B1", "2026-10", 2, "10.00"),
                batch("B2", "2026-12", 3, "10.00"),
                batch("B3", "2028-01", 4, "10.00"),
                batch("B0", "2027-01", 0, "10.00")),
            product("slow", "Slow", null, batch("S1", "2027-06", 2, "8.00")),
            product("idle", "Idle", "3004", batch("I1", "2027-06", 1, "6.00")),
            product("dead", "Dead", "", batch("D1", "bad", 1, "5.00")),
            product("gone", "Gone", "3004", batch("G1", "2027-01", 0, "1.00"))),
        List.of(),
        List.of(),
        List.of(
            new ReportBooks.HospitalReceipt(
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "HR-1",
                "City Care",
                "9999999999",
                at("2026-11-09T04:30:00Z"),
                LocalDate.parse("2026-11-09"),
                money("10.00"),
                "cash")),
        List.of(),
        List.of(
            new ReportBooks.Movement(
                LocalDate.parse("2026-11-03"),
                at("2026-11-03T04:30:00Z"),
                "med-a",
                "B1",
                "purchase",
                10,
                2,
                0,
                0,
                money("10.00"),
                "PUR-1"),
            new ReportBooks.Movement(
                LocalDate.parse("2026-10-01"),
                at("2026-10-01T04:30:00Z"),
                "ghost",
                "B9",
                "sale",
                1,
                0,
                0,
                0,
                money("1.00"),
                "INV-OLD"),
            new ReportBooks.Movement(
                LocalDate.parse("2026-11-04"),
                at("2026-11-04T04:30:00Z"),
                "ghost",
                "B9",
                "sale",
                1,
                0,
                1,
                0,
                money("1.00"),
                "INV-G")),
        money("100.00"),
        true,
        false);
  }

  private static ReportBooks edges() {
    UUID recent = UUID.fromString("00000000-0000-0000-0000-000000000201");
    return new ReportBooks(
        List.of(
            new ReportBooks.Bill(
                recent,
                "INV-R",
                "Ada",
                "9886012345",
                "counter",
                null,
                "cash",
                at("2026-11-10T04:30:00Z"),
                LocalDate.parse("2026-11-10"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "fresh", "Fresh", 1, 0, 0, money("10.00"), money("1.00")))),
            new ReportBooks.Bill(
                UUID.fromString("00000000-0000-0000-0000-000000000202"),
                "INV-Z",
                "Ada",
                "9886012345",
                "counter",
                null,
                "cash",
                at("2026-10-01T04:30:00Z"),
                LocalDate.parse("2026-10-01"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "zero", "Zero", 1, 2, 0, money("10.00"), money("1.00"))))),
        List.of(
            new ReportBooks.SaleReturn(
                MISSING,
                "RET-Z",
                "NONE",
                "Ghost",
                "",
                "cash",
                at("2026-11-11T04:30:00Z"),
                LocalDate.parse("2026-11-11"),
                money("500.00"),
                List.of(new ReportBooks.ReturnLine(0, 1, money("500.00"))))),
        List.of(
            new ReportBooks.Purchase(
                "PUR-Z",
                "North",
                "Z",
                at("2026-11-02T04:30:00Z"),
                LocalDate.parse("2026-11-02"),
                10,
                List.of(new ReportBooks.PurchaseLine(0, "five", 1, 0, money("10.00"), 5)))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "PRET-Z",
                "PUR-Z",
                "North",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                20,
                List.of(new ReportBooks.PurchaseReturnLine(0, 1, 0)),
                money("10.00"),
                money("0.50"),
                money("10.50"))),
        List.of(),
        List.of(),
        List.of(),
        List.of(
            product("fresh", "Fresh", "3004", batch("F1", "2027-01", 1, "1.00")),
            product("zero", "Zero", "3004", batch("Z1", "2027-01", 0, "1.00"))),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(
            new ReportBooks.Movement(
                LocalDate.parse("2026-10-01"),
                at("2026-10-01T04:30:00Z"),
                "fresh",
                "F1",
                "sale",
                1,
                0,
                0,
                0,
                money("1.00"),
                "INV-OLD")),
        money("0.00"),
        false,
        false);
  }

  private static ReportBooks gaps() {
    UUID sold = UUID.fromString("00000000-0000-0000-0000-000000000301");
    UUID hospital = UUID.fromString("00000000-0000-0000-0000-000000000302");
    UUID reverse = UUID.fromString("00000000-0000-0000-0000-000000000303");
    UUID older = UUID.fromString("00000000-0000-0000-0000-000000000304");
    return new ReportBooks(
        List.of(
            new ReportBooks.Bill(
                sold,
                "INV-G",
                "Ada",
                "9886012345",
                "counter",
                null,
                null,
                at("2026-11-12T04:30:00Z"),
                LocalDate.parse("2026-11-12"),
                money("20.00"),
                money("20.00"),
                List.of(
                    new ReportBooks.Line(
                        0,
                        "gap",
                        "Gap",
                        1,
                        0,
                        0,
                        money("10.00"),
                        money("4.00"),
                        "",
                        "G1",
                        0,
                        2,
                        10,
                        money("0.00"),
                        ""),
                    new ReportBooks.Line(
                        1,
                        "plain",
                        "Plain",
                        1,
                        0,
                        0,
                        money("10.00"),
                        money("4.00"),
                        "3004",
                        "P1",
                        0,
                        0,
                        10,
                        money("1.00"),
                        ""),
                    new ReportBooks.Line(
                        2,
                        "offer",
                        "Offer",
                        1,
                        0,
                        0,
                        money("10.00"),
                        money("4.00"),
                        "3004",
                        "O1",
                        0,
                        0,
                        10,
                        money("0.00"),
                        "OFR-1"),
                    new ReportBooks.Line(
                        3,
                        "null-offer",
                        "Null offer",
                        1,
                        0,
                        0,
                        money("10.00"),
                        money("4.00"),
                        "3004",
                        "N1",
                        0,
                        0,
                        10,
                        money("0.00"),
                        null)),
                money("0.00"),
                money("2.00"),
                "",
                null),
            new ReportBooks.Bill(
                hospital,
                "INV-H0",
                "City Care",
                "9999999999",
                "hospital",
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "hospital",
                at("2026-11-12T05:30:00Z"),
                LocalDate.parse("2026-11-12"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(0, "gap", "Gap", 1, 0, 0, money("10.00"), money("4.00")))),
            new ReportBooks.Bill(
                UUID.fromString("00000000-0000-0000-0000-000000000305"),
                "INV-HN",
                "Ward",
                "9886000000",
                "hospital",
                null,
                "hospital",
                at("2026-11-12T06:30:00Z"),
                LocalDate.parse("2026-11-12"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(0, "gap", "Gap", 1, 0, 0, money("10.00"), money("4.00")))),
            new ReportBooks.Bill(
                reverse,
                "INV-R0",
                "Ada",
                "9886012345",
                null,
                null,
                "cash",
                at("2026-11-13T04:30:00Z"),
                LocalDate.parse("2026-11-13"),
                money("10.00"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "rev", "Rev", 1, 0, 5, money("10.50"), money("4.00"), "3004", "R1"),
                    new ReportBooks.Line(
                        1, "blank", "Blank", 1, 0, 0, money("1.00"), money("1.00")),
                    new ReportBooks.Line(2, "nil", "Nil", 1, 0, 0, money("1.00"), money("1.00")))),
            new ReportBooks.Bill(
                older,
                "INV-OLD",
                "Ada",
                "9886012345",
                "counter",
                null,
                "cash",
                at("2026-11-01T04:30:00Z"),
                LocalDate.parse("2026-11-01"),
                money("10.00"),
                money("10.00"),
                List.of(
                    new ReportBooks.Line(
                        0, "gap", "Gap", 1, 0, 0, money("10.00"), money("4.00"))))),
        List.of(
            new ReportBooks.SaleReturn(
                MISSING,
                "RET-X",
                "NONE",
                "Ghost",
                "9000000000",
                "cash",
                at("2026-11-14T04:30:00Z"),
                LocalDate.parse("2026-11-14"),
                money("5.00"),
                List.of(new ReportBooks.ReturnLine(9, 1, money("5.00")))),
            new ReportBooks.SaleReturn(
                sold,
                "RET-P",
                "INV-G",
                "Ada",
                "9886012345",
                "cash",
                at("2026-11-15T04:30:00Z"),
                LocalDate.parse("2026-11-15"),
                money("5.00"),
                List.of(new ReportBooks.ReturnLine(9, 1, money("5.00")))),
            new ReportBooks.SaleReturn(
                reverse,
                "RET-R0",
                "INV-R0",
                "Ada",
                "9886012345",
                "cash",
                at("2026-11-16T04:30:00Z"),
                LocalDate.parse("2026-11-16"),
                money("10.50"),
                List.of(new ReportBooks.ReturnLine(0, 1, money("10.50"))))),
        List.of(
            new ReportBooks.Purchase(
                "PUR-G",
                "North",
                "INV-G",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                11,
                List.of(new ReportBooks.PurchaseLine(0, "five", 1, 0, money("10.00"), 5)),
                "29ABCDE1234F1Z5",
                LocalDate.parse("2026-11-03")),
            new ReportBooks.Purchase(
                "PUR-S",
                "South",
                "INV-S",
                at("2026-11-03T04:30:00Z"),
                LocalDate.parse("2026-11-03"),
                11,
                List.of(new ReportBooks.PurchaseLine(0, "five", 1, 0, money("10.00"), 5)),
                "29ZZZZZ1234F1Z5",
                LocalDate.parse("2026-11-03"))),
        List.of(
            new ReportBooks.PurchaseReturn(
                "PRET-G",
                "PUR-G",
                "North",
                at("2026-11-08T04:30:00Z"),
                LocalDate.parse("2026-11-08"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(9, 1, 0)),
                money("1.00"),
                money("0.00"),
                money("1.00")),
            new ReportBooks.PurchaseReturn(
                "PRET-M",
                "PUR-MISSING",
                "East",
                at("2026-11-08T04:30:00Z"),
                LocalDate.parse("2026-11-08"),
                1,
                List.of(new ReportBooks.PurchaseReturnLine(0, 1, 0)),
                money("1.00"),
                money("0.00"),
                money("1.00"))),
        List.of(
            new ReportBooks.Expense(
                "EXP-OLD",
                LocalDate.parse("2026-10-01"),
                "Old",
                "Rent Expense",
                "cash",
                money("10.00"),
                18)),
        List.of(
            new ReportBooks.Repayment(
                "CR-OLD",
                "9886011111",
                at("2026-10-06T04:30:00Z"),
                LocalDate.parse("2026-10-06"),
                money("5.00"),
                "cash")),
        List.of(
            new ReportBooks.Payment(
                "TXN-E",
                "East",
                at("2026-11-07T04:30:00Z"),
                LocalDate.parse("2026-11-07"),
                money("2.00"),
                "cash"),
            new ReportBooks.Payment(
                "TXN-OLD",
                "North",
                at("2026-10-07T04:30:00Z"),
                LocalDate.parse("2026-10-07"),
                money("2.00"),
                "cash")),
        List.of(
            product("gap", "Gap", "3004", batch("G1", "2027-06", 2, "4.00")),
            new ReportBooks.Product(
                "blank",
                "Blank",
                null,
                null,
                1,
                null,
                "",
                List.of(batch("B1", "2027-06", 1, "1.00"))),
            new ReportBooks.Product(
                "nil",
                "Nil",
                null,
                null,
                1,
                null,
                null,
                List.of(batch("N1", "2027-06", 1, "1.00"))),
            product("dust", "Dust", "3004", batch("D1", "2027-06", 1, "1.00"))),
        List.of(),
        List.of(),
        List.of(
            new ReportBooks.HospitalReceipt(
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "HR-A",
                "City Care",
                "9999999999",
                at("2026-11-09T04:30:00Z"),
                LocalDate.parse("2026-11-09"),
                money("4.00"),
                "cash"),
            new ReportBooks.HospitalReceipt(
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "HR-B",
                "City Care",
                "9999999999",
                at("2026-11-09T05:30:00Z"),
                LocalDate.parse("2026-11-09"),
                money("6.00"),
                "cash"),
            new ReportBooks.HospitalReceipt(
                UUID.fromString("00000000-0000-0000-0000-0000000000b1"),
                "HR-OLD",
                "City Care",
                "9999999999",
                at("2026-10-09T04:30:00Z"),
                LocalDate.parse("2026-10-09"),
                money("1.00"),
                "cash")),
        List.of(
            new ReportBooks.Supplier("DST-N", "North", "29ABCDE1234F1Z5", "9000000001", 10),
            new ReportBooks.Supplier("DST-S", "South", "29ZZZZZ1234F1Z5", "9000000002", 10)),
        List.of(),
        money("0.00"),
        false,
        false);
  }

  private static ReportBooks.Product product(
      String id, String name, String hsn, ReportBooks.Batch... batches) {
    return new ReportBooks.Product(id, name, null, null, 1, null, hsn, List.of(batches));
  }

  private static ReportBooks.Batch batch(String batchNo, String expiry, int qty, String rate) {
    return new ReportBooks.Batch(
        batchNo, expiry, qty, money(rate), money("20.00"), 12, qty, 0, false, 10);
  }

  private static Instant at(String instant) {
    return Instant.parse(instant);
  }

  private static BigDecimal money(String value) {
    return new BigDecimal(value);
  }
}
