package in.medmate.pharmacy.application.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.stock.ShelfMoves.Moved;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryMovement;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryMovementRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ShelfMovesTest {

  private static final List<String> ASKED = List.of("med-a", "other");

  private final InventoryProductRepository products = mock(InventoryProductRepository.class);
  private final InventoryBatchRepository batches = mock(InventoryBatchRepository.class);
  private final InventoryMovementRepository movements = mock(InventoryMovementRepository.class);
  private final ShelfMoves moves = new ShelfMoves(products, batches, movements);
  private final UUID pharmacyId = UUID.randomUUID();
  private final Instant now = Instant.parse("2026-12-13T04:30:00Z");
  private final InventoryProduct shelfProduct = looseProduct();

  @Test
  void listSkipsABatchWhoseProductIsGone() {
    when(products.findByPharmacyIdAndProductIdIn(pharmacyId, ASKED)).thenReturn(List.of());
    when(batches.findByPharmacyIdAndProductIdIn(pharmacyId, ASKED)).thenReturn(List.of());
    assertThat(moves.list(pharmacyId, ASKED)).isEmpty();

    InventoryProduct product =
        InventoryProduct.create(
            pharmacyId,
            "med-a",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            false,
            20);
    product.online(new BigDecimal("30.00"), new BigDecimal("28.00"));
    InventoryBatch batch = batch(5, 0);
    InventoryBatch orphan =
        InventoryBatch.open(
            pharmacyId,
            new Line(
                "other",
                "B9",
                "2027-06",
                1,
                0,
                new BigDecimal("1.00"),
                new BigDecimal("2.00"),
                5,
                new BigDecimal("1.00")));
    when(products.findByPharmacyIdAndProductIdIn(pharmacyId, ASKED)).thenReturn(List.of(product));
    when(batches.findByPharmacyIdAndProductIdIn(pharmacyId, ASKED))
        .thenReturn(List.of(orphan, batch));
    List<ShelfBatch> rows = moves.list(pharmacyId, ASKED);
    assertThat(rows).hasSize(1);
    ShelfBatch row = rows.get(0);
    assertThat(row.productId()).isEqualTo("med-a");
    assertThat(row.name()).isEqualTo("Para");
    assertThat(row.composition()).isEqualTo("Paracetamol");
    assertThat(row.prescriptionRequired()).isFalse();
    assertThat(row.batchNo()).isEqualTo("B1");
    assertThat(row.expiry()).isEqualTo("2027-06");
    assertThat(row.qty()).isEqualTo(5);
    assertThat(row.rate()).isEqualByComparingTo("10.00");
    assertThat(row.mrp()).isEqualByComparingTo("30.00");
    assertThat(row.gst()).isEqualTo(12);
    assertThat(row.onlinePrice()).isEqualByComparingTo("28.00");
  }

  @Test
  void saleWritesAMovementAndReturnRestoresQuantity() {
    InventoryBatch batch = batch(5, 1);
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.of(batch));
    when(products.findByPharmacyIdAndProductId(pharmacyId, "med-a"))
        .thenReturn(Optional.of(shelfProduct));
    UUID actorId = UUID.randomUUID();
    ShelfMoves.Moved sold =
        moves.move(pharmacyId, "med-a", "B1", 2, false, 0, 0, "INV-0001", actorId, now);
    assertThat(sold.rate()).isEqualByComparingTo("10.00");
    assertThat(sold.paid()).isEqualTo(2);
    assertThat(sold.free()).isZero();
    assertThat(batch.getQty()).isEqualTo(4);
    ArgumentCaptor<InventoryMovement> saved = ArgumentCaptor.forClass(InventoryMovement.class);
    verify(movements).save(saved.capture());
    assertThat(saved.getValue().getKind()).isEqualTo(StockRules.SALE_KIND);
    assertThat(saved.getValue().getQty()).isEqualTo(2);
    assertThat(saved.getValue().getFreeQty()).isZero();
    assertThat(saved.getValue().getRate()).isEqualByComparingTo("10.00");
    assertThat(saved.getValue().getDocumentCode()).isEqualTo("INV-0001");
    verify(batches).saveAndFlush(batch);

    assertThatThrownBy(
            () -> moves.move(pharmacyId, "med-a", "B1", 1, true, -1, 2, "RET-000", actorId, now))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> moves.move(pharmacyId, "med-a", "B1", 1, true, 1, -1, "RET-000", actorId, now))
        .isInstanceOf(IllegalStateException.class);
    moves.move(pharmacyId, "med-a", "B1", 1, true, 0, 1, "RET-001", actorId, now);
    assertThat(batch.getQty()).isEqualTo(5);
    verify(movements, org.mockito.Mockito.times(2)).save(saved.capture());
    assertThat(saved.getValue().getKind()).isEqualTo(StockRules.SALE_RETURN_KIND);
    assertThat(saved.getValue().getQty()).isEqualTo(0);
    assertThat(saved.getValue().getFreeQty()).isEqualTo(1);
    assertThat(batch.getPaidQty()).isEqualTo(3);
    assertThatThrownBy(() -> batch.restore(0, 0)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.restore(-1, 1)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.restore(1, -1)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> moves.move(pharmacyId, "med-a", "B1", 2, true, 0, 1, "RET-002", actorId, now))
        .isInstanceOf(IllegalStateException.class);
    assertThat(saved.getValue().getDocumentCode()).isEqualTo("RET-001");
  }

  @Test
  void missingAndShortStockDoNotWrite() {
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId, "med-a", "B1", 1, false, 0, 0, "INV-0001", UUID.randomUUID(), now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.BATCH_MISSING);
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.of(batch(1, 0)));
    when(products.findByPharmacyIdAndProductId(pharmacyId, "med-a")).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId, "med-a", "B1", 1, false, 0, 0, "INV-0001", UUID.randomUUID(), now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.BATCH_MISSING);
    InventoryBatch batch = batch(1, 0);
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.of(batch));
    when(products.findByPharmacyIdAndProductId(pharmacyId, "med-a"))
        .thenReturn(Optional.of(shelfProduct));
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId, "med-a", "B1", 2, false, 0, 0, "INV-0001", UUID.randomUUID(), now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.SHORT);
    assertThat(batch.getQty()).isEqualTo(1);
    verify(batches, never()).saveAndFlush(any());
    verify(movements, never()).save(any());
  }

  @Test
  void aTabletSaleOpensAStripAndTheOtherKindCannotComeBack() {
    InventoryBatch batch =
        InventoryBatch.open(
            pharmacyId,
            new Line(
                "med-a",
                "B1",
                "2027-06",
                2,
                0,
                new BigDecimal("10.00"),
                new BigDecimal("30.00"),
                12,
                new BigDecimal("20.00"),
                true,
                10,
                BigDecimal.ZERO));
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.of(batch));
    when(products.findByPharmacyIdAndProductId(pharmacyId, "med-a"))
        .thenReturn(Optional.of(shelfProduct));
    Moved sold =
        moves.move(
            pharmacyId, "med-a", "B1", 0, 3, false, 0, 0, 0, 0, "INV-0001", UUID.randomUUID(), now);
    assertThat(sold.loosePaid()).isEqualTo(3);
    assertThat(batch.getLooseQty()).isEqualTo(7);
    ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
    verify(movements).save(movement.capture());
    assertThat(movement.getValue().getLoosePaidQty()).isEqualTo(3);
    assertThat(movement.getValue().getLooseFreeQty()).isZero();
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId,
                    "med-a",
                    "B1",
                    0,
                    1,
                    true,
                    0,
                    0,
                    0,
                    1,
                    "RET-001",
                    UUID.randomUUID(),
                    now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.OPEN_STRIP);
    moves.move(
        pharmacyId, "med-a", "B1", 0, 3, true, 0, 0, 3, 0, "RET-001", UUID.randomUUID(), now);
    assertThat(batch.getLooseQty()).isZero();
    assertThat(batch.getQty()).isEqualTo(2);
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId,
                    "med-a",
                    "B1",
                    0,
                    11,
                    false,
                    0,
                    0,
                    0,
                    0,
                    "INV-0002",
                    UUID.randomUUID(),
                    now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.SHORT);
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId,
                    "med-a",
                    "B1",
                    0,
                    0,
                    true,
                    0,
                    0,
                    0,
                    0,
                    "RET-002",
                    UUID.randomUUID(),
                    now))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId,
                    "med-a",
                    "B1",
                    1,
                    0,
                    true,
                    2,
                    0,
                    0,
                    0,
                    "RET-003",
                    UUID.randomUUID(),
                    now))
        .isInstanceOf(IllegalStateException.class);
    InventoryProduct closed =
        InventoryProduct.create(
            pharmacyId,
            "med-a",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            false,
            20);
    when(batches.findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, "med-a", "B1"))
        .thenReturn(Optional.of(batch(1, 0)));
    when(products.findByPharmacyIdAndProductId(pharmacyId, "med-a"))
        .thenReturn(Optional.of(closed));
    assertThatThrownBy(
            () ->
                moves.move(
                    pharmacyId,
                    "med-a",
                    "B1",
                    0,
                    1,
                    true,
                    0,
                    0,
                    1,
                    0,
                    "RET-004",
                    UUID.randomUUID(),
                    now))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShelfMoves.SHORT);
  }

  private InventoryProduct looseProduct() {
    InventoryProduct product =
        InventoryProduct.create(
            pharmacyId,
            "med-a",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            false,
            20);
    product.catalog("Strip", new BigDecimal("10"), "count", true, true, false);
    return product;
  }

  private static InventoryBatch batch(int paid, int free) {
    return InventoryBatch.open(
        UUID.randomUUID(),
        new Line(
            "med-a",
            "B1",
            "2027-06",
            paid,
            free,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            new BigDecimal("10.00").multiply(BigDecimal.valueOf(paid))));
  }
}
