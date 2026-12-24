package in.medmate.pharmacy.domain.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.stock.StockRules.Change;
import in.medmate.pharmacy.domain.stock.StockRules.Invalid;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockAdjustmentRulesTest {

  private static final YearMonth MONTH = YearMonth.of(2026, 12);

  @Test
  void eachReasonReadsItsOwnFields() {
    var opening =
        StockRules.adjustment(
            Map.of(
                "reason",
                "opening",
                "lines",
                List.of(
                    Map.of(
                        "productId",
                        "DR",
                        "batchNo",
                        "B1",
                        "expiry",
                        "2027-06",
                        "qty",
                        "4",
                        "freeQty",
                        "1",
                        "rate",
                        "10",
                        "mrp",
                        "18",
                        "gst",
                        "5"))),
            MONTH);
    assertThat(opening.opening()).hasSize(1);
    assertThat(opening.changes()).isEmpty();
    assertThat(opening.note()).isNull();

    Change count = change("count", Map.of("qty", "3", "looseQty", "2"));
    assertThat(count.qty()).isEqualTo(3);
    assertThat(count.looseQty()).isEqualTo(2);
    assertThat(change("count", Map.of("qty", "0")).looseQty()).isNull();
    assertThat(change("lost", Map.of("qty", "2")).qty()).isEqualTo(2);
    // An old expiry is a valid correction: the batch then stops selling.
    assertThat(change("correction", Map.of("expiry", "2024-01")).expiry()).isEqualTo("2024-01");
    assertThat(change("correction", Map.of("rate", "9.50")).rate()).isEqualByComparingTo("9.50");
    assertThat(change("correction", Map.of("mrp", "17")).mrp()).isEqualByComparingTo("17");
    assertThat(change("correction", Map.of("gst", "5")).gst()).isEqualTo(5);
  }

  @Test
  void badRequestsAreRefused() {
    refused(StockRules.ADJUST_REASON, null);
    refused(StockRules.ADJUST_REASON, Map.of("reason", "because"));
    refused(StockRules.ADJUST_NOTE, Map.of("reason", "count", "note", "x".repeat(241)));
    refused("Add at least one line", Map.of("reason", "count", "note", " "));
    refused("Add at least one line", Map.of("reason", "count", "lines", List.of()));
    refused(
        "A purchase can have at most 200 lines",
        Map.of("reason", "count", "lines", Collections.nCopies(201, Map.of())));
    refused("Product is required", Map.of("reason", "count", "lines", List.of("x")));
    assertThatThrownBy(() -> change("damaged", Map.of("qty", "0"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> change("correction", Map.of())).hasMessage(StockRules.NOTHING);
    Map<String, Object> row = Map.of("productId", "DR", "batchNo", "B1", "qty", "1");
    refused(StockRules.BATCH_LINE, Map.of("reason", "count", "lines", List.of(row, row)));
  }

  @Test
  void aKeyIsTrimmedAndLimited() {
    assertThat(StockRules.key(" a ", true)).isEqualTo("a");
    assertThat(StockRules.key(" ", false)).isNull();
    assertThat(StockRules.key(null, false)).isNull();
    assertThatThrownBy(() -> StockRules.key(null, true)).hasMessage(StockRules.KEY_REQUIRED);
    assertThatThrownBy(() -> StockRules.key("x".repeat(65), false)).hasMessage(StockRules.KEY_LONG);
  }

  @Test
  void aCountMovesPaidFreeAndLooseStock() {
    InventoryBatch batch = batch(4, 2);
    assertThat(batch.count(6, 0)).containsExactly(0, 0, 0, 0);
    assertThat(batch.count(1, 0)).containsExactly(-4, -1, 0, 0);
    assertThat(batch.count(3, 5)).containsExactly(2, 0, 5, 0);
    assertThat(batch.isLoosePaid()).isTrue();
    assertThat(batch.count(3, 2)).containsExactly(0, 0, -3, 0);
    assertThat(batch.count(3, 0)).containsExactly(0, 0, -2, 0);
    assertThat(batch.isLoosePaid()).isFalse();

    InventoryBatch free = batch(0, 2);
    free.sellParts(0, 4, true, 10);
    assertThat(free.count(1, 3)).containsExactly(0, 0, 0, -3);
  }

  @Test
  void buyingAgainAveragesTheRate() {
    InventoryBatch batch = batch(10, 0);
    batch.receive(line(30, 0, "12.00", 5));
    assertThat(batch.getRate()).isEqualByComparingTo("11.50");
    assertThat(batch.getGst()).isEqualTo(5);
    batch.receive(line(0, 2, "99.00", 5));
    assertThat(batch.getRate()).isEqualByComparingTo("11.50");
    assertThat(batch.getQty()).isEqualTo(42);
  }

  private static InventoryBatch batch(int qty, int free) {
    return InventoryBatch.open(UUID.randomUUID(), line(qty, free, "10.00", 12));
  }

  private static Line line(int qty, int free, String rate, int gst) {
    return new Line(
        "DR",
        "B1",
        "2027-06",
        qty,
        free,
        new BigDecimal(rate),
        new BigDecimal("18.00"),
        gst,
        BigDecimal.ZERO);
  }

  private static Change change(String reason, Map<String, Object> fields) {
    Map<String, Object> row = new HashMap<>(fields);
    row.put("productId", "DR");
    row.put("batchNo", "B1");
    return StockRules.adjustment(Map.of("reason", reason, "lines", List.of(row)), MONTH)
        .changes()
        .get(0);
  }

  private static void refused(String message, Map<String, Object> body) {
    assertThatThrownBy(() -> StockRules.adjustment(body, MONTH))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }

  @Test
  void theShelfHoldsTheRateAfterTheTradeDiscount() {
    InventoryBatch batch = InventoryBatch.open(UUID.randomUUID(), discounted(10, "100.00", "10"));
    assertThat(batch.getRate()).isEqualByComparingTo("90.00");
    batch.receive(discounted(10, "100.00", "20"));
    assertThat(batch.getRate()).isEqualByComparingTo("85.00");
  }

  private static Line discounted(int qty, String rate, String discount) {
    return new Line(
        "DR",
        "B1",
        "2027-06",
        qty,
        0,
        new BigDecimal(rate),
        new BigDecimal("150.00"),
        12,
        BigDecimal.ZERO,
        new BigDecimal(discount));
  }
}
