package in.medmate.pharmacy.domain.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.stock.StockRules.Asked;
import in.medmate.pharmacy.domain.stock.StockRules.Bill;
import in.medmate.pharmacy.domain.stock.StockRules.Conflict;
import in.medmate.pharmacy.domain.stock.StockRules.Invalid;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import in.medmate.pharmacy.domain.stock.StockRules.OnHand;
import in.medmate.pharmacy.domain.stock.StockRules.PurchaseDraft;
import in.medmate.pharmacy.domain.stock.StockRules.ReturnPlan;
import in.medmate.pharmacy.domain.stock.StockRules.Shelf;
import in.medmate.pharmacy.domain.stock.StockRules.Source;
import in.medmate.pharmacy.domain.stock.StockRules.Summary;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StockRulesTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
  private static final YearMonth MONTH = YearMonth.of(2026, 11);

  @Test
  void gstFreeQuantityAndLedgerUsePaidUnitsOnly() {
    Bill plain =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 2, 0, "10.50", "18", 0)), TODAY)
            .bill();
    assertThat(plain.taxable()).isEqualByComparingTo("21.00");
    assertThat(plain.gst()).isEqualByComparingTo("0.00");
    assertThat(plain.ledgerRupees()).isEqualTo(21);
    assertThat(StockRules.posts(plain.ledgerRupees())).isTrue();

    Bill free =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 1, "10.50", "18", 0)), TODAY)
            .bill();
    assertThat(free.taxable()).isEqualByComparingTo("10.50");
    assertThat(free.gst()).isEqualByComparingTo("0.00");
    assertThat(free.total()).isEqualByComparingTo("10.50");
    assertThat(free.ledgerRupees()).isEqualTo(11);

    Bill taxed =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 1, "10.50", "18", 18)), TODAY)
            .bill();
    assertThat(taxed.gst()).isEqualByComparingTo("1.89");
    assertThat(taxed.total()).isEqualByComparingTo("12.39");
    assertThat(taxed.ledgerRupees()).isEqualTo(12);

    for (int slab : List.of(0, 5, 12, 18)) {
      assertThat(
              StockRules.purchase(
                      body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "10", "12", slab)),
                      TODAY)
                  .lines())
          .hasSize(1);
    }
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "10", "12", 28)), TODAY))
        .isInstanceOf(Invalid.class)
        .hasMessage("GST percent is not recognised");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "10", "12", 9)), TODAY))
        .isInstanceOf(Invalid.class)
        .hasMessage("GST percent is not recognised");

    Bill half =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "0.50", "1", 0)), TODAY)
            .bill();
    assertThat(half.ledgerRupees()).isEqualTo(1);
    assertThat(StockRules.posts(1)).isTrue();
    Bill under =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "0.49", "1", 0)), TODAY)
            .bill();
    assertThat(under.ledgerRupees()).isZero();
    assertThat(StockRules.posts(0)).isFalse();
    assertThat(StockRules.posts(-1)).isFalse();

    assertThat(StockRules.shelfCost(0, new BigDecimal("10.50"))).isEqualByComparingTo("0.00");
    assertThat(StockRules.shelfCost(2, new BigDecimal("10.50"))).isEqualByComparingTo("21.00");
    assertThat(StockRules.shelfRetail(0, new BigDecimal("18"))).isEqualByComparingTo("0.00");
    assertThat(StockRules.shelfRetail(3, new BigDecimal("18"))).isEqualByComparingTo("54.00");
  }

  @Test
  void lowIsPositiveStockAtOrBelowReorderAndZeroIsOut() {
    assertThat(StockRules.low(0, 20)).isFalse();
    assertThat(StockRules.out(0)).isTrue();
    assertThat(StockRules.low(20, 20)).isTrue();
    assertThat(StockRules.low(21, 20)).isFalse();
    assertThat(StockRules.out(1)).isFalse();
    assertThat(StockRules.low(1, 0)).isFalse();
    assertThat(StockRules.listed("low", 0, 20, false, false)).isFalse();
    assertThat(StockRules.listed("out", 0, 20, false, false)).isTrue();
    assertThat(StockRules.listed("low", 20, 20, false, false)).isTrue();
    assertThat(StockRules.listed("expiring", 5, 20, true, false)).isTrue();
    assertThat(StockRules.listed("expired", 5, 20, false, true)).isTrue();
    assertThat(StockRules.listed("all", 5, 20, false, false)).isTrue();
    assertThat(StockRules.filter(null)).isEqualTo("all");
    assertThat(StockRules.filter("  ")).isEqualTo("all");
    assertThat(StockRules.filter(" low ")).isEqualTo("low");
    for (String filter : List.of("all", "low", "out", "expiring", "expired")) {
      assertThat(StockRules.filter(filter)).isEqualTo(filter);
    }
    assertThatThrownBy(() -> StockRules.filter("priced"))
        .isInstanceOf(Invalid.class)
        .hasMessage("Filter is not valid");
  }

  @Test
  void expiringWindowKeepsTheCurrentMonthAndTheNextFour() {
    assertThat(StockRules.expiring(1, "2026-11", MONTH)).isTrue();
    assertThat(StockRules.expiring(1, "2027-03", MONTH)).isTrue();
    assertThat(StockRules.expiring(1, "2027-04", MONTH)).isFalse();
    assertThat(StockRules.expiring(1, "2026-10", MONTH)).isFalse();
    assertThat(StockRules.expiring(0, "2026-11", MONTH)).isFalse();
    assertThat(StockRules.expiring(1, "", MONTH)).isFalse();
    assertThat(StockRules.expiring(1, "   ", MONTH)).isFalse();
    assertThat(StockRules.expiring(1, null, MONTH)).isFalse();
    assertThat(StockRules.expiring(1, "nope", MONTH)).isFalse();
    assertThat(StockRules.expired(1, "2026-10", MONTH)).isTrue();
    assertThat(StockRules.expired(1, "2026-11", MONTH)).isFalse();
    assertThat(StockRules.expired(0, "2026-10", MONTH)).isFalse();
    assertThat(StockRules.expired(1, "", MONTH)).isFalse();
    assertThat(StockRules.expired(1, null, MONTH)).isFalse();
    assertThat(StockRules.expired(1, "nope", MONTH)).isFalse();

    BatchFact free =
        new BatchFact(
            "DR", "B1", "2026-11", 5, 0, new BigDecimal("10.00"), new BigDecimal("18.00"), 0);
    Shelf freeShelf = StockRules.shelf(List.of(free), 20, MONTH);
    assertThat(freeShelf.cost()).isEqualByComparingTo("0.00");
    assertThat(freeShelf.retail()).isEqualByComparingTo("90.00");
    assertThat(freeShelf.expiring()).isTrue();
    assertThat(freeShelf.expiringCost()).isEqualByComparingTo("0.00");
    assertThat(freeShelf.low()).isTrue();
    assertThat(freeShelf.out()).isFalse();

    BatchFact paid =
        new BatchFact(
            "DR", "B2", "2026-10", 2, 2, new BigDecimal("10.50"), new BigDecimal("18.00"), 12);
    Shelf paidShelf = StockRules.shelf(List.of(paid), 20, MONTH);
    assertThat(paidShelf.cost()).isEqualByComparingTo("21.00");
    assertThat(paidShelf.expired()).isTrue();
    assertThat(paidShelf.expiring()).isFalse();
    assertThat(StockRules.shelf(null, 20, MONTH).out()).isTrue();
    assertThat(StockRules.shelf(List.of(), 20, MONTH).units()).isZero();
    Summary summary =
        StockRules.summarize(List.of(freeShelf, paidShelf, StockRules.shelf(List.of(), 20, MONTH)));
    assertThat(summary.skuCount()).isEqualTo(3);
    assertThat(summary.lowCount()).isEqualTo(2);
    assertThat(summary.outCount()).isEqualTo(1);
    assertThat(summary.expiringCount()).isEqualTo(1);
    assertThat(summary.cost()).isEqualByComparingTo("21.00");
    assertThat(StockRules.summarize(List.of()).skuCount()).isZero();
  }

  @Test
  void loosePurchaseStoresPackSizeAndOpenTabletsStayOnTheShelf() {
    Map<String, Object> row = line("DR", "B1", "2027-06", 2, 0, "10.00", "30.00", 12);
    row.put("sellLoose", true);
    row.put("unitsPerPack", new BigDecimal("10"));
    Line bought = StockRules.purchase(body("2026-11-14", row), TODAY).lines().get(0);
    assertThat(bought.qty()).isEqualTo(2);
    assertThat(bought.sellLoose()).isFalse();
    Line plain =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "10.00", "30.00", 12)), TODAY)
            .lines()
            .get(0);
    StockRules.requireTerms("2027-06", new BigDecimal("30.00"), bought);
    StockRules.requireTerms("2027-06", new BigDecimal("30.00"), plain);
    assertThat(StockRules.packSize(new BigDecimal("10"))).isEqualTo(10);
    assertThat(StockRules.packSize(null)).isNull();
    assertThat(StockRules.packSize(new BigDecimal("1.5"))).isNull();
    assertThat(StockRules.packSize(new BigDecimal("1"))).isNull();
    assertThat(StockRules.packSize(new BigDecimal("1000"))).isNull();
    assertThatThrownBy(() -> StockRules.sellLoose(null))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.SELL_LOOSE);
    assertThatThrownBy(() -> StockRules.sellLoose(Map.of()))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.SELL_LOOSE);
    assertThatThrownBy(() -> StockRules.sellLoose(Map.of("sellLoose", "yes")))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.SELL_LOOSE);
    assertThat(StockRules.sellLoose(Map.of("sellLoose", true))).isTrue();
    assertThatThrownBy(() -> StockRules.onlineSellable(null))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.ONLINE_SELLABLE);
    assertThatThrownBy(() -> StockRules.onlineSellable(Map.of()))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.ONLINE_SELLABLE);
    assertThatThrownBy(() -> StockRules.onlineSellable(Map.of("onlineSellable", "yes")))
        .isInstanceOf(Invalid.class)
        .hasMessage(StockRules.ONLINE_SELLABLE);
    assertThat(StockRules.onlineSellable(Map.of("onlineSellable", false))).isFalse();
    BatchFact open =
        new BatchFact(
            "DR",
            "B1",
            "2027-06",
            0,
            0,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            true,
            10,
            4,
            true);
    Shelf shelf = StockRules.shelf(List.of(open), 20, MONTH);
    assertThat(shelf.out()).isFalse();
    assertThat(shelf.retail()).isEqualByComparingTo("12.00");
    assertThat(shelf.cost()).isEqualByComparingTo("4.00");
    BatchFact freeOpen =
        new BatchFact(
            "DR",
            "B2",
            "2027-06",
            0,
            0,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            true,
            10,
            4,
            false);
    BatchFact noPack =
        new BatchFact(
            "DR",
            "B3",
            "2027-06",
            0,
            0,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            true,
            null,
            4,
            true);
    BatchFact empty =
        new BatchFact(
            "DR", "B4", "2027-06", 0, 0, new BigDecimal("10.00"), new BigDecimal("30.00"), 12);
    Shelf mixedShelf = StockRules.shelf(List.of(freeOpen, noPack, empty), 20, MONTH);
    assertThat(mixedShelf.out()).isFalse();
    assertThat(mixedShelf.retail()).isEqualByComparingTo("12.00");
    Map<String, Object> first = line("DR", "B1", "2027-06", 1, 0, "10.00", "30.00", 12);
    first.put("sellLoose", true);
    first.put("unitsPerPack", new BigDecimal("10"));
    Map<String, Object> again = line("DR", "B1", "2027-06", 1, 0, "10.00", "30.00", 12);
    again.put("sellLoose", false);
    again.put("unitsPerPack", new BigDecimal("8"));
    assertThat(StockRules.purchase(body("2026-11-14", List.of(first, again)), TODAY).lines())
        .hasSize(1);
  }

  @Test
  void aLaterReceiptMustMatchWhatIsPrintedOnTheBatch() {
    Line stored =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "10.50", "18", 12)), TODAY)
            .lines()
            .get(0);
    StockRules.requireTerms("2027-06", new BigDecimal("18.00"), stored);
    assertThatThrownBy(() -> StockRules.requireTerms("2027-07", stored.mrp(), stored))
        .isInstanceOf(Conflict.class)
        .hasMessage(StockRules.BATCH_TERMS);
    assertThatThrownBy(
            () -> StockRules.requireTerms(stored.expiry(), new BigDecimal("19.00"), stored))
        .isInstanceOf(Conflict.class);
    StockRules.room(1, 1, 1, 0);
    assertThatThrownBy(() -> StockRules.room(Integer.MAX_VALUE, 0, 1, 0))
        .isInstanceOf(Invalid.class)
        .hasMessage("Quantity must be a whole number");
  }

  @Test
  void oneInvoiceMergesAMatchingBatchAndRejectsAMismatch() {
    PurchaseDraft merged =
        StockRules.purchase(
            body(
                "2026-11-14",
                List.of(
                    line("DR", "B1", "2027-06", 1, 1, "10.50", "18", 5),
                    line("DR", "B1", "2027-06", 2, 0, "10.50", "18.00", 5))),
            TODAY);
    assertThat(merged.lines()).hasSize(1);
    assertThat(merged.lines().get(0).qty()).isEqualTo(3);
    assertThat(merged.lines().get(0).freeQty()).isEqualTo(1);
    assertThat(merged.lines().get(0).amount()).isEqualByComparingTo("31.50");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        List.of(
                            line("DR", "B1", "2027-06", 1, 0, "10", "18", 5),
                            line("DR", "B1", "2028-01", 1, 0, "10", "18", 5))),
                    TODAY))
        .hasMessage("Batch details do not match");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        List.of(
                            line("DR", "B1", "2027-06", 1, 0, "10", "18", 5),
                            line("DR", "B1", "2027-06", 1, 0, "11", "18", 5))),
                    TODAY))
        .hasMessage("Batch details do not match");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        List.of(
                            line("DR", "B1", "2027-06", 1, 0, "10", "18", 5),
                            line("DR", "B1", "2027-06", 1, 0, "10", "19", 5))),
                    TODAY))
        .hasMessage("Batch details do not match");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        List.of(
                            line("DR", "B1", "2027-06", 1, 0, "10", "18", 5),
                            line("DR", "B1", "2027-06", 1, 0, "10", "18", 12))),
                    TODAY))
        .hasMessage("Batch details do not match");
    Map<String, Object> huge = line("DR", "B1", "2027-06", 1, 0, "10", "18", 0);
    huge.put("qty", new BigDecimal(Integer.MAX_VALUE));
    Map<String, Object> again = line("DR", "B1", "2027-06", 1, 0, "10", "18", 0);
    again.put("qty", new BigDecimal(Integer.MAX_VALUE));
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", List.of(huge, again)), TODAY))
        .hasMessage("Quantity must be a whole number");
  }

  @Test
  void purchaseAndReturnInputsAreRejectedBeforeTheyTouchStock() {
    assertThatThrownBy(() -> StockRules.purchase(null, TODAY))
        .hasMessage("Distributor is required");
    assertThatThrownBy(() -> StockRules.purchase(Map.of("distributorId", "  "), TODAY))
        .hasMessage("Distributor is required");
    assertThatThrownBy(() -> StockRules.purchase(Map.of("distributorId", 1), TODAY))
        .hasMessage("Distributor is required");
    assertThatThrownBy(() -> StockRules.purchase(Map.of("distributorId", "D".repeat(41)), TODAY))
        .hasMessage("Distributor is required");
    Map<String, Object> missingInvoice = new LinkedHashMap<>();
    missingInvoice.put("distributorId", "DST-001");
    assertThatThrownBy(() -> StockRules.purchase(missingInvoice, TODAY))
        .hasMessage("Invoice number is required");
    Map<String, Object> badDate =
        body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "1", "1", 0));
    badDate.put("invoiceDate", "yesterday");
    assertThatThrownBy(() -> StockRules.purchase(badDate, TODAY))
        .hasMessage("Invoice date is not valid");
    badDate.put("invoiceDate", 1);
    assertThatThrownBy(() -> StockRules.purchase(badDate, TODAY))
        .hasMessage("Invoice date is not valid");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body("2026-11-15", line("DR", "B1", "2027-06", 1, 0, "1", "1", 0)), TODAY))
        .hasMessage("Invoice date is in the future");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", List.of()), TODAY))
        .hasMessage("Add at least one line");
    Map<String, Object> notLines = body("2026-11-14", List.of());
    notLines.put("lines", "nope");
    assertThatThrownBy(() -> StockRules.purchase(notLines, TODAY))
        .hasMessage("Add at least one line");
    List<Map<String, Object>> tooMany = new ArrayList<>();
    for (int i = 0; i < 201; i++) {
      tooMany.add(line("DR" + i, "B1", "2027-06", 1, 0, "1", "1", 0));
    }
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", tooMany), TODAY))
        .hasMessage("A purchase can have at most 200 lines");
    assertThatThrownBy(
            () -> StockRules.purchase(body("2026-11-14", List.of(Map.of("productId", 1))), TODAY))
        .hasMessage("Product is required");
    Map<String, Object> badLine = line(" ", "B1", "2027-06", 1, 0, "1", "1", 0);
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Product is required");
    badLine.put("productId", "DR");
    badLine.put("batchNo", "");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Batch number is required");
    badLine.put("batchNo", "B1");
    badLine.put("expiry", "2027-13");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Expiry is not valid");
    badLine.put("expiry", 202706);
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Expiry is not valid");
    badLine.put("expiry", "2026-10");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Batch is expired");
    badLine.put("expiry", "2026-11");
    assertThat(StockRules.purchase(body("2026-11-14", badLine), TODAY).lines().get(0).expiry())
        .isEqualTo("2026-11");
    badLine.put("expiry", "2027-06");
    badLine.put("qty", new BigDecimal("-1"));
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Quantity must be a whole number");
    badLine.put("qty", new BigDecimal("1.5"));
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Quantity must be a whole number");
    badLine.put("qty", "two");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Quantity must be a whole number");
    badLine.put("qty", Boolean.FALSE);
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Quantity must be a whole number");
    Map<String, Object> notALine = body("2026-11-14", List.of());
    notALine.put("lines", List.of("x"));
    assertThatThrownBy(() -> StockRules.purchase(notALine, TODAY))
        .hasMessage("Product is required");
    badLine.put("qty", new BigDecimal("0"));
    badLine.put("freeQty", new BigDecimal("0"));
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Add at least one unit");
    badLine.put("qty", new BigDecimal("1"));
    badLine.put("rate", "-1");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Rate is not valid");
    badLine.put("rate", "10.501");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Rate is not valid");
    badLine.put("rate", "1000000000000.00");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Rate is not valid");
    badLine.put("rate", Boolean.TRUE);
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("Rate is not valid");
    badLine.put("rate", "10.500");
    badLine.put("mrp", null);
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("MRP is not valid");
    badLine.put("mrp", "18");
    badLine.put("gst", new BigDecimal("18.5"));
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", badLine), TODAY))
        .hasMessage("GST percent is not recognised");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body("2026-11-14", line("DR", "B1", "2027-06", 1, 0, "3000000000.00", "1", 0)),
                    TODAY))
        .hasMessage("Bill total is too large");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        line("DR", "B1", "2027-06", 10, 0, "999999999999.99", "1", 0)),
                    TODAY))
        .hasMessage("Bill total is too large");
    assertThatThrownBy(
            () ->
                StockRules.purchase(
                    body(
                        "2026-11-14",
                        line("DR", "B1", "2027-06", 1, 0, "999999999999.99", "1", 18)),
                    TODAY))
        .hasMessage("Bill total is too large");
    PurchaseDraft stringQty =
        StockRules.purchase(
            body("2026-11-14", line(" DR ", " B1 ", "2027-06", 1, 0, " 10.50 ", "18", 0)), TODAY);
    Map<String, Object> typed = line("DR", "B1", "2027-06", 1, 0, "10", "18", 0);
    typed.put("qty", "2");
    assertThat(StockRules.purchase(body("2026-11-14", typed), TODAY).lines().get(0).qty())
        .isEqualTo(2);
    assertThat(stringQty.distributorCode()).isEqualTo("DST-001");
    assertThat(stringQty.invoiceNo()).isEqualTo("INV-1");
    assertThat(stringQty.lines().get(0).productId()).isEqualTo("DR");
    assertThat(stringQty.lines().get(0).batchNo()).isEqualTo("B1");
  }

  @Test
  void aReturnCannotExceedTheLineOrTheBatch() {
    assertThatThrownBy(() -> StockRules.requested(null)).hasMessage("Return at least one unit");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", "no")))
        .hasMessage("Return at least one unit");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of("x"))))
        .hasMessage("Return line was not found");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(Map.of()))))
        .hasMessage("Return line was not found");
    Map<String, Object> badQty = new LinkedHashMap<>();
    badQty.put("position", new BigDecimal("1"));
    badQty.put("qty", new BigDecimal("-1"));
    badQty.put("freeQty", new BigDecimal("0"));
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(badQty))))
        .hasMessage("Quantity must be a whole number");
    badQty.put("qty", new BigDecimal("0"));
    badQty.put("freeQty", new BigDecimal("-1"));
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(badQty))))
        .hasMessage("Quantity must be a whole number");
    badQty.put("freeQty", new BigDecimal("0"));
    badQty.put("qty", "");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(badQty))))
        .hasMessage("Quantity must be a whole number");
    badQty.put("qty", "1.5");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(badQty))))
        .hasMessage("Quantity must be a whole number");
    assertThatThrownBy(
            () ->
                StockRules.requested(
                    Map.of(
                        "lines",
                        List.of(
                            Map.of(
                                "position",
                                new BigDecimal("1"),
                                "qty",
                                new BigDecimal("0"),
                                "freeQty",
                                new BigDecimal("0"))))))
        .hasMessage("Return at least one unit");
    assertThatThrownBy(
            () -> StockRules.requested(Map.of("lines", List.of(ask(1, 1, 0), ask(1, 1, 0)))))
        .hasMessage("Return line is repeated");
    assertThat(StockRules.requested(Map.of("lines", List.of(ask(1, 0, 1)))))
        .containsExactly(new Asked(1, 0, 1));
    List<Asked> asked = StockRules.requested(Map.of("lines", List.of(ask(1, 0, 0), ask(1, 1, 1))));
    assertThat(asked).containsExactly(new Asked(1, 1, 1));
    assertThatThrownBy(() -> StockRules.headerReason(null))
        .hasMessage("A return reason is required");
    assertThatThrownBy(() -> StockRules.headerReason(Map.of()))
        .hasMessage("A return reason is required");
    assertThatThrownBy(() -> StockRules.headerReason(Map.of("reason", 1)))
        .hasMessage("A return reason is required");
    assertThatThrownBy(() -> StockRules.headerReason(Map.of("reason", "x".repeat(241))))
        .hasMessage("A return reason is required");
    assertThat(StockRules.headerReason(Map.of("reason", "  Damaged  "))).isEqualTo("Damaged");
    Map<String, Object> badReason = ask(1, 1, 0);
    badReason.put("reason", "Nope");
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(badReason))))
        .hasMessage("Return reason is not valid");
    Map<String, Object> typedReason = ask(1, 1, 0);
    typedReason.put("reason", 1);
    assertThatThrownBy(() -> StockRules.requested(Map.of("lines", List.of(typedReason))))
        .hasMessage("Return reason is not valid");
    Map<String, Object> blankReason = ask(1, 1, 0);
    blankReason.put("reason", "  ");
    assertThat(StockRules.requested(Map.of("lines", List.of(blankReason))))
        .containsExactly(new Asked(1, 1, 0, ""));
    Map<String, Object> lineReason = ask(1, 1, 0);
    lineReason.put("reason", "Near expiry");
    assertThat(StockRules.requested(Map.of("lines", List.of(lineReason))))
        .containsExactly(new Asked(1, 1, 0, "Near expiry"));
    List<Source> sources =
        List.of(
            new Source(
                1, "DR", "B1", 2, 1, new BigDecimal("10.50"), BigDecimal.ZERO, 0, 2, List.of()));
    ReturnPlan plan =
        StockRules.plan(sources, asked, Map.of(StockRules.batchKey("DR", "B1"), new OnHand(3, 2)));
    assertThat(plan.bill().ledgerRupees()).isEqualTo(11);
    StockRules.plan(
        List.of(
            new Source(
                1, "DR", "B1", 2, 1, new BigDecimal("10.50"), BigDecimal.ZERO, 0, 2, List.of(0))),
        List.of(new Asked(1, 1, 0)),
        Map.of(StockRules.batchKey("DR", "B1"), new OnHand(3, 2)));
    StockRules.plan(
        List.of(
            new Source(1, "DR", "B1", 2, 1, new BigDecimal("10.50"), BigDecimal.ZERO, 0, 2, null)),
        List.of(new Asked(1, 1, 0)),
        Map.of(StockRules.batchKey("DR", "B1"), new OnHand(3, 2)));
    assertThatThrownBy(() -> StockRules.plan(sources, List.of(new Asked(2, 1, 0)), Map.of()))
        .hasMessage("Return line was not found");
    assertThatThrownBy(() -> StockRules.plan(sources, List.of(new Asked(1, 3, 0)), Map.of()))
        .hasMessage("Return is more than the quantity received");
    assertThatThrownBy(() -> StockRules.plan(sources, List.of(new Asked(1, 0, 2)), Map.of()))
        .hasMessage("Return is more than the quantity received");
    assertThatThrownBy(
            () ->
                StockRules.plan(
                    sources,
                    List.of(new Asked(1, 2, 0)),
                    Map.of(StockRules.batchKey("DR", "B1"), new OnHand(3, 1))))
        .hasMessage("Return is more than the batch");
    assertThatThrownBy(
            () ->
                StockRules.plan(
                    sources,
                    List.of(new Asked(1, 0, 1)),
                    Map.of(StockRules.batchKey("DR", "B1"), new OnHand(2, 2))))
        .hasMessage("Return is more than the batch");
    assertThatThrownBy(() -> StockRules.plan(sources, List.of(new Asked(1, 1, 0)), Map.of()))
        .hasMessage("Return is more than the batch");
    List<Source> pair =
        List.of(
            new Source(1, "DR", "B1", 1, 0, new BigDecimal("10"), BigDecimal.ZERO, 0, 1, List.of()),
            new Source(
                2, "DR", "B1", 1, 0, new BigDecimal("10"), BigDecimal.ZERO, 0, 1, List.of()));
    assertThatThrownBy(
            () ->
                StockRules.plan(
                    pair,
                    List.of(new Asked(1, 1, 0), new Asked(2, 1, 0)),
                    Map.of(StockRules.batchKey("DR", "B1"), new OnHand(1, 1))))
        .hasMessage("Return is more than the batch");
  }

  @Test
  void twoPartialReturnsSumToTheOriginalLineLedger() {
    int original =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 2, 0, "10.50", "18", 0)), TODAY)
            .bill()
            .ledgerRupees();
    OnHand hand = new OnHand(2, 2);
    int first =
        StockRules.plan(
                List.of(
                    new Source(
                        1,
                        "DR",
                        "B1",
                        2,
                        0,
                        new BigDecimal("10.50"),
                        BigDecimal.ZERO,
                        0,
                        2,
                        List.of())),
                List.of(new Asked(1, 1, 0)),
                Map.of(StockRules.batchKey("DR", "B1"), hand))
            .bill()
            .ledgerRupees();
    int second =
        StockRules.plan(
                List.of(
                    new Source(
                        1,
                        "DR",
                        "B1",
                        1,
                        0,
                        new BigDecimal("10.50"),
                        BigDecimal.ZERO,
                        0,
                        2,
                        List.of(1))),
                List.of(new Asked(1, 1, 0)),
                Map.of(StockRules.batchKey("DR", "B1"), hand))
            .bill()
            .ledgerRupees();
    assertThat(first + second).isEqualTo(original);
    assertThat(first).isEqualTo(11);
    assertThat(second).isEqualTo(10);

    int whole =
        StockRules.purchase(
                body("2026-11-14", line("DR", "B1", "2027-06", 2, 0, "10.00", "18", 0)), TODAY)
            .bill()
            .ledgerRupees();
    int left =
        StockRules.plan(
                List.of(
                    new Source(
                        1,
                        "DR",
                        "B1",
                        2,
                        0,
                        new BigDecimal("10.00"),
                        BigDecimal.ZERO,
                        0,
                        2,
                        List.of())),
                List.of(new Asked(1, 1, 0)),
                Map.of(StockRules.batchKey("DR", "B1"), new OnHand(2, 2)))
            .bill()
            .ledgerRupees();
    int right =
        StockRules.plan(
                List.of(
                    new Source(
                        1,
                        "DR",
                        "B1",
                        1,
                        0,
                        new BigDecimal("10.00"),
                        BigDecimal.ZERO,
                        0,
                        2,
                        List.of(1))),
                List.of(new Asked(1, 1, 0)),
                Map.of(StockRules.batchKey("DR", "B1"), new OnHand(1, 1)))
            .bill()
            .ledgerRupees();
    assertThat(whole).isEqualTo(20);
    assertThat(left).isEqualTo(10);
    assertThat(right).isEqualTo(10);
    assertThat(left + right).isEqualTo(whole);
  }

  @Test
  void shelfEditsAndPagesFollowTheContract() throws Exception {
    assertThat(StockRules.reorder(new BigDecimal("0"))).isZero();
    assertThat(StockRules.reorder("4")).isEqualTo(4);
    assertThatThrownBy(() -> StockRules.reorder(new BigDecimal("-1")))
        .hasMessage("Reorder level must be zero or more");
    assertThatThrownBy(() -> StockRules.reorder(null))
        .hasMessage("Reorder level must be zero or more");
    assertThat(StockRules.hsn(Map.of("hsn", "3004"))).isEqualTo("3004");
    assertThat(StockRules.hsn(Map.of("hsn", " 300490 "))).isEqualTo("300490");
    assertThat(StockRules.hsn(Map.of("hsn", "30049011"))).isEqualTo("30049011");
    assertThat(StockRules.hsn(Map.of("hsn", "  "))).isNull();
    assertThatThrownBy(() -> StockRules.hsn(null)).hasMessage("HSN is required");
    assertThatThrownBy(() -> StockRules.hsn(Map.of())).hasMessage("HSN is required");
    Map<String, Object> nullHsn = new LinkedHashMap<>();
    nullHsn.put("hsn", null);
    assertThatThrownBy(() -> StockRules.hsn(nullHsn)).hasMessage("HSN is required");
    assertThatThrownBy(() -> StockRules.hsn(Map.of("hsn", "30049")))
        .hasMessage("HSN must be 4, 6, or 8 digits");
    assertThatThrownBy(() -> StockRules.hsn(Map.of("hsn", "3004901")))
        .hasMessage("HSN must be 4, 6, or 8 digits");
    Map<String, Object> number = new LinkedHashMap<>();
    number.put("hsn", 3004);
    assertThatThrownBy(() -> StockRules.hsn(number)).hasMessage("HSN must be 4, 6, or 8 digits");
    assertThat(StockRules.online(Map.of("onlineMrp", "120.00", "onlinePrice", "99")).price())
        .isEqualByComparingTo("99.00");
    assertThat(
            StockRules.online(
                    Map.of(
                        "onlineMrp",
                        new BigDecimal("10.00"),
                        "onlinePrice",
                        new BigDecimal("10.00")))
                .mrp())
        .isEqualByComparingTo("10.00");
    assertThatThrownBy(() -> StockRules.online(null)).hasMessage("Online MRP is required");
    assertThatThrownBy(() -> StockRules.online(Map.of("onlinePrice", "1")))
        .hasMessage("Online MRP is not valid");
    assertThatThrownBy(() -> StockRules.online(Map.of("onlineMrp", "-1", "onlinePrice", "1")))
        .hasMessage("Online MRP is not valid");
    assertThatThrownBy(
            () -> StockRules.online(Map.of("onlineMrp", "100000000000", "onlinePrice", "1")))
        .hasMessage("Online MRP is not valid");
    assertThatThrownBy(() -> StockRules.online(Map.of("onlineMrp", "10", "onlinePrice", "nope")))
        .hasMessage("Online price is not valid");
    assertThatThrownBy(() -> StockRules.online(Map.of("onlineMrp", "10", "onlinePrice", "10.01")))
        .hasMessage("Online price cannot exceed online MRP");
    assertThat(StockRules.rack(" a3-12 ")).isEqualTo("A3-12");
    assertThatThrownBy(() -> StockRules.rack("  ")).hasMessage("Rack code is required");
    assertThatThrownBy(() -> StockRules.rack(1)).hasMessage("Rack code is required");
    assertThatThrownBy(() -> StockRules.rack("A".repeat(41))).hasMessage("Rack code is required");
    assertThat(StockRules.slot(null, "rack").present()).isFalse();
    assertThat(StockRules.slot(Map.of(), "rack").present()).isFalse();
    assertThat(StockRules.slot(map("rack", null), "rack").code()).isNull();
    assertThat(StockRules.slot(map("rack", "  "), "rack").code()).isNull();
    assertThat(StockRules.slot(map("rack", "b2"), "rack").code()).isEqualTo("B2");
    assertThatThrownBy(() -> StockRules.slot(map("rack", 1), "rack"))
        .hasMessage("Rack code is required");
    assertThatThrownBy(() -> StockRules.slot(map("rack", "A".repeat(41)), "rack"))
        .hasMessage("Rack code is required");
    assertThat(StockRules.bulkIds(List.of(" DR ", "DR", "OTC"))).containsExactly("DR", "OTC");
    assertThatThrownBy(() -> StockRules.bulkIds("DR")).hasMessage("Product is required");
    assertThatThrownBy(() -> StockRules.bulkIds(List.of(1))).hasMessage("Product is required");
    assertThatThrownBy(() -> StockRules.bulkIds(List.of("  "))).hasMessage("Product is required");
    assertThatThrownBy(() -> StockRules.bulkIds(List.of("D".repeat(81))))
        .hasMessage("Product is required");
    assertThatThrownBy(() -> StockRules.bulkIds(List.of())).hasMessage("Product is required");
    List<String> bulk = new ArrayList<>();
    for (int i = 0; i < 201; i++) {
      bulk.add("P" + i);
    }
    assertThatThrownBy(() -> StockRules.bulkIds(bulk))
        .hasMessage("A location can be set on at most 200 products");
    assertThat(StockRules.productIds(List.of(" DR ", "DR"))).containsExactly("DR");
    assertThatThrownBy(() -> StockRules.productIds(null)).hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> StockRules.productIds(List.of(1)))
        .hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> StockRules.productIds(List.of("")))
        .hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> StockRules.productIds(List.of("A,B")))
        .hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> StockRules.productIds(List.of("D".repeat(81))))
        .hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> StockRules.productIds(List.of()))
        .hasMessage("Send 1 to 200 product ids");
    List<String> ids = new ArrayList<>();
    for (int i = 0; i < 201; i++) {
      ids.add("P" + i);
    }
    assertThatThrownBy(() -> StockRules.productIds(ids)).hasMessage("Send 1 to 200 product ids");
    assertThat(StockRules.query("  ab ")).isEqualTo("ab");
    assertThat(StockRules.query("a".repeat(80))).hasSize(80);
    assertThatThrownBy(() -> StockRules.query(null)).hasMessage("q must be 2 to 80 characters");
    assertThatThrownBy(() -> StockRules.query("a")).hasMessage("q must be 2 to 80 characters");
    assertThatThrownBy(() -> StockRules.query("a".repeat(81)))
        .hasMessage("q must be 2 to 80 characters");
    assertThat(StockRules.limit(null)).isEqualTo(20);
    assertThat(StockRules.limit("  ")).isEqualTo(20);
    assertThat(StockRules.limit(" 50 ")).isEqualTo(50);
    assertThat(StockRules.limit("51")).isEqualTo(50);
    assertThat(StockRules.limit("1")).isEqualTo(1);
    assertThatThrownBy(() -> StockRules.limit("0")).hasMessage("limit must be a whole number");
    assertThatThrownBy(() -> StockRules.limit("no")).hasMessage("limit must be a whole number");
    assertThat(StockRules.page(null, null).page()).isEqualTo(1);
    assertThat(StockRules.page("  ", " ").size()).isEqualTo(25);
    assertThat(StockRules.page("2", "100").size()).isEqualTo(100);
    assertThat(StockRules.page("101", "1").page()).isEqualTo(101);
    assertThatThrownBy(() -> StockRules.page("0", "25")).hasMessage("Page is not valid");
    assertThatThrownBy(() -> StockRules.page("1", "101")).hasMessage("Page is not valid");
    assertThatThrownBy(() -> StockRules.page("x", "25")).hasMessage("Page is not valid");
    assertThat(StockRules.dates(null, " ").from()).isNull();
    assertThat(StockRules.dates("2026-11-01", null).to()).isNull();
    assertThat(StockRules.dates(null, "2026-11-14").from()).isNull();
    assertThat(StockRules.dates("2026-11-01", "2026-11-14").to()).isEqualTo(TODAY);
    assertThatThrownBy(() -> StockRules.dates("nope", null))
        .hasMessage("The date range is not valid.");
    assertThatThrownBy(() -> StockRules.dates("2026-11-01", "nope"))
        .hasMessage("The date range is not valid.");
    assertThatThrownBy(() -> StockRules.dates("2026-11-15", "2026-11-01"))
        .hasMessage("The date range is not valid.");
    assertThat(StockRules.inDates(TODAY, null, null)).isTrue();
    assertThat(StockRules.inDates(TODAY, TODAY, null)).isTrue();
    assertThat(StockRules.inDates(TODAY.minusDays(1), TODAY, null)).isFalse();
    assertThat(StockRules.inDates(TODAY, null, TODAY)).isTrue();
    assertThat(StockRules.inDates(TODAY.plusDays(1), null, TODAY)).isFalse();
    assertThat(StockRules.textHit(null, "Para")).isTrue();
    assertThat(StockRules.textHit("  ", "Para")).isTrue();
    assertThat(StockRules.textHit("par", null, "Para")).isTrue();
    assertThat(StockRules.textHit("zzz", null, "Para")).isFalse();
    assertThat(StockRules.textHit("par")).isFalse();
    assertThat(StockRules.exact(null, "dr")).isFalse();
    assertThat(StockRules.exact("DR", null)).isFalse();
    assertThat(StockRules.exact("DR", "  ")).isFalse();
    assertThat(StockRules.exact("DR100", " dr100 ")).isTrue();
    assertThat(StockRules.exact("DR100", "other")).isFalse();
    assertThat(StockRules.nextNumber(null)).isEqualTo(1);
    assertThat(StockRules.nextNumber(List.of())).isEqualTo(1);
    assertThat(StockRules.nextNumber(List.of(2, 8, 3))).isEqualTo(9);
    assertThatThrownBy(() -> StockRules.nextNumber(List.of(Integer.MAX_VALUE)))
        .hasMessage("Purchase codes are exhausted");
    assertThat(StockRules.code("PUR", 1)).isEqualTo("PUR-001");
    assertThat(StockRules.code("RET", 1000)).isEqualTo("RET-1000");
    assertThat(StockRules.money(null)).isNull();
    assertThat(StockRules.money(new BigDecimal("10.5"))).isEqualTo("10.50");
    assertThat(StockRules.fit(Integer.MAX_VALUE + 1L)).isEqualTo(Integer.MAX_VALUE);
    assertThat(StockRules.fit(Integer.MIN_VALUE - 1L)).isEqualTo(Integer.MIN_VALUE);
    assertThat(StockRules.fit(4)).isEqualTo(4);
    assertThat(StockRules.slice(List.of("a", "b"), 2, 1)).containsExactly("b");
    assertThat(StockRules.slice(List.of("a"), 3, 25)).isEmpty();
    assertThat(StockRules.batchKey("DR", "B1")).isEqualTo("DR\nB1");
    assertThat(StockRules.charge(List.of()).ledgerRupees()).isZero();
    Constructor<StockRules> constructor = StockRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static Map<String, Object> body(String date, Map<String, Object> line) {
    return body(date, List.of(line));
  }

  private static Map<String, Object> body(String date, List<Map<String, Object>> lines) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("distributorId", "DST-001");
    body.put("invoiceNo", "INV-1");
    body.put("invoiceDate", date);
    body.put("lines", lines);
    return body;
  }

  private static Map<String, Object> line(
      String product,
      String batch,
      String expiry,
      int qty,
      int free,
      String rate,
      String mrp,
      int gst) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("productId", product);
    row.put("batchNo", batch);
    row.put("expiry", expiry);
    row.put("qty", new BigDecimal(qty));
    row.put("freeQty", new BigDecimal(free));
    row.put("rate", rate);
    row.put("mrp", mrp);
    row.put("gst", new BigDecimal(gst));
    return row;
  }

  private static Map<String, Object> ask(int position, int qty, int free) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("position", new BigDecimal(position));
    row.put("qty", new BigDecimal(qty));
    row.put("freeQty", new BigDecimal(free));
    return row;
  }

  private static Map<String, Object> map(String key, Object value) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put(key, value);
    return row;
  }

  @Test
  void csvQuotesStockExports() {
    assertThat(StockRules.purchaseCsv(java.util.List.of()))
        .startsWith("type,id,distributor,invoiceNo,invoiceDate,items,taxable,gst,total\n");
    assertThat(
            StockRules.inventoryCsv(
                java.util.List.of(
                    new StockRules.InventoryCsvRow(
                        "Crocin \"Advance\"",
                        "Tablet",
                        1,
                        "2027-03",
                        5,
                        "18.00",
                        "",
                        "",
                        "50.00"))))
        .contains("\"Crocin \"\"Advance\"\"\"");
    assertThat(StockRules.rackCsv(java.util.List.of())).contains("Rack,2nd slot,Medicine");
    assertThat(
            StockRules.purchaseCsv(
                java.util.List.of(
                    new StockRules.PurchaseCsvRow(
                        "purchase", "PUR-1", null, null, null, 1, "10.00", "0.00", "10.00"))))
        .contains("PUR-1");
  }

  @Test
  void theTradeDiscountComesOffBeforeTax() {
    Map<String, Object> cut = line("DR", "B1", "2027-06", 10, 1, "100.00", "150", 12);
    cut.put("discount", "10");
    PurchaseDraft draft = StockRules.purchase(body("2026-11-14", cut), TODAY);
    assertThat(draft.bill().taxable()).isEqualByComparingTo("900.00");
    assertThat(draft.bill().gst()).isEqualByComparingTo("108.00");
    assertThat(draft.bill().ledgerRupees()).isEqualTo(1008);
    assertThat(draft.lines().get(0).rate()).isEqualByComparingTo("100.00");
    assertThat(draft.lines().get(0).netRate()).isEqualByComparingTo("90.00");

    // One batch on two lines is rounded once, as one line.
    Map<String, Object> part = line("DR", "B1", "2027-06", 1, 0, "12.35", "18", 0);
    part.put("discount", "7");
    assertThat(
            StockRules.purchase(body("2026-11-14", List.of(part, new HashMap<>(part))), TODAY)
                .bill()
                .taxable())
        .isEqualByComparingTo("22.97");
    Map<String, Object> other = new HashMap<>(part);
    other.put("discount", "8");
    assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", List.of(part, other)), TODAY))
        .hasMessage(StockRules.BATCH_LINE);
  }

  @Test
  void aTradeDiscountOutsideZeroToHundredIsRefused() {
    for (String wrong : List.of("100.01", "-1", "2.555", "ten")) {
      Map<String, Object> cut = line("DR", "B1", "2027-06", 1, 0, "10.00", "18", 0);
      cut.put("discount", wrong);
      assertThatThrownBy(() -> StockRules.purchase(body("2026-11-14", cut), TODAY))
          .hasMessage("Trade discount must be from 0 to 100 percent");
    }
  }

  @Test
  void aReturnGivesBackTheDiscountedPrice() {
    BigDecimal ten = new BigDecimal("10");
    BigDecimal rate = new BigDecimal("100.00");
    Map<String, OnHand> hand = Map.of(StockRules.batchKey("DR", "B1"), new OnHand(10, 10));
    ReturnPlan first =
        StockRules.plan(
            List.of(new Source(1, "DR", "B1", 10, 0, rate, ten, 12, 10, List.of())),
            List.of(new Asked(1, 3, 0)),
            hand);
    assertThat(first.bill().taxable()).isEqualByComparingTo("270.00");
    assertThat(first.bill().total()).isEqualByComparingTo("302.40");
    ReturnPlan rest =
        StockRules.plan(
            List.of(new Source(1, "DR", "B1", 7, 0, rate, ten, 12, 10, List.of(3))),
            List.of(new Asked(1, 7, 0)),
            hand);
    assertThat(first.bill().ledgerRupees() + rest.bill().ledgerRupees()).isEqualTo(1008);
  }
}
