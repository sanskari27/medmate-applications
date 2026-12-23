package in.medmate.pharmacy.domain.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.expenses.ExpenseRules.Draft;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Invalid;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.PageQuery;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Stored;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Totals;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Window;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExpenseRulesTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 13);

  @Test
  void inclusiveGstUsesTheExpenseSlabs() {
    assertThat(ExpenseRules.tax(new BigDecimal("118.00"), 18)).isEqualByComparingTo("18.00");
    assertThat(ExpenseRules.tax(new BigDecimal("100.00"), 0)).isEqualByComparingTo("0.00");
    assertThat(ExpenseRules.tax(new BigDecimal("100.00"), 18)).isEqualByComparingTo("15.25");
    assertThat(ExpenseRules.tax(new BigDecimal("50.00"), 28)).isEqualByComparingTo("10.94");
    assertThat(ExpenseRules.money(new BigDecimal("118.5"))).isEqualTo("118.50");
    for (int slab : List.of(0, 5, 12, 18, 28)) {
      Draft draft = ExpenseRules.create(body("gst", slab), TODAY);
      assertThat(draft.gst()).isEqualTo(slab);
    }
    assertInvalid(() -> ExpenseRules.create(body("gst", 3), TODAY), ExpenseRules.GST);
    assertInvalid(() -> ExpenseRules.create(body("gst", "18"), TODAY), ExpenseRules.GST);
    assertInvalid(() -> ExpenseRules.create(body("gst", 18.0d), TODAY), ExpenseRules.GST);
    assertInvalid(() -> ExpenseRules.create(body("gst", null), TODAY), ExpenseRules.GST);
  }

  @Test
  void spentOnCannotBeAfterToday() {
    assertThat(ExpenseRules.create(body("spentOn", "2026-11-13"), TODAY).spentOn())
        .isEqualTo(TODAY);
    assertThat(ExpenseRules.create(body("spentOn", " 2026-11-12 "), TODAY).spentOn())
        .isEqualTo(LocalDate.of(2026, 11, 12));
    assertInvalid(
        () -> ExpenseRules.create(body("spentOn", "2026-11-14"), TODAY),
        ExpenseRules.SPENT_ON_FUTURE);
    assertInvalid(() -> ExpenseRules.create(body("spentOn", null), TODAY), ExpenseRules.SPENT_ON);
    assertInvalid(() -> ExpenseRules.create(body("spentOn", ""), TODAY), ExpenseRules.SPENT_ON);
    assertInvalid(() -> ExpenseRules.create(body("spentOn", "   "), TODAY), ExpenseRules.SPENT_ON);
    assertInvalid(
        () -> ExpenseRules.create(body("spentOn", 20261113), TODAY), ExpenseRules.SPENT_ON);
    assertInvalid(
        () -> ExpenseRules.create(body("spentOn", "2026-11-13T00:00:00"), TODAY),
        ExpenseRules.SPENT_ON);
    assertInvalid(() -> ExpenseRules.create(null, TODAY), ExpenseRules.SPENT_ON);
  }

  @Test
  void eachRejectedFieldKeepsItsOwnSentence() {
    Draft draft = ExpenseRules.create(fields(), TODAY);
    assertThat(draft.party()).isEqualTo("Example Vendor");
    assertThat(draft.category()).isEqualTo("Rent Expense");
    assertThat(draft.paymentMode()).isEqualTo("cash");
    assertThat(draft.amount()).isEqualByComparingTo("118.00");
    assertThat(draft.note()).isEqualTo("November rent");

    Draft raw =
        ExpenseRules.create(
            body("category", "Raw Material", "amount", "118.5", "gst", 0, "note", "  "), TODAY);
    assertThat(raw.category()).isEqualTo("Raw Material");
    assertThat(raw.amount()).isEqualByComparingTo("118.50");
    assertThat(raw.note()).isNull();
    assertThat(ExpenseRules.create(without("note"), TODAY).note()).isNull();
    assertThat(ExpenseRules.create(body("note", null), TODAY).note()).isNull();
    assertThat(ExpenseRules.create(body("note", "n".repeat(500)), TODAY).note()).hasSize(500);
    assertThat(ExpenseRules.create(body("party", "p".repeat(120)), TODAY).party()).hasSize(120);
    assertThat(ExpenseRules.create(body("category", "c".repeat(80)), TODAY).category()).hasSize(80);
    for (String mode : List.of("cash", "upi", "card", "cod")) {
      assertThat(ExpenseRules.create(body("paymentMode", mode), TODAY).paymentMode())
          .isEqualTo(mode);
    }
    assertThat(ExpenseRules.create(body("amount", "999999999999.99"), TODAY).amount())
        .isEqualByComparingTo("999999999999.99");
    assertThat(ExpenseRules.create(body("amount", "118.100"), TODAY).amount())
        .isEqualByComparingTo("118.10");
    assertThat(ExpenseRules.create(body("amount", "100"), TODAY).amount())
        .isEqualByComparingTo("100.00");

    assertInvalid(() -> ExpenseRules.create(body("party", "  "), TODAY), ExpenseRules.PARTY);
    assertInvalid(() -> ExpenseRules.create(body("party", 1), TODAY), ExpenseRules.PARTY);
    assertInvalid(
        () -> ExpenseRules.create(body("party", "p".repeat(121)), TODAY), ExpenseRules.PARTY);
    assertInvalid(
        () -> ExpenseRules.create(body("category", "c".repeat(81)), TODAY), ExpenseRules.CATEGORY);
    assertInvalid(() -> ExpenseRules.create(body("paymentMode", null), TODAY), ExpenseRules.MODE);
    assertInvalid(() -> ExpenseRules.create(body("paymentMode", "Cash"), TODAY), ExpenseRules.MODE);
    assertInvalid(
        () -> ExpenseRules.create(body("paymentMode", "cash "), TODAY), ExpenseRules.MODE);
    assertInvalid(
        () -> ExpenseRules.create(without("amount"), TODAY), ExpenseRules.AMOUNT_REQUIRED);
    assertInvalid(
        () -> ExpenseRules.create(body("amount", "  "), TODAY), ExpenseRules.AMOUNT_REQUIRED);
    assertInvalid(() -> ExpenseRules.create(body("amount", true), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(() -> ExpenseRules.create(body("amount", "abc"), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(() -> ExpenseRules.create(body("amount", "0.00"), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(() -> ExpenseRules.create(body("amount", "-1.00"), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(() -> ExpenseRules.create(body("amount", "1.001"), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(
        () -> ExpenseRules.create(body("amount", "1000000000000.00"), TODAY), ExpenseRules.AMOUNT);
    assertInvalid(() -> ExpenseRules.create(body("note", 1), TODAY), ExpenseRules.NOTE);
    assertInvalid(
        () -> ExpenseRules.create(body("note", "n".repeat(501)), TODAY), ExpenseRules.NOTE);
  }

  @Test
  void dateWindowPageAndSearchFollowTheRegister() {
    Window omitted = ExpenseRules.window(null, null, TODAY);
    assertThat(omitted.from()).isEqualTo(LocalDate.of(2025, 11, 14));
    assertThat(omitted.to()).isEqualTo(TODAY);
    Window pair = ExpenseRules.window("2026-11-01", "2026-12-01", TODAY);
    assertThat(pair.from()).isEqualTo(LocalDate.of(2026, 11, 1));
    assertThat(pair.to()).isEqualTo(LocalDate.of(2026, 12, 1));
    Window same = ExpenseRules.window("2026-11-13", "2026-11-13", TODAY);
    assertThat(same.from()).isEqualTo(same.to());
    assertInvalid(() -> ExpenseRules.window("2026-11-01", null, TODAY), ExpenseRules.RANGE);
    assertInvalid(() -> ExpenseRules.window(null, "2026-11-13", TODAY), ExpenseRules.RANGE);
    assertInvalid(() -> ExpenseRules.window("2026-11-02", "2026-11-01", TODAY), ExpenseRules.RANGE);
    assertInvalid(
        () -> ExpenseRules.window("13 Nov 2026", "2026-11-13", TODAY), ExpenseRules.RANGE);
    assertInvalid(() -> ExpenseRules.window("2026-11-01", "", TODAY), ExpenseRules.RANGE);

    PageQuery defaults = ExpenseRules.page(null, null);
    assertThat(defaults.page()).isEqualTo(1);
    assertThat(defaults.size()).isEqualTo(25);
    assertThat(ExpenseRules.page(null, "10").size()).isEqualTo(10);
    assertThat(ExpenseRules.page(" +2 ", null).page()).isEqualTo(2);
    assertThat(ExpenseRules.page("1", "100").size()).isEqualTo(100);
    assertThat(ExpenseRules.page("1", "1").size()).isEqualTo(1);
    assertInvalid(() -> ExpenseRules.page("0", "25"), ExpenseRules.PAGE);
    assertInvalid(() -> ExpenseRules.page("1", "0"), ExpenseRules.PAGE);
    assertInvalid(() -> ExpenseRules.page("1", "101"), ExpenseRules.PAGE);
    assertInvalid(() -> ExpenseRules.page("2.0", "25"), ExpenseRules.PAGE);
    assertInvalid(() -> ExpenseRules.page("", "25"), ExpenseRules.PAGE);
    assertInvalid(() -> ExpenseRules.page("  ", "25"), ExpenseRules.PAGE);

    List<Stored> rows = rows();
    Window window = new Window(LocalDate.of(2025, 11, 14), TODAY);
    assertThat(ExpenseRules.select(List.of(), window, null, null)).isEmpty();
    assertThat(ExpenseRules.select(rows, window, null, null))
        .extracting(Stored::number)
        .containsExactly("EXP-1002", "EXP-1001");
    assertThat(ExpenseRules.select(rows, window, "all", "  "))
        .extracting(Stored::number)
        .containsExactly("EXP-1002", "EXP-1001");
    assertThat(ExpenseRules.select(rows, window, " all ", null)).hasSize(2);
    assertThat(ExpenseRules.select(rows, window, "", null)).hasSize(2);
    assertThat(ExpenseRules.select(rows, window, "Rent Expense", null))
        .extracting(Stored::number)
        .containsExactly("EXP-1001");
    assertThat(ExpenseRules.select(rows, window, " Rent Expense ", null)).isEmpty();
    assertThat(ExpenseRules.select(rows, window, "ALL", null)).isEmpty();
    assertThat(ExpenseRules.select(rows, window, null, "VENDOR"))
        .extracting(Stored::party)
        .containsExactly("Example Vendor");
    assertThat(ExpenseRules.select(rows, window, null, "exp-1002"))
        .extracting(Stored::number)
        .containsExactly("EXP-1002");
    assertThat(ExpenseRules.select(rows, window, null, "canteen"))
        .extracting(Stored::category)
        .containsExactly("Canteen");
    assertThat(ExpenseRules.select(rows, window, null, "november"))
        .extracting(Stored::note)
        .containsExactly("November rent");
    assertThat(ExpenseRules.select(rows, window, null, "cash")).isEmpty();
    assertThat(ExpenseRules.select(rows, window, null, "118")).isEmpty();
    assertThat(ExpenseRules.select(rows, window, null, "100%"))
        .extracting(Stored::party)
        .containsExactly("100% Wind, \"North\"");
    assertThat(ExpenseRules.select(rows, window, null, "zzz")).isEmpty();

    assertThat(ExpenseRules.slice(rows, 1, 1))
        .extracting(Stored::number)
        .containsExactly("EXP-1004");
    assertThat(ExpenseRules.slice(rows, 2, 25)).isEmpty();
    assertThat(ExpenseRules.slice(List.of(), Integer.MAX_VALUE, 100)).isEmpty();
  }

  @Test
  void summaryCategoriesAndCsvSplitTheInclusiveTax() {
    assertThat(ExpenseRules.summarize(List.of()))
        .isEqualTo(new Totals(0, BigDecimal.ZERO, BigDecimal.ZERO));
    List<Stored> inside =
        ExpenseRules.select(rows(), new Window(LocalDate.of(2025, 11, 14), TODAY), null, null);
    Totals totals = ExpenseRules.summarize(inside);
    assertThat(totals.count()).isEqualTo(2);
    assertThat(ExpenseRules.money(totals.total())).isEqualTo("128.00");
    assertThat(ExpenseRules.money(totals.gst())).isEqualTo("18.00");

    assertThat(ExpenseRules.categories(List.of()))
        .containsExactly(
            "Employee Salaries & Advances",
            "Rent Expense",
            "Electricity Bill",
            "Telephone & Internet Expense",
            "Printing and Stationery",
            "Repair & Maintenance",
            "Transportation & Travel",
            "Raw Material",
            "Marketing & Promotion",
            "Bank Charges",
            "Miscellaneous");
    assertThat(ExpenseRules.categories(rows()))
        .containsExactly(
            "Employee Salaries & Advances",
            "Rent Expense",
            "Electricity Bill",
            "Telephone & Internet Expense",
            "Printing and Stationery",
            "Repair & Maintenance",
            "Transportation & Travel",
            "Raw Material",
            "Marketing & Promotion",
            "Bank Charges",
            "Miscellaneous",
            "Canteen",
            "Tea \"leaf\"",
            "Tea");

    assertThat(ExpenseRules.csv(List.of()))
        .isEqualTo(
            "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note,voidReason\n");
    String csv = ExpenseRules.csv(rows());
    assertThat(csv)
        .contains(
            "EXP-1001,2026-11-13,Example Vendor,Rent Expense,cash,118.00,18,18.00,November rent,");
    assertThat(csv).contains("\"100% Wind, \"\"North\"\"\"");
    assertThat(csv).contains("\"Tea \"\"leaf\"\"\"");
    assertThat(csv).contains("\"line\nbreak\"");
    assertThat(csv).contains("\"'\r\"");
    assertThat(ExpenseRules.number(1)).isEqualTo("EXP-1001");
    assertThat(ExpenseRules.number(2)).isEqualTo("EXP-1002");
    assertThat(ExpenseRules.idempotency(" pay-1 ")).isEqualTo("pay-1");
    assertThat(ExpenseRules.idempotency("k".repeat(64))).hasSize(64);
    assertInvalid(() -> ExpenseRules.idempotency(null), ExpenseRules.KEY_REQUIRED);
    assertInvalid(() -> ExpenseRules.idempotency("  "), ExpenseRules.KEY_REQUIRED);
    assertInvalid(() -> ExpenseRules.idempotency("k".repeat(65)), ExpenseRules.KEY_LONG);
  }

  @Test
  void rulesCanBeConstructed() throws Exception {
    Constructor<?> constructor = ExpenseRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static List<Stored> rows() {
    return List.of(
        stored(4, "2026-11-20", "EXP-1004", "Later", "Tea", "cod", "20.00", 12, "\r"),
        stored(
            3, "2025-11-13", "EXP-1003", "Old", "Tea \"leaf\"", "card", "5.00", 5, "line\nbreak"),
        stored(
            2,
            "2026-11-12",
            "EXP-1002",
            "100% Wind, \"North\"",
            "Canteen",
            "upi",
            "10.00",
            0,
            null),
        stored(
            1,
            "2026-11-13",
            "EXP-1001",
            "Example Vendor",
            "Rent Expense",
            "cash",
            "118.00",
            18,
            "November rent"));
  }

  private static Stored stored(
      int seq,
      String date,
      String number,
      String party,
      String category,
      String mode,
      String amount,
      int gst,
      String note) {
    return new Stored(
        seq,
        LocalDate.parse(date),
        number,
        party,
        category,
        mode,
        new BigDecimal(amount),
        gst,
        note,
        null);
  }

  private static Map<String, Object> fields() {
    Map<String, Object> fields = new HashMap<>();
    fields.put("spentOn", " 2026-11-13 ");
    fields.put("party", " Example Vendor ");
    fields.put("category", " Rent Expense ");
    fields.put("paymentMode", "cash");
    fields.put("amount", "118.00");
    fields.put("gst", 18);
    fields.put("note", " November rent ");
    return fields;
  }

  private static Map<String, Object> body(Object... pairs) {
    Map<String, Object> fields = fields();
    for (int index = 0; index < pairs.length; index += 2) {
      fields.put((String) pairs[index], pairs[index + 1]);
    }
    return fields;
  }

  private static Map<String, Object> without(String key) {
    Map<String, Object> fields = fields();
    fields.remove(key);
    return fields;
  }

  private static void assertInvalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
