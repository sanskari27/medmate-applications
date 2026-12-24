package in.medmate.pharmacy.domain.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.stock.StockRules.Asked;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import in.medmate.pharmacy.domain.stock.StockRules.PurchaseDraft;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockModelTest {

  @Test
  void rowsKeepThePostedQuantitiesAndRefuseANegativeTake() {
    UUID pharmacyId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();
    Instant now = Instant.parse("2026-11-13T20:30:00Z");
    PurchaseDraft draft =
        StockRules.purchase(
            Map.of(
                "distributorId",
                "DST-001",
                "invoiceNo",
                "INV-1",
                "invoiceDate",
                "2026-11-14",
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
                        new BigDecimal("2"),
                        "freeQty",
                        new BigDecimal("1"),
                        "rate",
                        "10.50",
                        "mrp",
                        "18",
                        "gst",
                        new BigDecimal("0")))),
            LocalDate.of(2026, 11, 14));
    Purchase purchase = Purchase.create(pharmacyId, 1, draft, actorId, now);
    PurchaseLine line = PurchaseLine.create(pharmacyId, purchase.getId(), 1, draft.lines().get(0));
    PurchaseReturn sent =
        PurchaseReturn.create(pharmacyId, 1, purchase, draft.bill(), actorId, now, "Damaged");
    PurchaseReturnLine sentLine =
        PurchaseReturnLine.create(pharmacyId, sent.getId(), new Asked(1, 1, 0));
    InventoryProduct product =
        InventoryProduct.create(
            pharmacyId,
            "DR",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            true,
            20);
    product.refresh("Para Plus", "GSK", "Paracetamol", "Tablet", "Strip", "Medicine", false);
    product.reorder(5);
    product.hsn("3004");
    product.online(new BigDecimal("18.00"), new BigDecimal("16.00"));
    product.locate("A1", null);
    product.catalog("Strip", new BigDecimal("10"), "count", true, true, false);
    assertThat(product.isSellLoose()).isTrue();
    assertThat(product.getUnitsPerPack()).isEqualTo(10);
    product.sellLoose(false);
    assertThat(product.isSellLoose()).isFalse();
    product.sellLoose(true);
    assertThat(product.isOnlineSellable()).isTrue();
    product.onlineSellable(false);
    assertThat(product.isOnlineSellable()).isFalse();
    product.catalog("Strip", new BigDecimal("8"), "count", true, false, true);
    assertThat(product.getUnitsPerPack()).isEqualTo(10);
    product.catalog("Strip", new BigDecimal("8"), "count", true, false, false);
    assertThat(product.getUnitsPerPack()).isEqualTo(8);
    assertThat(product.isSellLoose()).isTrue();
    product.catalog("Strip", new BigDecimal("8"), "count", false, false, false);
    assertThat(product.isLooselySellable()).isFalse();
    assertThat(product.isSellLoose()).isFalse();
    product.catalog("Strip", new BigDecimal("8"), "count", true, false, false);
    product.sellLoose(true);
    product.catalog("Strip", new BigDecimal("1"), "count", true, false, false);
    assertThat(product.getUnitsPerPack()).isNull();
    assertThat(product.isSellLoose()).isFalse();
    InventoryProduct sealed =
        InventoryProduct.create(
            pharmacyId,
            "DR2",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            true,
            20);
    sealed.catalog("Strip", new BigDecimal("10"), "count", false, true, false);
    assertThatThrownBy(() -> sealed.sellLoose(true)).isInstanceOf(StockRules.Invalid.class);
    InventoryProduct unpacked =
        InventoryProduct.create(
            pharmacyId,
            "DR3",
            "Para",
            "GSK",
            "Paracetamol",
            "Tablet",
            "Strip",
            "Medicine",
            true,
            20);
    unpacked.catalog("Strip", new BigDecimal("1"), "count", true, true, false);
    assertThatThrownBy(() -> unpacked.sellLoose(true)).isInstanceOf(StockRules.Invalid.class);
    InventoryBatch batch = InventoryBatch.open(pharmacyId, draft.lines().get(0));
    batch.add(1, 0);
    InventoryMovement movement =
        InventoryMovement.create(
            pharmacyId,
            "DR",
            "B1",
            StockRules.PURCHASE_KIND,
            2,
            1,
            line.getRate(),
            purchase.getCode(),
            actorId,
            now);
    assertThat(movement.getActorAccountId()).isEqualTo(actorId);
    Rack rack = Rack.create(pharmacyId, "A1");

    assertThat(purchase.getPharmacyId()).isEqualTo(pharmacyId);
    assertThat(purchase.getCode()).isEqualTo("PUR-001");
    assertThat(purchase.getDistributorCode()).isEqualTo("DST-001");
    assertThat(purchase.getInvoiceNo()).isEqualTo("INV-1");
    assertThat(purchase.getInvoiceDate()).isEqualTo(LocalDate.of(2026, 11, 14));
    assertThat(purchase.getTaxable()).isEqualByComparingTo("21.00");
    assertThat(purchase.getGst()).isEqualByComparingTo("0.00");
    assertThat(purchase.getTotal()).isEqualByComparingTo("21.00");
    assertThat(purchase.getLedgerAmount()).isEqualTo(21);
    assertThat(purchase.getRecordedAt()).isEqualTo(now);
    assertThat(line.getPurchaseId()).isEqualTo(purchase.getId());
    assertThat(line.getPosition()).isEqualTo(1);
    assertThat(line.getProductId()).isEqualTo("DR");
    assertThat(line.getBatchNo()).isEqualTo("B1");
    assertThat(line.getExpiry()).isEqualTo("2027-06");
    assertThat(line.getQty()).isEqualTo(2);
    assertThat(line.getFreeQty()).isEqualTo(1);
    assertThat(line.getRate()).isEqualByComparingTo("10.50");
    assertThat(line.getMrp()).isEqualByComparingTo("18.00");
    assertThat(line.getGst()).isZero();
    assertThat(line.getAmount()).isEqualByComparingTo("21.00");
    assertThat(sent.getPharmacyId()).isEqualTo(pharmacyId);
    assertThat(sent.getCode()).isEqualTo("RET-001");
    assertThat(sent.getPurchaseId()).isEqualTo(purchase.getId());
    assertThat(sent.getPurchaseCode()).isEqualTo("PUR-001");
    assertThat(sent.getDistributorCode()).isEqualTo("DST-001");
    assertThat(sent.getInvoiceNo()).isEqualTo("INV-1");
    assertThat(sent.getInvoiceDate()).isEqualTo(purchase.getInvoiceDate());
    assertThat(sent.getLedgerAmount()).isEqualTo(21);
    assertThat(sent.getRecordedAt()).isEqualTo(now);
    assertThat(sentLine.getReturnId()).isEqualTo(sent.getId());
    assertThat(sentLine.getPosition()).isEqualTo(1);
    assertThat(sentLine.getQty()).isEqualTo(1);
    assertThat(sentLine.getFreeQty()).isZero();
    assertThat(product.getProductId()).isEqualTo("DR");
    assertThat(product.getName()).isEqualTo("Para Plus");
    assertThat(product.getMarketer()).isEqualTo("GSK");
    assertThat(product.getComposition()).isEqualTo("Paracetamol");
    assertThat(product.getForm()).isEqualTo("Tablet");
    assertThat(product.getPack()).isEqualTo("Strip");
    assertThat(product.getType()).isEqualTo("Medicine");
    assertThat(product.getReorderLevel()).isEqualTo(5);
    assertThat(product.getRack()).isEqualTo("A1");
    assertThat(product.getRackAlt()).isNull();
    assertThat(product.isPrescriptionRequired()).isFalse();
    assertThat(product.getHsn()).isEqualTo("3004");
    assertThat(product.getOnlineMrp()).isEqualByComparingTo("18.00");
    assertThat(product.getOnlinePrice()).isEqualByComparingTo("16.00");
    assertThat(batch.getQty()).isEqualTo(4);
    assertThat(batch.getPaidQty()).isEqualTo(3);
    batch.take(1, 1);
    assertThat(batch.getQty()).isEqualTo(2);
    assertThat(batch.getPaidQty()).isEqualTo(2);
    assertThatThrownBy(() -> batch.take(3, 0)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.take(0, 1)).isInstanceOf(IllegalStateException.class);
    assertThat(movement.getKind()).isEqualTo(StockRules.PURCHASE_KIND);
    assertThat(movement.getQty()).isEqualTo(2);
    assertThat(movement.getFreeQty()).isEqualTo(1);
    assertThat(movement.getRate()).isEqualByComparingTo("10.50");
    assertThat(movement.getDocumentCode()).isEqualTo("PUR-001");
    assertThat(rack.getCode()).isEqualTo("A1");
    assertThat(sent.getTaxable()).isEqualByComparingTo(purchase.getTaxable());
    assertThat(sent.getGst()).isEqualByComparingTo(purchase.getGst());
    assertThat(sent.getTotal()).isEqualByComparingTo(purchase.getTotal());
  }

  @Test
  void saleTakesPaidBeforeFreeAndReturnRestoresQuantity() {
    InventoryBatch batch =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B1",
                "2027-06",
                2,
                1,
                new BigDecimal("10.00"),
                new BigDecimal("18.00"),
                0,
                new BigDecimal("20.00")));
    assertThat(batch.getQty()).isEqualTo(3);
    assertThat(batch.getPaidQty()).isEqualTo(2);
    assertThat(batch.sell(1)).containsExactly(1, 0);
    assertThat(batch.getQty()).isEqualTo(2);
    assertThat(batch.getPaidQty()).isEqualTo(1);
    assertThat(batch.sell(2)).containsExactly(1, 1);
    assertThat(batch.getQty()).isZero();
    assertThat(batch.getPaidQty()).isZero();
    assertThatThrownBy(() -> batch.sell(1)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.sell(0)).isInstanceOf(IllegalStateException.class);
    batch.restore(2, 0);
    assertThat(batch.getQty()).isEqualTo(2);
    assertThat(batch.getPaidQty()).isEqualTo(2);
    assertThatThrownBy(() -> batch.restore(0, 0)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aFreeOnlySaleComesBackAsFree() {
    InventoryBatch batch =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B1",
                "2027-06",
                0,
                4,
                new BigDecimal("0.00"),
                new BigDecimal("18.00"),
                0,
                new BigDecimal("0.00")));
    assertThat(batch.getPaidQty()).isZero();
    assertThat(batch.getQty()).isEqualTo(4);
    assertThat(batch.sell(3)).containsExactly(0, 3);
    assertThat(batch.getPaidQty()).isZero();
    batch.restore(0, 3);
    assertThat(batch.getPaidQty()).isZero();
    assertThat(batch.getQty()).isEqualTo(4);
  }

  @Test
  void looseSaleOpensOneStripAndReturnSealsItAgain() {
    InventoryBatch batch =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B1",
                "2027-06",
                2,
                0,
                new BigDecimal("10.00"),
                new BigDecimal("20.00"),
                12,
                new BigDecimal("20.00"),
                true,
                10,
                BigDecimal.ZERO));
    assertThat(batch.sellParts(1, 3, true, 10)).containsExactly(1, 0, 3, 0);
    assertThat(batch.getQty()).isZero();
    assertThat(batch.getPaidQty()).isZero();
    assertThat(batch.getLooseQty()).isEqualTo(7);
    assertThat(batch.isLoosePaid()).isTrue();
    assertThat(batch.sellParts(0, 2, true, 10)).containsExactly(0, 0, 2, 0);
    assertThat(batch.getLooseQty()).isEqualTo(5);
    assertThatThrownBy(() -> batch.restoreLoose(0, 1, true, 10))
        .isInstanceOf(IllegalStateException.class);
    batch.restoreLoose(1, 0, true, 10);
    assertThat(batch.getLooseQty()).isEqualTo(6);
    assertThat(batch.getQty()).isZero();
    batch.restoreLoose(4, 0, true, 10);
    assertThat(batch.getLooseQty()).isZero();
    assertThat(batch.getQty()).isEqualTo(1);
    assertThat(batch.getPaidQty()).isEqualTo(1);
    assertThatThrownBy(() -> batch.sellParts(0, 10, true, 10))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void looseTabletsComeOffAFreeStripAndAFullReturnSealsIt() {
    InventoryBatch batch =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B1",
                "2027-06",
                0,
                2,
                new BigDecimal("0.00"),
                new BigDecimal("20.00"),
                0,
                new BigDecimal("0.00"),
                true,
                10,
                BigDecimal.ZERO));
    assertThat(batch.sellParts(0, 3, true, 10)).containsExactly(0, 0, 0, 3);
    assertThat(batch.getLooseQty()).isEqualTo(7);
    assertThat(batch.isLoosePaid()).isFalse();
    assertThat(batch.sellParts(0, 7, true, 10)).containsExactly(0, 0, 0, 7);
    assertThat(batch.getLooseQty()).isZero();
    assertThat(batch.isLoosePaid()).isFalse();
    batch.restoreLoose(0, 4, true, 10);
    assertThat(batch.getLooseQty()).isEqualTo(4);
    assertThat(batch.getQty()).isEqualTo(1);
    batch.restoreLoose(0, 6, true, 10);
    assertThat(batch.getQty()).isEqualTo(2);
    assertThat(batch.getLooseQty()).isZero();
    assertThatThrownBy(() -> batch.sellParts(0, 0, true, 10))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.sellParts(-1, 1, true, 10))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.restoreLoose(-1, 0, true, 10))
        .isInstanceOf(IllegalStateException.class);
    batch.restoreLoose(0, 0, true, 10);
    InventoryBatch sealed =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B2",
                "2027-06",
                1,
                0,
                new BigDecimal("10.00"),
                new BigDecimal("20.00"),
                12,
                new BigDecimal("10.00")));
    assertThatThrownBy(() -> sealed.sellParts(0, 1, false, null))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> sealed.restoreLoose(1, 0, false, null))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> batch.sellParts(3, 0, true, 10))
        .isInstanceOf(IllegalStateException.class);
    InventoryBatch one =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B3",
                "2027-06",
                1,
                0,
                new BigDecimal("10.00"),
                new BigDecimal("20.00"),
                12,
                new BigDecimal("10.00"),
                true,
                10,
                BigDecimal.ZERO));
    assertThatThrownBy(() -> one.sellParts(1, 1, true, 10))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> one.sellParts(0, -1, true, 10))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> one.restoreLoose(0, -1, true, 10))
        .isInstanceOf(IllegalStateException.class);
    InventoryBatch bare =
        InventoryBatch.open(
            UUID.randomUUID(),
            new Line(
                "DR",
                "B4",
                "2027-06",
                1,
                0,
                new BigDecimal("10.00"),
                new BigDecimal("20.00"),
                12,
                new BigDecimal("10.00"),
                true,
                null,
                BigDecimal.ZERO));
    assertThatThrownBy(() -> bare.sellParts(0, 1, true, null))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> bare.restoreLoose(1, 0, true, null))
        .isInstanceOf(IllegalStateException.class);
  }
}
