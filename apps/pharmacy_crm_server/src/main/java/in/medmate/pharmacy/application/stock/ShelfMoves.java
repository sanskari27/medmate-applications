package in.medmate.pharmacy.application.stock;

import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryMovement;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryMovementRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ShelfMoves {

  static final String BATCH_MISSING = "Batch was not found";
  static final String SHORT = "Not enough stock";
  static final String OPEN_STRIP = "Return the open strip before returning the other tablets";

  private final InventoryProductRepository products;
  private final InventoryBatchRepository batches;
  private final InventoryMovementRepository movements;

  public ShelfMoves(
      InventoryProductRepository products,
      InventoryBatchRepository batches,
      InventoryMovementRepository movements) {
    this.products = products;
    this.batches = batches;
    this.movements = movements;
  }

  public List<ShelfBatch> list(UUID pharmacyId, Collection<String> productIds) {
    Map<String, InventoryProduct> byProduct = new HashMap<>();
    for (InventoryProduct product :
        products.findByPharmacyIdAndProductIdIn(pharmacyId, productIds)) {
      byProduct.put(product.getProductId(), product);
    }
    List<ShelfBatch> rows = new ArrayList<>();
    for (InventoryBatch batch : batches.findByPharmacyIdAndProductIdIn(pharmacyId, productIds)) {
      InventoryProduct product = byProduct.get(batch.getProductId());
      if (product == null) {
        continue;
      }
      rows.add(
          new ShelfBatch(
              product.getProductId(),
              product.getName(),
              product.getComposition(),
              product.isPrescriptionRequired(),
              batch.getBatchNo(),
              batch.getExpiry(),
              batch.getQty(),
              batch.getRate(),
              batch.getMrp(),
              batch.getGst(),
              product.getOnlinePrice(),
              product.isSellLoose(),
              batch.getLooseQty(),
              product.getUnitsPerPack()));
    }
    return rows;
  }

  public String hsn(UUID pharmacyId, String productId) {
    return products
        .findByPharmacyIdAndProductId(pharmacyId, productId)
        .map(InventoryProduct::getHsn)
        .orElse(null);
  }

  public Moved move(
      UUID pharmacyId,
      String productId,
      String batchNo,
      int units,
      boolean restoring,
      int paid,
      int free,
      String documentCode,
      UUID actorId,
      Instant recordedAt) {
    return move(
        pharmacyId,
        productId,
        batchNo,
        units,
        0,
        restoring,
        paid,
        free,
        0,
        0,
        documentCode,
        actorId,
        recordedAt);
  }

  public Moved move(
      UUID pharmacyId,
      String productId,
      String batchNo,
      int units,
      int tablets,
      boolean restoring,
      int paid,
      int free,
      int loosePaid,
      int looseFree,
      String documentCode,
      UUID actorId,
      Instant recordedAt) {
    InventoryBatch batch =
        batches
            .findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, productId, batchNo)
            .orElseThrow(() -> ApiException.notFound(BATCH_MISSING));
    InventoryProduct product =
        products
            .findByPharmacyIdAndProductId(pharmacyId, productId)
            .orElseThrow(() -> ApiException.notFound(BATCH_MISSING));
    String kind;
    if (restoring) {
      if (units > 0) {
        if (paid < 0 || free < 0 || paid + free != units) {
          throw new IllegalStateException("negative stock");
        }
        batch.restore(paid, free);
      }
      if (loosePaid + looseFree > 0) {
        try {
          batch.restoreLoose(
              loosePaid, looseFree, product.isSellLoose(), product.getUnitsPerPack());
        } catch (IllegalStateException ex) {
          if ("open strip".equals(ex.getMessage())) {
            throw ApiException.conflict(OPEN_STRIP);
          }
          throw ApiException.conflict(SHORT);
        }
      } else if (units < 1) {
        throw new IllegalStateException("negative stock");
      }
      kind = StockRules.SALE_RETURN_KIND;
    } else {
      int[] split;
      try {
        split = batch.sellParts(units, tablets, product.isSellLoose(), product.getUnitsPerPack());
      } catch (IllegalStateException ex) {
        throw ApiException.conflict(SHORT);
      }
      paid = split[0];
      free = split[1];
      loosePaid = split[2];
      looseFree = split[3];
      kind = StockRules.SALE_KIND;
    }
    batches.saveAndFlush(batch);
    movements.save(
        InventoryMovement.create(
            pharmacyId,
            productId,
            batchNo,
            kind,
            paid,
            free,
            batch.getRate(),
            documentCode,
            actorId,
            recordedAt,
            loosePaid,
            looseFree));
    return new Moved(batch.getRate(), paid, free, loosePaid, looseFree);
  }

  public record Moved(BigDecimal rate, int paid, int free, int loosePaid, int looseFree) {
    public Moved(BigDecimal rate, int paid, int free) {
      this(rate, paid, free, 0, 0);
    }
  }
}
