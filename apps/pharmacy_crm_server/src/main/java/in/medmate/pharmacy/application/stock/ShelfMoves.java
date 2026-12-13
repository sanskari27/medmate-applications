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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ShelfMoves {

  static final String BATCH_MISSING = "Batch was not found";
  static final String SHORT = "Not enough stock";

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

  public List<ShelfBatch> list(UUID pharmacyId) {
    Map<String, InventoryProduct> byProduct = new HashMap<>();
    for (InventoryProduct product : products.findByPharmacyId(pharmacyId)) {
      byProduct.put(product.getProductId(), product);
    }
    List<ShelfBatch> rows = new ArrayList<>();
    for (InventoryBatch batch : batches.findByPharmacyId(pharmacyId)) {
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
              product.getOnlinePrice()));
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
    InventoryBatch batch =
        batches
            .findByPharmacyIdAndProductIdAndBatchNo(pharmacyId, productId, batchNo)
            .orElseThrow(() -> ApiException.notFound(BATCH_MISSING));
    String kind;
    if (restoring) {
      if (paid < 0 || free < 0 || paid + free != units) {
        throw new IllegalStateException("negative stock");
      }
      batch.restore(paid, free);
      kind = StockRules.SALE_RETURN_KIND;
    } else {
      if (batch.getQty() < units) {
        throw ApiException.conflict(SHORT);
      }
      int[] split = batch.sell(units);
      paid = split[0];
      free = split[1];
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
            recordedAt));
    return new Moved(batch.getRate(), paid, free);
  }

  public record Moved(BigDecimal rate, int paid, int free) {}
}
