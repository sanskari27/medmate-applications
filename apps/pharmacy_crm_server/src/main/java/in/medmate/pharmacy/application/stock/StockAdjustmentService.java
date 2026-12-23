package in.medmate.pharmacy.application.stock;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryMovement;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.StockAdjustment;
import in.medmate.pharmacy.domain.stock.StockAdjustment.Paper;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.domain.stock.StockRules.Adjustment;
import in.medmate.pharmacy.domain.stock.StockRules.Change;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import in.medmate.pharmacy.domain.stock.StockRules.PageQuery;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryMovementRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.persistence.stock.StockAdjustmentRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opening stock, counts, losses and corrected batches. */
@Service
public class StockAdjustmentService {

  private static final Logger log = LoggerFactory.getLogger(StockAdjustmentService.class);

  private final PharmacyRepository pharmacies;
  private final InventoryProductRepository products;
  private final InventoryBatchRepository batches;
  private final InventoryMovementRepository movements;
  private final StockAdjustmentRepository adjustments;
  private final StockService stock;
  private final AppClock clock;

  public StockAdjustmentService(
      PharmacyRepository pharmacies,
      InventoryProductRepository products,
      InventoryBatchRepository batches,
      InventoryMovementRepository movements,
      StockAdjustmentRepository adjustments,
      StockService stock,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.products = products;
    this.batches = batches;
    this.movements = movements;
    this.adjustments = adjustments;
    this.stock = stock;
    this.clock = clock;
  }

  @Transactional
  public AdjustmentBody adjust(String idempotencyKey, JsonNode body) {
    Principal actor = open(StockRules.INVENTORY_ADJUST, StockRules.ADJUST_DENIED);
    UUID pharmacyId = actor.pharmacyId();
    pharmacies.lockById(pharmacyId).orElseThrow();
    String key = StockService.check(() -> StockRules.key(idempotencyKey, true));
    List<StockAdjustment> done =
        adjustments.findByPharmacyIdAndIdempotencyKeyOrderByPositionAsc(pharmacyId, key);
    if (!done.isEmpty()) {
      return body(pharmacyId, done);
    }
    Adjustment asked =
        StockService.check(() -> StockRules.adjustment(StockService.fields(body), clock.month()));
    Paper paper =
        new Paper(
            pharmacyId,
            adjustments.lastNumber(pharmacyId) + 1,
            key,
            asked.reason(),
            asked.note(),
            actor.accountId(),
            clock.instant());
    List<StockAdjustment> rows =
        StockRules.OPENING.equals(asked.reason())
            ? opening(paper, asked.opening())
            : change(paper, asked.changes());
    adjustments.saveAll(rows);
    log.info(
        "stock adjusted pharmacyId={} code={} reason={}", pharmacyId, paper.code(), paper.reason());
    return body(pharmacyId, rows);
  }

  @Transactional(readOnly = true)
  public AdjustmentPage list(String page, String size, String productId) {
    UUID pharmacyId = open(StockRules.INVENTORY_READ, StockRules.INVENTORY_DENIED).pharmacyId();
    PageQuery query = StockService.check(() -> StockRules.page(page, size));
    String product = productId == null || productId.isBlank() ? null : productId.trim();
    Page<StockAdjustment> found =
        adjustments.page(pharmacyId, product, PageRequest.of(query.page() - 1, query.size()));
    return new AdjustmentPage(
        views(pharmacyId, found.getContent()),
        query.page(),
        query.size(),
        found.getTotalElements());
  }

  private List<StockAdjustment> opening(Paper paper, List<Line> lines) {
    Map<String, InventoryBatch> held =
        held(paper.pharmacyId(), lines.stream().map(Line::productId).distinct().toList());
    for (Line line : lines) {
      if (held.containsKey(StockRules.batchKey(line.productId(), line.batchNo()))) {
        throw ApiException.conflict(StockRules.BATCH_HELD);
      }
    }
    Map<String, InventoryBatch> placed =
        stock.place(
            paper.pharmacyId(), paper.actor(), lines, StockRules.OPENING, paper.code(), paper.at());
    List<StockAdjustment> rows = new ArrayList<>();
    for (Line line : lines) {
      rows.add(
          StockAdjustment.open(paper, rows.size() + 1, null)
              .close(placed.get(StockRules.batchKey(line.productId(), line.batchNo()))));
    }
    return rows;
  }

  private List<StockAdjustment> change(Paper paper, List<Change> changes) {
    List<String> ids = changes.stream().map(Change::productId).distinct().toList();
    Map<String, InventoryBatch> held = held(paper.pharmacyId(), ids);
    Map<String, InventoryProduct> shelf = new HashMap<>();
    for (InventoryProduct product :
        products.findByPharmacyIdAndProductIdIn(paper.pharmacyId(), ids)) {
      shelf.put(product.getProductId(), product);
    }
    List<StockAdjustment> rows = new ArrayList<>();
    for (Change change : changes) {
      InventoryBatch batch = held.get(StockRules.batchKey(change.productId(), change.batchNo()));
      if (batch == null) {
        throw ApiException.notFound(StockRules.BATCH_MISSING);
      }
      InventoryProduct product = shelf.get(change.productId());
      StockAdjustment row = StockAdjustment.open(paper, rows.size() + 1, batch);
      if (StockRules.CORRECTION.equals(paper.reason())) {
        batch.correct(change.expiry(), change.rate(), change.mrp(), change.gst());
        if (batch.getQty() > 0) {
          product.capOnline(batch.getMrp());
          products.save(product);
        }
      } else {
        move(paper, change, batch, product);
      }
      batches.save(batch);
      rows.add(row.close(batch));
    }
    return rows;
  }

  private void move(Paper paper, Change change, InventoryBatch batch, InventoryProduct product) {
    boolean count = StockRules.COUNT.equals(paper.reason());
    int packs = count ? change.qty() : batch.getQty() - change.qty();
    int loose = count && change.looseQty() != null ? change.looseQty() : batch.getLooseQty();
    if (packs < 0) {
      throw ApiException.conflict(StockRules.SHORT);
    }
    Integer pack = product.getUnitsPerPack();
    if (loose > 0 && loose != batch.getLooseQty() && (pack == null || loose >= pack)) {
      throw ApiException.badRequest(StockRules.LOOSE_COUNT);
    }
    int[] moved = batch.count(packs, loose);
    movement(paper, batch, StockRules.ADJUST_IN, moved, 1);
    movement(paper, batch, StockRules.ADJUST_OUT, moved, -1);
  }

  /** Packs and loose units can move in opposite directions, so each direction has its own row. */
  private void movement(Paper paper, InventoryBatch batch, String kind, int[] moved, int sign) {
    int[] part = new int[moved.length];
    boolean any = false;
    for (int at = 0; at < moved.length; at++) {
      part[at] = Math.max(0, moved[at] * sign);
      any |= part[at] > 0;
    }
    if (any) {
      movements.save(
          InventoryMovement.create(
              paper.pharmacyId(),
              batch.getProductId(),
              batch.getBatchNo(),
              kind,
              part[0],
              part[1],
              batch.getRate(),
              paper.code(),
              paper.actor(),
              paper.at(),
              part[2],
              part[3]));
    }
  }

  private Map<String, InventoryBatch> held(UUID pharmacyId, List<String> productIds) {
    Map<String, InventoryBatch> held = new HashMap<>();
    for (InventoryBatch batch : batches.findByPharmacyIdAndProductIdIn(pharmacyId, productIds)) {
      held.put(StockRules.batchKey(batch.getProductId(), batch.getBatchNo()), batch);
    }
    return held;
  }

  private AdjustmentBody body(UUID pharmacyId, List<StockAdjustment> rows) {
    return new AdjustmentBody(new AdjustmentPaper(rows.get(0).getCode(), views(pharmacyId, rows)));
  }

  private List<AdjustmentView> views(UUID pharmacyId, List<StockAdjustment> rows) {
    Map<String, String> names = new HashMap<>();
    if (!rows.isEmpty()) {
      List<String> ids = rows.stream().map(StockAdjustment::getProductId).distinct().toList();
      for (InventoryProduct product : products.findByPharmacyIdAndProductIdIn(pharmacyId, ids)) {
        names.put(product.getProductId(), product.getName());
      }
    }
    List<AdjustmentView> views = new ArrayList<>();
    for (StockAdjustment row : rows) {
      views.add(
          new AdjustmentView(
              row.getCode(),
              row.getReason(),
              row.getNote(),
              row.getProductId(),
              names.getOrDefault(row.getProductId(), row.getProductId()),
              row.getBatchNo(),
              row.getQtyBefore(),
              row.getQtyAfter(),
              row.getLooseBefore(),
              row.getLooseAfter(),
              row.getExpiryBefore(),
              row.getExpiryAfter(),
              money(row.getRateBefore()),
              money(row.getRateAfter()),
              money(row.getMrpBefore()),
              money(row.getMrpAfter()),
              row.getGstBefore(),
              row.getGstAfter(),
              row.getActorAccountId(),
              row.getRecordedAt()));
    }
    return views;
  }

  private static String money(BigDecimal amount) {
    return amount == null ? null : StockRules.money(amount);
  }

  private static Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  public record AdjustmentView(
      String code,
      String reason,
      String note,
      String productId,
      String name,
      String batchNo,
      int qtyBefore,
      int qtyAfter,
      int looseBefore,
      int looseAfter,
      String expiryBefore,
      String expiryAfter,
      String rateBefore,
      String rateAfter,
      String mrpBefore,
      String mrpAfter,
      Integer gstBefore,
      int gstAfter,
      UUID actorAccountId,
      Instant at) {}

  public record AdjustmentPaper(String code, List<AdjustmentView> lines) {}

  public record AdjustmentBody(AdjustmentPaper adjustment) {}

  public record AdjustmentPage(List<AdjustmentView> adjustments, int page, int size, long total) {}
}
