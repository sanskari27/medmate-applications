package in.medmate.pharmacy.domain.prep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.prep.PrepRules.CsvRow;
import in.medmate.pharmacy.domain.prep.PrepRules.Invalid;
import in.medmate.pharmacy.domain.prep.PrepRules.Line;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrepRulesTest {

  @Test
  void namesTrimAndRejectBlankOrLongValues() {
    new PrepRules();
    new PrepAccess();
    assertThat(PrepRules.name(Map.of("name", "  City opening  "))).isEqualTo("City opening");
    assertThat(PrepRules.name(Map.of("name", "n".repeat(80)))).hasSize(80);
    assertThat(PrepRules.nameKey("City Opening")).isEqualTo("city opening");
    assertInvalid(() -> PrepRules.name(null), PrepRules.NAME_REQUIRED);
    assertInvalid(() -> PrepRules.name(Map.of()), PrepRules.NAME_REQUIRED);
    assertInvalid(() -> PrepRules.name(Map.of("name", "  ")), PrepRules.NAME_REQUIRED);
    assertInvalid(() -> PrepRules.name(Map.of("name", 4)), PrepRules.NAME_REQUIRED);
    assertInvalid(() -> PrepRules.name(Map.of("name", "n".repeat(81))), PrepRules.NAME_LONG);
  }

  @Test
  void linesAcceptADraftAndRejectTheFirstProblem() {
    Line draft =
        PrepRules.lines(List.of(Map.of("productId", " DR100 ", "productName", " Crocin "))).get(0);
    assertThat(draft.productId()).isEqualTo("DR100");
    assertThat(draft.productName()).isEqualTo("Crocin");
    assertThat(draft.batchNo()).isEmpty();
    assertThat(draft.expiry()).isNull();
    assertThat(draft.qty()).isNull();
    assertThat(draft.free()).isNull();
    assertThat(draft.rate()).isNull();
    assertThat(draft.mrp()).isNull();
    assertThat(draft.gst()).isNull();
    assertThat(PrepRules.lines(List.of())).isEmpty();

    Line full = PrepRules.lines(List.of(fullRow())).get(0);
    assertThat(full.batchNo()).isEqualTo("B1");
    assertThat(full.expiry()).isEqualTo("2027-01");
    assertThat(full.qty()).isEqualTo(10);
    assertThat(full.free()).isZero();
    assertThat(full.rate()).isEqualByComparingTo("12.50");
    assertThat(full.mrp()).isEqualByComparingTo("25.00");
    assertThat(full.gst()).isEqualTo(12);

    Map<String, Object> otherBatch = fullRow();
    otherBatch.put("batchNo", "B2");
    otherBatch.put("productId", "dr100");
    assertThat(PrepRules.lines(List.of(fullRow(), otherBatch))).hasSize(2);

    assertInvalid(() -> PrepRules.lines(null), PrepRules.LINES_INVALID);
    assertInvalid(() -> PrepRules.lines("no"), PrepRules.LINES_INVALID);
    assertInvalid(() -> PrepRules.lines(List.of("row")), PrepRules.LINES_INVALID);
    assertInvalid(
        () -> PrepRules.lines(List.of(Map.of("productId", "A"))),
        "Row 1: Product name is required");
    assertInvalid(
        () -> PrepRules.lines(List.of(Map.of("productName", "Crocin"))),
        "Row 1: Product is required");
    assertInvalid(
        () ->
            PrepRules.lines(List.of(Map.of("productId", "p".repeat(81), "productName", "Crocin"))),
        "Row 1: Product is required");
    assertInvalid(
        () -> PrepRules.lines(List.of(Map.of("productId", "A", "productName", "n".repeat(301)))),
        "Row 1: Product name is required");
    assertInvalid(
        () -> PrepRules.lines(List.of(Map.of("productId", "A", "productName", " "))),
        "Row 1: Product name is required");
    assertInvalid(
        () -> PrepRules.lines(List.of(ok("A"), Map.of("productId", 4, "productName", "B"))),
        "Row 2: Product is required");

    Map<String, Object> longBatch = ok("A");
    longBatch.put("batchNo", "b".repeat(41));
    assertInvalid(() -> PrepRules.lines(List.of(longBatch)), "Row 1: Batch number is not valid");
    Map<String, Object> badBatch = ok("A");
    badBatch.put("batchNo", 4);
    assertInvalid(() -> PrepRules.lines(List.of(badBatch)), "Row 1: Batch number is not valid");
    Map<String, Object> forty = ok("A");
    forty.put("batchNo", "b".repeat(40));
    assertThat(PrepRules.lines(List.of(forty)).get(0).batchNo()).hasSize(40);

    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "expiry", "2027-13"))),
        "Row 1: Expiry is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "expiry", "2027-1"))),
        "Row 1: Expiry is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "expiry", 202701))),
        "Row 1: Expiry is not valid");
    assertThat(PrepRules.lines(List.of(with(ok("A"), "expiry", " 2020-01 "))).get(0).expiry())
        .isEqualTo("2020-01");
    assertThat(PrepRules.lines(List.of(with(ok("A"), "expiry", "  "))).get(0).expiry()).isNull();

    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", -1))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", 1.5d))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", "no"))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", "-1"))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", "2147483648"))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", 1, "free", "no"))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", Integer.valueOf(-1)))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", Long.valueOf(-1)))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "qty", Long.valueOf(Integer.MAX_VALUE) + 1))),
        "Row 1: Quantity must be a whole number");
    Line counted =
        PrepRules.lines(
                List.of(
                    with(
                        ok("A"),
                        "qty",
                        " 10 ",
                        "free",
                        Long.valueOf(4),
                        "rate",
                        " ",
                        "mrp",
                        "",
                        "gst",
                        " ")))
            .get(0);
    assertThat(counted.qty()).isEqualTo(10);
    assertThat(counted.free()).isEqualTo(4);
    assertThat(counted.rate()).isNull();
    assertThat(counted.mrp()).isNull();
    assertThat(counted.gst()).isNull();
    assertThat(
            PrepRules.lines(List.of(with(ok("A"), "qty", Integer.MAX_VALUE, "free", 0)))
                .get(0)
                .qty())
        .isEqualTo(Integer.MAX_VALUE);

    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "rate", "12.501"))),
        "Row 1: Rate is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "rate", "-0.01"))), "Row 1: Rate is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "rate", "no"))), "Row 1: Rate is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "rate", 12))), "Row 1: Rate is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "rate", "10000000000.00"))),
        "Row 1: Rate is not valid");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "mrp", "-1.00"))), "Row 1: MRP is not valid");
    assertThat(
            PrepRules.lines(List.of(with(ok("A"), "rate", "9999999999.99", "mrp", "0")))
                .get(0)
                .rate())
        .isEqualByComparingTo("9999999999.99");
    assertThat(PrepRules.lines(List.of(with(ok("A"), "mrp", "0.00"))).get(0).mrp())
        .isEqualByComparingTo("0.00");

    for (int slab : List.of(0, 5, 12, 18)) {
      assertThat(PrepRules.lines(List.of(with(ok("A" + slab), "gst", slab))).get(0).gst())
          .isEqualTo(slab);
    }
    assertThat(PrepRules.lines(List.of(with(ok("A"), "gst", "18"))).get(0).gst()).isEqualTo(18);
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "gst", 28))),
        "Row 1: GST percent is not recognised");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "gst", 1.5d))),
        "Row 1: GST percent is not recognised");
    assertInvalid(
        () -> PrepRules.lines(List.of(with(ok("A"), "gst", -1))),
        "Row 1: GST percent is not recognised");

    assertInvalid(() -> PrepRules.lines(List.of(fullRow(), fullRow())), PrepRules.DUPLICATE);
    assertThat(PrepRules.DUPLICATE).doesNotContain("Row");
  }

  @Test
  void twoThousandRowsAreTheCap() {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (int i = 0; i < PrepRules.MAX_LINES; i++) {
      rows.add(ok("P" + i));
    }
    assertThat(PrepRules.lines(rows)).hasSize(PrepRules.MAX_LINES);
    rows.add(ok("extra"));
    assertInvalid(() -> PrepRules.lines(rows), PrepRules.TOO_MANY);
  }

  @Test
  void exportRequiresACompleteRowAndQuotesTheFile() {
    Line saved = PrepRules.lines(List.of(fullRow())).get(0);
    assertInvalid(() -> PrepRules.ready(List.of()), PrepRules.EMPTY);
    assertInvalid(
        () -> PrepRules.ready(List.of(blankBatch(saved))), "Row 1: Batch number is required");
    assertInvalid(
        () -> PrepRules.ready(List.of(copy(saved, "B1", null, 10, 0))),
        "Row 1: Expiry is not valid");
    assertInvalid(
        () -> PrepRules.ready(List.of(copy(saved, "B1", "2027-01", null, 0))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.ready(List.of(copy(saved, "B1", "2027-01", 1, null))),
        "Row 1: Quantity must be a whole number");
    assertInvalid(
        () -> PrepRules.ready(List.of(copy(saved, "B1", "2027-01", 0, 0))),
        "Row 1: Add at least one unit");
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(new Line("A", "B", "B1", "2027-01", 0, 1, null, saved.mrp(), 12))),
        "Row 1: Rate is not valid");
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(new Line("A", "B", "B1", "2027-01", 1, 0, saved.rate(), null, 12))),
        "Row 1: MRP is not valid");
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(
                    new Line("A", "B", "B1", "2027-01", 1, 0, saved.rate(), saved.mrp(), null))),
        "Row 1: GST percent is not recognised");
    PrepRules.ready(
        List.of(new Line("A", "B", "B1", "2027-01", 0, 1, saved.rate(), saved.mrp(), 12)));
    PrepRules.ready(
        List.of(new Line("A", "B", "B1", "2027-01", 1, 0, saved.rate(), saved.mrp(), 0)));
    assertInvalid(
        () -> PrepRules.ready(List.of(saved, blankBatch(saved))),
        "Row 2: Batch number is required");
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(
                    new Line(
                        "A",
                        "B",
                        "B1",
                        "2027-01",
                        1,
                        0,
                        saved.rate(),
                        saved.mrp(),
                        12,
                        true,
                        null))),
        "Row 1: " + PrepRules.PACK);
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(
                    new Line(
                        "A", "B", "B1", "2027-01", 1, 0, saved.rate(), saved.mrp(), 12, true, 1))),
        "Row 1: " + PrepRules.PACK);
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(
                    new Line(
                        "A",
                        "B",
                        "B1",
                        "2027-01",
                        1,
                        0,
                        saved.rate(),
                        saved.mrp(),
                        12,
                        false,
                        10))),
        "Row 1: " + PrepRules.PACK);
    PrepRules.ready(
        List.of(
            new Line("A", "B", "B1", "2027-01", 1, 0, saved.rate(), saved.mrp(), 12, true, 10)));
    assertInvalid(
        () ->
            PrepRules.ready(
                List.of(
                    new Line(
                        "A",
                        "B",
                        "B1",
                        "2027-01",
                        1,
                        0,
                        saved.rate(),
                        saved.mrp(),
                        12,
                        true,
                        1000))),
        "Row 1: " + PrepRules.PACK);

    Map<String, Object> loose = fullRow();
    loose.put("sellLoose", true);
    loose.put("unitsPerPack", 10);
    assertThat(PrepRules.lines(List.of(loose)).get(0).unitsPerPack()).isEqualTo(10);
    loose.put("unitsPerPack", 1);
    assertInvalid(() -> PrepRules.lines(List.of(loose)), "Row 1: " + PrepRules.PACK);
    loose.put("unitsPerPack", 1000);
    assertInvalid(() -> PrepRules.lines(List.of(loose)), "Row 1: " + PrepRules.PACK);
    loose.put("sellLoose", "yes");
    assertInvalid(() -> PrepRules.lines(List.of(loose)), "Row 1: " + PrepRules.PACK);
    loose.put("sellLoose", false);
    loose.put("unitsPerPack", 10);
    assertInvalid(() -> PrepRules.lines(List.of(loose)), "Row 1: " + PrepRules.PACK);
    loose.remove("unitsPerPack");
    assertThat(PrepRules.lines(List.of(loose)).get(0).sellLoose()).isFalse();
    loose.put("sellLoose", true);
    assertThat(PrepRules.lines(List.of(loose)).get(0).unitsPerPack()).isNull();

    String csv =
        PrepRules.csv(
            List.of(
                new CsvRow(
                    "DR100",
                    "Crocin, 500 mg",
                    "B1",
                    "2027-01",
                    10,
                    0,
                    new BigDecimal("12.50"),
                    "25.00",
                    null,
                    true,
                    10),
                new CsvRow("F1", "Soap", "B2", "2027-02", 1, 1, new BigDecimal("3.00"), null, null),
                new CsvRow(
                    "Q1", "Say \"hi\"", "B3", "2027-03", 1, 0, new BigDecimal("1.00"), "2.00", 5),
                new CsvRow(
                    "N1", "a\nb", "B4", "2027-04", 1, 0, new BigDecimal("1.00"), "2.00", null),
                new CsvRow(
                    "R1", "a\rb", "B5", "2027-05", 1, 0, new BigDecimal("1.00"), "2.00", null)));
    assertThat(csv)
        .isEqualTo(
            """
            # This file is not a goods receipt.
            product_id,product_name,batch_no,expiry,qty,free,rate,mrp,gst,loose,units_per_pack
            DR100,"Crocin, 500 mg",B1,2027-01,10,0,12.50,25.00,,true,10
            F1,Soap,B2,2027-02,1,1,3.00,,,false,
            """
                + "Q1,\"Say \"\"hi\"\"\",B3,2027-03,1,0,1.00,2.00,5,false,\n"
                + "N1,\"a\nb\",B4,2027-04,1,0,1.00,2.00,,false,\n"
                + "R1,\"a\rb\",B5,2027-05,1,0,1.00,2.00,,false,\n");
    assertThat(csv).contains(PrepRules.NOT_RECEIPT);
    assertThat(csv).doesNotContain(",12\n");
  }

  @Test
  void fileNameAndCatalogName() {
    assertThat(PrepRules.fileName("City opening")).isEqualTo("city-opening.csv");
    assertThat(PrepRules.fileName(" City ")).isEqualTo("city.csv");
    assertThat(PrepRules.fileName("---")).isEqualTo("inventory.csv");
    assertThat(PrepRules.fileName("a".repeat(70))).isEqualTo("a".repeat(60) + ".csv");
    assertThat(PrepRules.fileName("a!".repeat(31))).isEqualTo("a-".repeat(29) + "a.csv");
    assertThat(PrepRules.catalogName(" Crocin ", "Other", "DR100")).isEqualTo("Crocin");
    assertThat(PrepRules.catalogName(null, " Shelf ", "DR100")).isEqualTo("Shelf");
    assertThat(PrepRules.catalogName(" ", " Shelf ", "DR100")).isEqualTo("Shelf");
    assertThat(PrepRules.catalogName(null, null, "DR100")).isEqualTo("DR100");
    assertThat(PrepRules.catalogName(null, "  ", "DR100")).isEqualTo("DR100");
    assertThat(PrepRules.catalogName(" ", null, "DR100")).isEqualTo("DR100");
    assertThat(PrepRules.money(new BigDecimal("12.50"))).isEqualTo("12.50");
  }

  @Test
  void accessAndLineKey() {
    assertThat(PrepAccess.allowed(principal(AccountKind.ADMIN, false))).isTrue();
    assertThat(PrepAccess.allowed(principal(AccountKind.ADMIN, true))).isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.PLATFORM_STAFF, false, "sales"))).isTrue();
    assertThat(PrepAccess.allowed(principal(AccountKind.PLATFORM_STAFF, true, "sales"))).isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.PLATFORM_STAFF, false, "support")))
        .isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.PHARMACY_OWNER, false))).isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.PHARMACY_STAFF, false))).isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.CUSTOMER, false))).isFalse();
    assertThat(PrepAccess.allowed(principal(AccountKind.RIDER, false))).isFalse();

    UUID listId = UUID.randomUUID();
    PrepLine.Key left = new PrepLine.Key(listId, 1);
    PrepLine.Key same = new PrepLine.Key(listId, 1);
    PrepLine.Key otherList = new PrepLine.Key(UUID.randomUUID(), 1);
    PrepLine.Key otherPosition = new PrepLine.Key(listId, 2);
    PrepLine.Key empty = new PrepLine.Key();
    assertThat(empty.listId).isNull();
    assertThat(empty.position).isZero();
    assertThat(left).isEqualTo(left);
    assertThat(left).isEqualTo(same);
    assertThat(left.hashCode()).isEqualTo(same.hashCode());
    assertThat(left).isNotEqualTo(otherList);
    assertThat(left).isNotEqualTo(otherPosition);
    assertThat(left).isNotEqualTo("1");
    assertThat(left).isNotEqualTo(null);
    assertThat(otherList.hashCode()).isNotEqualTo(left.hashCode());
  }

  private static Principal principal(AccountKind kind, boolean disabled, String... subtypes) {
    return new Principal(
        UUID.randomUUID(), kind, null, disabled, false, null, List.of(), List.of(subtypes));
  }

  private static Map<String, Object> fullRow() {
    Map<String, Object> row = ok(" DR100 ");
    row.put("productName", " Crocin ");
    row.put("batchNo", " B1 ");
    row.put("expiry", " 2027-01 ");
    row.put("qty", "10");
    row.put("free", 0);
    row.put("rate", "12.5");
    row.put("mrp", "25.00");
    row.put("gst", 12);
    row.put("position", 9);
    return row;
  }

  private static Map<String, Object> ok(String productId) {
    Map<String, Object> row = new HashMap<>();
    row.put("productId", productId);
    row.put("productName", "Crocin");
    return row;
  }

  private static Map<String, Object> with(Map<String, Object> row, Object... pairs) {
    for (int i = 0; i < pairs.length; i += 2) {
      row.put((String) pairs[i], pairs[i + 1]);
    }
    return row;
  }

  private static Line blankBatch(Line line) {
    return new Line(
        line.productId(),
        line.productName(),
        "",
        line.expiry(),
        line.qty(),
        line.free(),
        line.rate(),
        line.mrp(),
        line.gst());
  }

  private static Line copy(Line line, String batch, String expiry, Integer qty, Integer free) {
    return new Line(
        line.productId(),
        line.productName(),
        batch,
        expiry,
        qty,
        free,
        line.rate(),
        line.mrp(),
        line.gst());
  }

  private static void assertInvalid(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
    assertThatThrownBy(call).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
