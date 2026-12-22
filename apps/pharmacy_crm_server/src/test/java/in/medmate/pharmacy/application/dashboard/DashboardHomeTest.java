package in.medmate.pharmacy.application.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.reports.DistributorDues;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Expense;
import in.medmate.pharmacy.application.reports.ReportBooks.HospitalReceipt;
import in.medmate.pharmacy.application.reports.ReportBooks.Line;
import in.medmate.pharmacy.application.reports.ReportBooks.Payment;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportBooks.Purchase;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseLine;
import in.medmate.pharmacy.application.reports.ReportBooks.Repayment;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import in.medmate.pharmacy.application.reports.ReportBooks.Udhaar;
import in.medmate.pharmacy.domain.dashboard.DashboardRules;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardHomeTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  @Test
  void expiredBatchIsOutsideExpiringAndBothDuesArePresent() throws Exception {
    new DashboardHome();
    UUID pharmacyId = UUID.randomUUID();
    Draft draft =
        new Draft(
            "Medico Supplies",
            null,
            "9886000099",
            null,
            null,
            null,
            null,
            null,
            null,
            "cash",
            0,
            true,
            true);
    Distributor distributor = Distributor.create(pharmacyId, 1, draft);
    Instant at = Instant.parse("2026-12-01T00:00:00Z");
    UUID actor = UUID.randomUUID();
    long distributors =
        DistributorDues.owed(
            List.of(distributor),
            List.of(
                DistributorTransaction.create(
                    pharmacyId,
                    distributor.getId(),
                    1,
                    DistributorRules.PURCHASE,
                    80,
                    null,
                    "ledger note",
                    "cash",
                    null,
                    actor,
                    at),
                DistributorTransaction.create(
                    pharmacyId,
                    distributor.getId(),
                    2,
                    DistributorRules.PAYMENT,
                    30,
                    null,
                    "ledger note",
                    "upi",
                    null,
                    actor,
                    at)));
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(books(), distributors, DashboardRules.window("7d", TODAY), TODAY);

    assertThat(snapshot.worksheet()).isTrue();
    assertThat(snapshot.disclaimer()).isEqualTo(ReportMoney.DISCLAIMER);
    assertThat(snapshot.stock().expiring()).isEqualTo(1);
    assertThat(snapshot.stock().expired()).isEqualTo(2);
    assertThat(snapshot.stock().low()).isEqualTo(1);
    assertThat(snapshot.stock().out()).isEqualTo(2);
    assertThat(snapshot.dues().patients()).isEqualTo("30.00");
    assertThat(snapshot.dues().hospitals()).isEqualTo("0.00");
    assertThat(snapshot.dues().distributors()).isEqualTo(50);
    assertThat(snapshot.today().sales().inclusive()).isEqualTo("112.00");
    assertThat(snapshot.today().sales().taxable()).isEqualTo("100.00");
    assertThat(snapshot.today().sales().cogs()).isEqualTo("20.00");
    assertThat(snapshot.today().sales().qty()).isEqualTo(2);
    assertThat(snapshot.window().sales().inclusive()).isEqualTo("122.00");
    assertThat(snapshot.window().sales().qty()).isEqualTo(3);
    assertThat(snapshot.today().purchases().total()).isEqualTo("84.00");
    assertThat(snapshot.today().purchases().qty()).isEqualTo(2);
    assertThat(snapshot.window().purchases().total()).isEqualTo("84.00");
    assertThat(snapshot.today().expenses()).isEqualTo("15.00");
    assertThat(snapshot.window().expenses()).isEqualTo("20.00");
    assertThat(snapshot.window().returns()).isEqualTo("0.00");
    assertThat(snapshot.window().profit().gross()).isEqualTo("90.00");
    assertThat(snapshot.window().profit().net()).isEqualTo("70.00");
    assertThat(snapshot.window().profit().margin()).isEqualTo("81.82");
    assertThat(snapshot.window().collected().cash()).isEqualTo("124.00");
    assertThat(snapshot.window().collected().upi()).isEqualTo("0.00");
    assertThat(snapshot.window().collected().card()).isEqualTo("0.00");
    assertThat(snapshot.window().collected().other()).isEqualTo("0.00");
    assertThat(snapshot.window().collected().udhaar()).isEqualTo("0.00");
    assertThat(snapshot.window().expenseLines())
        .extracting(DashboardHome.ExpenseLine::category, DashboardHome.ExpenseLine::amount)
        .containsExactly(tuple("Rent", "15.00"), tuple("Utilities", "5.00"));
    assertThat(snapshot.today().netSales()).isEqualTo("112.00");
    assertThat(snapshot.today().counterSales()).isEqualTo("112.00");
    assertThat(snapshot.today().onlineSales()).isEqualTo("0.00");
    assertThat(snapshot.today().cash()).isEqualTo("112.00");
    assertThat(snapshot.today().udhaar()).isEqualTo("0.00");
    assertThat(snapshot.today().averageBill()).isEqualTo("112.00");
    assertThat(snapshot.today().returns()).isEqualTo("0.00");
    assertThat(snapshot.month().netSales()).isEqualTo("1171.00");
    assertThat(snapshot.month().purchases()).isEqualTo("94.00");
    assertThat(snapshot.month().expenses()).isEqualTo("29.00");
    assertThat(snapshot.recent()).hasSize(2);
    assertThat(snapshot.recent().get(0).number()).isEqualTo("INV-T");
    assertThat(snapshot.recent().get(0).tender()).isEqualTo("cash");
    assertThat(snapshot.window().buckets()).hasSize(7);
    assertThat(snapshot.topSellers())
        .extracting(DashboardHome.Seller::name)
        .containsExactly("BatchNear");

    String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(snapshot);
    assertThat(json)
        .doesNotContain("Hidden Party")
        .doesNotContain("Secret Note")
        .doesNotContain("Medico Supplies")
        .doesNotContain("ledger note");
  }

  @Test
  void hospitalCreditCountsOnDuesAndCollections() {
    UUID hospitalId = UUID.fromString("00000000-0000-0000-0000-0000000000c9");
    ReportBooks books =
        new ReportBooks(
            List.of(
                new Bill(
                    UUID.randomUUID(),
                    "INV-H",
                    "City Hospital",
                    "9886098765",
                    "hospital",
                    hospitalId,
                    "udhaar",
                    instant("2026-12-13"),
                    TODAY,
                    new BigDecimal("100.00"),
                    List.of(line(1, 0, "100.00", null))),
                bill(
                    "INV-U",
                    "Beena",
                    "9886002222",
                    "udhaar",
                    "2026-12-13",
                    "30.00",
                    line(1, 0, "30.00", null))),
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
                new HospitalReceipt(
                    hospitalId,
                    "HR-001",
                    "City Hospital",
                    "9886098765",
                    instant("2026-12-13"),
                    TODAY,
                    new BigDecimal("40.00"),
                    "cash")));
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(books, 0, DashboardRules.window("7d", TODAY), TODAY);
    assertThat(snapshot.dues().patients()).isEqualTo("30.00");
    assertThat(snapshot.dues().hospitals()).isEqualTo("60.00");
    assertThat(snapshot.today().udhaar()).isEqualTo("130.00");
    assertThat(snapshot.today().cash()).isEqualTo("0.00");
    assertThat(snapshot.window().collected().cash()).isEqualTo("40.00");
    assertThat(snapshot.window().collected().udhaar()).isEqualTo("130.00");
    assertThat(snapshot.today().counterSales()).isEqualTo("130.00");
    assertThat(snapshot.today().onlineSales()).isEqualTo("0.00");
  }

  @Test
  void todaySplitsCounterAndOnlineSales() {
    ReportBooks books =
        new ReportBooks(
            List.of(
                bill(
                    "INV-C",
                    "Ada",
                    "9886001111",
                    "cash",
                    "2026-12-13",
                    "40.00",
                    line(1, 0, "40.00", null)),
                new Bill(
                    UUID.randomUUID(),
                    "INV-O",
                    "Bea",
                    "9886003333",
                    "online",
                    null,
                    "upi",
                    instant("2026-12-13"),
                    TODAY,
                    new BigDecimal("25.00"),
                    List.of(line(1, 0, "25.00", null)))),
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
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(books, 0, DashboardRules.window("7d", TODAY), TODAY);
    assertThat(snapshot.today().netSales()).isEqualTo("65.00");
    assertThat(snapshot.today().counterSales()).isEqualTo("40.00");
    assertThat(snapshot.today().onlineSales()).isEqualTo("25.00");
  }

  @Test
  void aPartialCashBillCountsTowardUdhaar() {
    ReportBooks books =
        new ReportBooks(
            List.of(
                new Bill(
                    UUID.randomUUID(),
                    "INV-M",
                    "Ada",
                    "9886001111",
                    "counter",
                    null,
                    "cash",
                    instant("2026-12-13"),
                    TODAY,
                    new BigDecimal("30.00"),
                    new BigDecimal("10.00"),
                    List.of(line(1, 0, "30.00", "10.00")))),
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
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(books, 0, DashboardRules.window("7d", TODAY), TODAY);
    assertThat(snapshot.today().cash()).isEqualTo("10.00");
    assertThat(snapshot.today().udhaar()).isEqualTo("20.00");
    assertThat(snapshot.window().collected().cash()).isEqualTo("10.00");
    assertThat(snapshot.window().collected().udhaar()).isEqualTo("20.00");
  }

  @Test
  void recentBillsStopAtSixAndABlankSellerTakesTheNextName() {
    List<Bill> bills = new java.util.ArrayList<>();
    for (int index = 0; index < 7; index++) {
      bills.add(
          bill(
              "INV-" + index,
              "Ada",
              "9886001111",
              "cash",
              "2026-12-13",
              "10.00",
              new Line(
                  0,
                  "p" + index,
                  index == 0 ? "" : "Seller " + index,
                  1,
                  0,
                  0,
                  new BigDecimal("10.00"),
                  null)));
    }
    bills.add(
        bill(
            "INV-NAME",
            "Ada",
            "9886001111",
            "cash",
            "2026-12-13",
            "4.00",
            new Line(0, "p0", "Filled", 1, 0, 0, new BigDecimal("4.00"), null)));
    Bill undated =
        new Bill(
            UUID.randomUUID(),
            "INV-NULL",
            "Ada",
            "1",
            "counter",
            null,
            "cash",
            instant("2026-12-13"),
            null,
            new BigDecimal("1.00"),
            List.of());
    bills.add(
        bill(
            "INV-BLANK",
            "Ada",
            "1",
            "cash",
            "2026-12-13",
            "1.00",
            new Line(0, null, null, 1, 0, 0, new BigDecimal("1.00"), null)));
    bills.add(
        bill(
            "INV-NONAME",
            "Ada",
            "1",
            "cash",
            "2026-12-13",
            "1.00",
            new Line(0, "noname", null, 1, 0, 0, new BigDecimal("1.00"), null)));
    bills.add(
        bill(
            "INV-ZERO",
            "Ada",
            "1",
            "cash",
            "2026-12-13",
            "0.00",
            new Line(0, "zero", "Zero", 1, 0, 0, BigDecimal.ZERO, null)));
    bills.add(
        bill(
            "INV-DASH",
            "Ada",
            "1",
            "cash",
            "2026-12-13",
            "100.00",
            new Line(0, "dash", " ", 1, 0, 0, new BigDecimal("100.00"), null)));
    bills.add(undated);
    SaleReturn returned =
        new SaleReturn(
            UUID.randomUUID(),
            "RET-1",
            "INV-0",
            "Ada",
            "1",
            "cash",
            instant("2026-12-13"),
            LocalDate.of(2026, 12, 13),
            new BigDecimal("2.00"),
            List.of());
    SaleReturn older =
        new SaleReturn(
            UUID.randomUUID(),
            "RET-OLD",
            "INV-0",
            "Ada",
            "1",
            "cash",
            instant("2026-01-01"),
            LocalDate.of(2026, 1, 1),
            new BigDecimal("3.00"),
            List.of());
    ReportBooks books =
        new ReportBooks(
            bills,
            List.of(returned, older),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    DashboardHome.Snapshot snapshot =
        DashboardHome.build(books, 0, DashboardRules.window("7d", TODAY), TODAY);
    assertThat(snapshot.recent()).hasSize(6);
    assertThat(snapshot.topSellers()).hasSize(5);
    assertThat(snapshot.today().returns()).isNotBlank();
    assertThat(snapshot.window().returns()).isEqualTo("2.00");
  }

  @Test
  void expenseLinesFoldTheTailAndCollectionsKeepUnknownModes() {
    List<Expense> expenses = new java.util.ArrayList<>();
    for (int amount = 7; amount >= 1; amount--) {
      expenses.add(expense("2026-12-13", "Cat" + amount, amount + ".00"));
    }
    DashboardHome.Snapshot folded =
        DashboardHome.build(
            new ReportBooks(
                List.of(), List.of(), List.of(), List.of(), expenses, List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of()),
            0,
            DashboardRules.window("7d", TODAY),
            TODAY);
    assertThat(folded.window().expenseLines()).hasSize(6);
    assertThat(folded.window().expenseLines().get(5).category()).isEqualTo("Other");
    assertThat(folded.window().expenseLines().get(5).amount()).isEqualTo("3.00");

    DashboardHome.Snapshot lanes =
        DashboardHome.build(
            new ReportBooks(
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(
                    expense("2026-12-13", "  ", "2.00"),
                    expense("2026-12-13", null, "1.00"),
                    expense("2026-12-13", "Rent", "1.00")),
                List.of(
                    new Repayment(
                        "CR", "1", instant("2026-12-13"), TODAY, new BigDecimal("1.50"), "cheque"),
                    new Repayment(
                        "UPI", "1", instant("2026-12-13"), TODAY, new BigDecimal("2.00"), "UPI"),
                    new Repayment(
                        "CARD", "1", instant("2026-12-13"), TODAY, new BigDecimal("3.00"), "card"),
                    new Repayment(
                        "NONE", "1", instant("2026-12-13"), TODAY, new BigDecimal("0.50"), null),
                    new Repayment(
                        "OLD",
                        "1",
                        instant("2026-01-01"),
                        LocalDate.of(2026, 1, 1),
                        new BigDecimal("99.00"),
                        "cash")),
                List.of(
                    new Payment(
                        "PAY-OUT",
                        "Counter",
                        instant("2026-12-13"),
                        TODAY,
                        new BigDecimal("80.00"),
                        "cash"),
                    new Payment(
                        "PAY-UPI",
                        "Counter",
                        instant("2026-12-13"),
                        TODAY,
                        new BigDecimal("40.00"),
                        "upi")),
                List.of(),
                List.of(),
                List.of(),
                List.of()),
            0,
            DashboardRules.window("7d", TODAY),
            TODAY);
    assertThat(lanes.window().expenseLines())
        .extracting(DashboardHome.ExpenseLine::category)
        .containsExactly("Other", "Rent");
    assertThat(lanes.window().collected().upi()).isEqualTo("2.00");
    assertThat(lanes.window().collected().card()).isEqualTo("3.00");
    assertThat(lanes.window().collected().other()).isEqualTo("2.00");
    assertThat(lanes.window().collected().cash()).isEqualTo("0.00");
    assertThat(lanes.window().collected().udhaar()).isEqualTo("0.00");
    assertThat(lanes.window().profit().margin()).isEqualTo("0.00");
  }

  private static ReportBooks books() {
    return new ReportBooks(
        List.of(
            bill(
                "INV-T",
                "Ada",
                "9886001111",
                "cash",
                "2026-12-13",
                "112.00",
                line(2, 12, "112.00", "10.00")),
            bill(
                "INV-W",
                "Ada",
                "9886001111",
                "cash",
                "2026-12-07",
                "10.00",
                line(1, 0, "10.00", null)),
            bill(
                "INV-B",
                "Ada",
                "9886001111",
                "cash",
                "2026-12-06",
                "50.00",
                line(1, 0, "50.00", null)),
            bill(
                "INV-F",
                "Ada",
                "9886001111",
                "cash",
                "2026-12-14",
                "999.00",
                line(1, 0, "999.00", null)),
            bill(
                "INV-U",
                "Beena",
                "9886002222",
                "udhaar",
                "2026-11-01",
                "40.00",
                line(1, 0, "40.00", null))),
        List.of(),
        List.of(purchase("2026-12-13", 2, 1, "40.00", 5), purchase("2026-12-06", 1, 0, "10.00", 0)),
        List.of(),
        List.of(
            expense("2026-12-13", "Rent", "15.00"),
            expense("2026-12-07", "Utilities", "5.00"),
            expense("2026-12-06", "Rent", "9.00")),
        List.of(
            new Repayment(
                "CR-1",
                "9886002222",
                instant("2026-12-01"),
                LocalDate.of(2026, 12, 1),
                new BigDecimal("10.00"),
                "cash")),
        List.of(
            new Payment(
                "PAY-C",
                "Counter",
                instant("2026-12-10"),
                LocalDate.of(2026, 12, 10),
                new BigDecimal("10.00"),
                "cash"),
            new Payment(
                "PAY-U",
                "Counter",
                instant("2026-12-10"),
                LocalDate.of(2026, 12, 10),
                new BigDecimal("4.00"),
                "upi")),
        List.of(
            product("BatchNear", 0, batch("2027-04", 2), batch("2026-10", 4)),
            product("BatchOld", 0, batch("2026-11", 3)),
            product("BatchLow", 5, batch("2027-06", 2)),
            product("BatchOut", 5, batch("2026-11", 0)),
            product("BatchBare", 1)),
        List.of(),
        List.of(
            new Udhaar(
                "9886002222",
                "INV-U",
                instant("2026-11-01"),
                LocalDate.of(2026, 11, 1),
                new BigDecimal("40.00"),
                new BigDecimal("0.00"))),
        List.of(
            new HospitalReceipt(
                UUID.fromString("00000000-0000-0000-0000-0000000000d1"),
                "HR-1",
                "City Care",
                "9999999999",
                instant("2026-12-12"),
                LocalDate.of(2026, 12, 12),
                new BigDecimal("2.00"),
                "cash")));
  }

  private static Bill bill(
      String number,
      String party,
      String phone,
      String tender,
      String day,
      String payable,
      Line line) {
    LocalDate date = LocalDate.parse(day);
    return new Bill(
        UUID.randomUUID(),
        number,
        party,
        phone,
        "counter",
        null,
        tender,
        instant(day),
        date,
        new BigDecimal(payable),
        List.of(line));
  }

  private static Line line(int qty, int gst, String amount, String rate) {
    return new Line(
        0,
        "para",
        "BatchNear",
        qty,
        0,
        gst,
        new BigDecimal(amount),
        rate == null ? null : new BigDecimal(rate));
  }

  private static Purchase purchase(String day, int qty, int free, String rate, int gst) {
    return new Purchase(
        "PUR-" + day,
        "Medico Supplies",
        "INV",
        instant(day),
        LocalDate.parse(day),
        0,
        List.of(new PurchaseLine(0, "para", qty, free, new BigDecimal(rate), gst)));
  }

  private static Expense expense(String day, String category, String amount) {
    return new Expense(
        "EXP-" + day,
        LocalDate.parse(day),
        "Hidden Party",
        category,
        "cash",
        new BigDecimal(amount),
        0);
  }

  private static Product product(String name, int reorder, Batch... batches) {
    return new Product(name, name, "", "", reorder, "", "", List.of(batches));
  }

  private static Batch batch(String expiry, int qty) {
    return new Batch("B", expiry, qty, new BigDecimal("1.00"), new BigDecimal("2.00"), 0);
  }

  private static Instant instant(String day) {
    return LocalDate.parse(day).atStartOfDay(ZONE).toInstant();
  }
}
