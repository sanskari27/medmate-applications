package in.medmate.pharmacy.application.stock;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.application.distributors.DistributorLedger;
import in.medmate.pharmacy.application.distributors.DistributorLedger.LedgerEntry;
import in.medmate.pharmacy.application.stock.StockSnapshots.Snapshot;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.stock.BatchFact;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryMovement;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.Purchase;
import in.medmate.pharmacy.domain.stock.PurchaseLine;
import in.medmate.pharmacy.domain.stock.PurchaseReturn;
import in.medmate.pharmacy.domain.stock.PurchaseReturnLine;
import in.medmate.pharmacy.domain.stock.Rack;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.domain.stock.StockRules.Asked;
import in.medmate.pharmacy.domain.stock.StockRules.Bill;
import in.medmate.pharmacy.domain.stock.StockRules.Dates;
import in.medmate.pharmacy.domain.stock.StockRules.Line;
import in.medmate.pharmacy.domain.stock.StockRules.OnHand;
import in.medmate.pharmacy.domain.stock.StockRules.PageQuery;
import in.medmate.pharmacy.domain.stock.StockRules.PurchaseDraft;
import in.medmate.pharmacy.domain.stock.StockRules.ReturnPlan;
import in.medmate.pharmacy.domain.stock.StockRules.Shelf;
import in.medmate.pharmacy.domain.stock.StockRules.Slot;
import in.medmate.pharmacy.domain.stock.StockRules.Source;
import in.medmate.pharmacy.domain.stock.StockRules.Summary;
import in.medmate.pharmacy.persistence.distributors.DistributorRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorTransactionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryMovementRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnRepository;
import in.medmate.pharmacy.persistence.stock.RackRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockService {

  private static final Logger log = LoggerFactory.getLogger(StockService.class);
  private static final List<String> INVENTORY_KEYS =
      List.of(StockRules.INVENTORY_READ, StockRules.BILLING_READ, StockRules.OFFERS_READ);

  private final PurchaseRepository purchases;
  private final PurchaseLineRepository purchaseLines;
  private final PurchaseReturnRepository returns;
  private final PurchaseReturnLineRepository returnLines;
  private final InventoryProductRepository products;
  private final InventoryBatchRepository batches;
  private final InventoryMovementRepository movements;
  private final RackRepository racks;
  private final DistributorRepository distributors;
  private final DistributorTransactionRepository transactions;
  private final PharmacyRepository pharmacies;
  private final DistributorLedger ledger;
  private final CatalogSearchService catalogSearch;
  private final CatalogProductService catalogProducts;
  private final AppClock clock;

  public StockService(
      PurchaseRepository purchases,
      PurchaseLineRepository purchaseLines,
      PurchaseReturnRepository returns,
      PurchaseReturnLineRepository returnLines,
      InventoryProductRepository products,
      InventoryBatchRepository batches,
      InventoryMovementRepository movements,
      RackRepository racks,
      DistributorRepository distributors,
      DistributorTransactionRepository transactions,
      PharmacyRepository pharmacies,
      DistributorLedger ledger,
      CatalogSearchService catalogSearch,
      CatalogProductService catalogProducts,
      AppClock clock) {
    this.purchases = purchases;
    this.purchaseLines = purchaseLines;
    this.returns = returns;
    this.returnLines = returnLines;
    this.products = products;
    this.batches = batches;
    this.movements = movements;
    this.racks = racks;
    this.distributors = distributors;
    this.transactions = transactions;
    this.pharmacies = pharmacies;
    this.ledger = ledger;
    this.catalogSearch = catalogSearch;
    this.catalogProducts = catalogProducts;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PurchasePage listPurchases(
      String page,
      String size,
      String q,
      String from,
      String to,
      String productId,
      String distributorId) {
    UUID pharmacyId = open(StockRules.PURCHASE_READ, StockRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    PageQuery query = check(() -> StockRules.page(page, size));
    Dates dates = check(() -> StockRules.dates(from, to));
    Set<UUID> allowed = allowedPurchases(pharmacyId, productId);
    String distributor = blank(distributorId);
    List<Distributor> supplierRows = distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId);
    Map<String, String> names = names(supplierRows);
    List<Purchase> bought = purchases.findByPharmacyId(pharmacyId);
    List<PurchaseReturn> sent = returns.findByPharmacyId(pharmacyId);
    PaperBound bound = paperBound(dates, allowed, distributor, q);
    long offset = (long) (query.page() - 1) * query.size();
    List<Paper> visible = readPurchasePapers(pharmacyId, bound, query.size(), offset);
    long matched = countPurchasePapers(pharmacyId, bound);
    List<Purchase> pagePurchases = new ArrayList<>();
    List<PurchaseReturn> pageReturns = new ArrayList<>();
    for (Paper paper : visible) {
      if (paper.purchase() != null) {
        pagePurchases.add(paper.purchase());
      } else {
        pageReturns.add(paper.sent());
      }
    }
    List<DocumentView> documents = new ArrayList<>();
    documents.addAll(renderPurchases(pharmacyId, pagePurchases, names));
    documents.addAll(renderReturns(pharmacyId, pageReturns, names));
    documents.sort(
        Comparator.comparing(DocumentView::recordedAt)
            .reversed()
            .thenComparing(Comparator.comparing(DocumentView::id).reversed()));
    int total = matched > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) matched;
    return new PurchasePage(
        documents,
        stats(pharmacyId, supplierRows, bought, sent),
        query.page(),
        query.size(),
        total);
  }

  @Transactional(readOnly = true)
  public String exportPurchases(
      String q, String from, String to, String productId, String distributorId) {
    UUID pharmacyId = open(StockRules.PURCHASE_READ, StockRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Dates dates = check(() -> StockRules.dates(from, to));
    Set<UUID> allowed = allowedPurchases(pharmacyId, productId);
    String distributor = blank(distributorId);
    List<Distributor> supplierRows = distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId);
    Map<String, String> names = names(supplierRows);
    PaperBound bound = paperBound(dates, allowed, distributor, q);
    long matched = countPurchasePapers(pharmacyId, bound);
    int limit = matched > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) matched;
    List<Paper> papers = limit < 1 ? List.of() : readPurchasePapers(pharmacyId, bound, limit, 0);
    List<Purchase> pagePurchases = new ArrayList<>();
    List<PurchaseReturn> pageReturns = new ArrayList<>();
    for (Paper paper : papers) {
      if (paper.purchase() != null) {
        pagePurchases.add(paper.purchase());
      } else {
        pageReturns.add(paper.sent());
      }
    }
    List<DocumentView> documents = new ArrayList<>();
    documents.addAll(renderPurchases(pharmacyId, pagePurchases, names));
    documents.addAll(renderReturns(pharmacyId, pageReturns, names));
    documents.sort(
        Comparator.comparing(DocumentView::recordedAt)
            .reversed()
            .thenComparing(Comparator.comparing(DocumentView::id).reversed()));
    List<StockRules.PurchaseCsvRow> rows = new ArrayList<>();
    for (DocumentView document : documents) {
      rows.add(
          new StockRules.PurchaseCsvRow(
              document.type(),
              document.id(),
              document.distributorName(),
              document.invoiceNo(),
              document.invoiceDate().toString(),
              document.units(),
              document.taxable(),
              document.gst(),
              document.total()));
    }
    return StockRules.purchaseCsv(rows);
  }

  @Transactional(readOnly = true)
  public PurchaseBody getPurchase(String id) {
    UUID pharmacyId = open(StockRules.PURCHASE_READ, StockRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Map<String, String> names =
        names(distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId));
    Optional<Purchase> purchase = purchases.findByPharmacyIdAndCode(pharmacyId, id);
    if (purchase.isPresent()) {
      return new PurchaseBody(renderPurchases(pharmacyId, List.of(purchase.get()), names).get(0));
    }
    PurchaseReturn row =
        returns
            .findByPharmacyIdAndCode(pharmacyId, id)
            .orElseThrow(() -> ApiException.notFound(StockRules.PURCHASE_MISSING));
    return new PurchaseBody(renderReturns(pharmacyId, List.of(row), names).get(0));
  }

  @Transactional
  public PurchaseBody createPurchase(JsonNode body) {
    Principal actor = open(StockRules.PURCHASE_CREATE, StockRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    Pharmacy pharmacy = pharmacy(pharmacyId, true);
    PurchaseDraft draft = check(() -> StockRules.purchase(fields(body), clock.today()));
    Distributor distributor =
        distributors
            .findByPharmacyIdAndCode(pharmacyId, draft.distributorCode())
            .orElseThrow(() -> ApiException.notFound(DistributorRules.MISSING));
    if (!distributor.draft().active() || !distributor.draft().showInPurchases()) {
      throw ApiException.badRequest(DistributorRules.INACTIVE);
    }
    if (invoiceUsed(pharmacyId, draft)) {
      throw ApiException.badRequest(StockRules.INVOICE_USED);
    }
    int number = check(() -> StockRules.nextNumber(purchases.codeNumbers(pharmacyId)));
    Purchase purchase =
        Purchase.create(pharmacyId, number, draft, actor.accountId(), clock.instant());
    purchase.taxedBetween(distributor.draft().gstin(), pharmacy.getGstin());
    place(
        pharmacyId,
        actor.accountId(),
        draft.lines(),
        StockRules.PURCHASE_KIND,
        purchase.getCode(),
        purchase.getRecordedAt());
    try {
      purchases.saveAndFlush(purchase);
    } catch (DataIntegrityViolationException ex) {
      if (invoiceUsed(pharmacyId, draft)) {
        throw ApiException.badRequest(StockRules.INVOICE_USED);
      }
      throw ex;
    }
    List<PurchaseLine> lines = new ArrayList<>();
    for (Line line : draft.lines()) {
      lines.add(PurchaseLine.create(pharmacyId, purchase.getId(), lines.size() + 1, line));
    }
    purchaseLines.saveAll(lines);
    postLedger(
        pharmacyId,
        actor,
        distributor.getCode(),
        DistributorRules.PURCHASE,
        draft.bill(),
        purchase.getCode(),
        draft.invoiceNo());
    log.info("purchase created pharmacyId={} code={}", pharmacyId, purchase.getCode());
    Map<String, String> names = Map.of(distributor.getCode(), distributor.draft().name());
    return new PurchaseBody(renderPurchases(pharmacyId, List.of(purchase), names).get(0));
  }

  /** Puts new stock on the shelf. The caller holds the lock on the pharmacy. */
  @Transactional
  public Map<String, InventoryBatch> place(
      UUID pharmacyId, UUID actorId, List<Line> lines, String kind, String code, Instant at) {
    List<String> productIds = lines.stream().map(Line::productId).distinct().toList();
    Map<String, Snapshot> snapshots = requireSnapshots(pharmacyId, productIds);
    Map<String, InventoryProduct> shelf =
        indexProducts(products.findByPharmacyIdAndProductIdIn(pharmacyId, productIds));
    Map<String, InventoryBatch> stock =
        indexBatches(batches.findByPharmacyIdAndProductIdIn(pharmacyId, productIds));
    for (Line line : lines) {
      InventoryBatch batch = stock.get(StockRules.batchKey(line.productId(), line.batchNo()));
      if (batch == null) {
        continue;
      }
      check(
          () -> {
            StockRules.requireTerms(batch.getExpiry(), batch.getMrp(), line);
            return Boolean.TRUE;
          });
      check(
          () -> {
            StockRules.room(batch.getQty(), batch.getPaidQty(), line.qty(), line.freeQty());
            return Boolean.TRUE;
          });
    }
    for (Line line : lines) {
      Snapshot snapshot = snapshots.get(line.productId());
      InventoryProduct product = shelf.get(line.productId());
      boolean firstImport = product == null;
      if (firstImport) {
        product =
            InventoryProduct.create(
                pharmacyId,
                snapshot.productId(),
                snapshot.name(),
                snapshot.marketer(),
                snapshot.composition(),
                snapshot.form(),
                snapshot.pack(),
                snapshot.type(),
                snapshot.prescriptionRequired(),
                StockRules.DEFAULT_REORDER);
        shelf.put(line.productId(), product);
      } else {
        product.refresh(
            snapshot.name(),
            snapshot.marketer(),
            snapshot.composition(),
            snapshot.form(),
            snapshot.pack(),
            snapshot.type(),
            snapshot.prescriptionRequired());
      }
      boolean openLoose = false;
      for (InventoryBatch held : stock.values()) {
        if (held.getProductId().equals(line.productId()) && held.getLooseQty() > 0) {
          openLoose = true;
          break;
        }
      }
      product.catalog(
          snapshot.packagingType(),
          snapshot.qtyAmount(),
          snapshot.qtyUnit(),
          snapshot.looselySellable(),
          firstImport,
          openLoose);
      product.capOnline(line.mrp());
      products.saveAndFlush(product);
      String key = StockRules.batchKey(line.productId(), line.batchNo());
      InventoryBatch batch = stock.get(key);
      if (batch == null) {
        batch = InventoryBatch.open(pharmacyId, line);
        stock.put(key, batch);
      } else {
        batch.receive(line);
      }
      batches.saveAndFlush(batch);
      movements.save(
          InventoryMovement.create(
              pharmacyId,
              line.productId(),
              line.batchNo(),
              kind,
              line.qty(),
              line.freeQty(),
              line.netRate(),
              code,
              actorId,
              at));
    }
    return stock;
  }

  @Transactional
  public PurchaseBody returnPurchase(String id, String idempotencyKey, JsonNode body) {
    Principal actor = open(StockRules.PURCHASE_RETURN, StockRules.CANNOT_RETURN);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Purchase purchase =
        purchases
            .findByPharmacyIdAndCode(pharmacyId, id)
            .orElseThrow(() -> ApiException.notFound(StockRules.PURCHASE_MISSING));
    String key = check(() -> StockRules.key(idempotencyKey, false));
    if (key != null) {
      Optional<PurchaseReturn> done = returns.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
      if (done.isPresent()) {
        return returned(pharmacyId, done.get());
      }
    }
    Map<String, Object> payload = fields(body);
    String reason = check(() -> StockRules.headerReason(payload));
    List<Asked> asked = check(() -> StockRules.requested(payload));
    List<PurchaseLine> lines = purchaseLines.findByPurchaseIdOrderByPositionAsc(purchase.getId());
    Map<Integer, int[]> prior = returned(purchase.getId());
    Map<Integer, List<Integer>> paidTakes = priorPaid(purchase.getId());
    List<Source> sources = new ArrayList<>();
    Map<Integer, PurchaseLine> byPosition = new HashMap<>();
    for (PurchaseLine line : lines) {
      byPosition.put(line.getPosition(), line);
      int[] sent = prior.getOrDefault(line.getPosition(), new int[2]);
      sources.add(
          new Source(
              line.getPosition(),
              line.getProductId(),
              line.getBatchNo(),
              line.getQty() - sent[0],
              line.getFreeQty() - sent[1],
              line.getRate(),
              line.getDiscount(),
              line.getGst(),
              line.getQty(),
              paidTakes.getOrDefault(line.getPosition(), List.of())));
    }
    List<String> productIds = lines.stream().map(PurchaseLine::getProductId).distinct().toList();
    Map<String, InventoryBatch> stock =
        productIds.isEmpty()
            ? Map.of()
            : indexBatches(batches.findByPharmacyIdAndProductIdIn(pharmacyId, productIds));
    Map<String, OnHand> onHand = new HashMap<>();
    for (InventoryBatch batch : stock.values()) {
      onHand.put(
          StockRules.batchKey(batch.getProductId(), batch.getBatchNo()),
          new OnHand(batch.getQty(), batch.getPaidQty()));
    }
    ReturnPlan plan = check(() -> StockRules.plan(sources, asked, onHand));
    int number = check(() -> StockRules.nextNumber(returns.codeNumbers(pharmacyId)));
    PurchaseReturn row =
        PurchaseReturn.create(
            pharmacyId, number, purchase, plan.bill(), actor.accountId(), clock.instant(), reason);
    row.keyed(key);
    returns.saveAndFlush(row);
    for (Asked item : plan.lines()) {
      String lineReason = item.reason().isBlank() ? reason : item.reason();
      returnLines.save(
          PurchaseReturnLine.create(
              pharmacyId,
              row.getId(),
              new Asked(item.position(), item.qty(), item.freeQty(), lineReason)));
      PurchaseLine source = byPosition.get(item.position());
      InventoryBatch batch =
          stock.get(StockRules.batchKey(source.getProductId(), source.getBatchNo()));
      batch.take(item.qty(), item.freeQty());
      batches.saveAndFlush(batch);
      movements.save(
          InventoryMovement.create(
              pharmacyId,
              source.getProductId(),
              source.getBatchNo(),
              StockRules.RETURN_KIND,
              item.qty(),
              item.freeQty(),
              StockRules.charged(source.getRate(), 1, source.getDiscount()),
              row.getCode(),
              actor.accountId(),
              row.getRecordedAt()));
    }
    postLedger(
        pharmacyId,
        actor,
        purchase.getDistributorCode(),
        DistributorRules.RETURN,
        plan.bill(),
        row.getCode(),
        purchase.getCode());
    log.info("purchase return pharmacyId={} code={}", pharmacyId, row.getCode());
    return returned(pharmacyId, row);
  }

  private PurchaseBody returned(UUID pharmacyId, PurchaseReturn row) {
    Map<String, String> names =
        names(distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId));
    return new PurchaseBody(renderReturns(pharmacyId, List.of(row), names).get(0));
  }

  @Transactional(readOnly = true)
  public InventoryPage listInventory(String page, String size, String q, String filter) {
    Principal actor = openAny(INVENTORY_KEYS, StockRules.INVENTORY_DENIED);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, false);
    boolean costs = AccessPolicy.pharmacy(actor, pharmacyId, StockRules.INVENTORY_READ);
    String chosen = check(() -> StockRules.filter(filter));
    PageQuery query = check(() -> StockRules.page(page, size));
    List<InventoryProduct> rows = products.findByPharmacyId(pharmacyId);
    Map<String, List<BatchFact>> grouped = new HashMap<>();
    for (BatchFact fact : batches.facts(pharmacyId)) {
      grouped.computeIfAbsent(fact.productId(), id -> new ArrayList<>()).add(fact);
    }
    YearMonth month = clock.month();
    List<Shelf> all = new ArrayList<>();
    List<InventoryProduct> matched = new ArrayList<>();
    for (InventoryProduct product : rows) {
      List<BatchFact> facts = grouped.getOrDefault(product.getProductId(), List.of());
      Shelf shelf = StockRules.shelf(facts, product.getReorderLevel(), month);
      all.add(shelf);
      if (!hit(product, facts, q)) {
        continue;
      }
      if (!StockRules.listed(
          chosen, shelf.units(), product.getReorderLevel(), shelf.expiring(), shelf.expired())) {
        continue;
      }
      matched.add(product);
    }
    matched.sort(
        Comparator.comparing(
                (InventoryProduct product) -> StockRules.exact(product.getProductId(), q) ? 0 : 1)
            .thenComparing(product -> product.getName().toLowerCase(Locale.ROOT))
            .thenComparing(InventoryProduct::getProductId));
    Summary summary = StockRules.summarize(all);
    List<ProductView> visible = new ArrayList<>();
    for (InventoryProduct product : StockRules.slice(matched, query.page(), query.size())) {
      visible.add(
          productFromFacts(
              product, grouped.getOrDefault(product.getProductId(), List.of()), costs));
    }
    return new InventoryPage(
        visible,
        new InventorySummary(
            summary.skuCount(),
            summary.unitCount(),
            costs ? StockRules.money(summary.cost()) : null,
            StockRules.money(summary.retail()),
            summary.lowCount(),
            summary.outCount(),
            summary.expiringCount(),
            costs ? StockRules.money(summary.expiringCost()) : null),
        query.page(),
        query.size(),
        matched.size());
  }

  @Transactional(readOnly = true)
  public String exportInventory(String q, String filter) {
    UUID pharmacyId =
        open(StockRules.INVENTORY_EXPORT, StockRules.INVENTORY_EXPORT_DENIED).pharmacyId();
    pharmacy(pharmacyId, false);
    String chosen = check(() -> StockRules.filter(filter));
    List<ProductView> matched = inventoryViews(pharmacyId, q, chosen, true);
    List<StockRules.InventoryCsvRow> rows = new ArrayList<>();
    for (ProductView product : matched) {
      List<BatchView> held = held(product.batches());
      long stock = 0;
      BigDecimal cost = BigDecimal.ZERO;
      for (BatchView batch : product.batches()) {
        stock += batch.qty() + batch.looseQty();
        cost = cost.add(new BigDecimal(batch.rate()).multiply(BigDecimal.valueOf(batch.qty())));
      }
      String expiry = "";
      String mrp = "";
      if (!held.isEmpty()) {
        expiry = held.get(0).expiry();
        for (BatchView batch : held) {
          if (batch.expiry().compareTo(expiry) < 0) {
            expiry = batch.expiry();
          }
        }
        mrp = held.get(0).mrp();
      }
      rows.add(
          new StockRules.InventoryCsvRow(
              product.name(),
              product.type(),
              held.size(),
              expiry,
              stock,
              mrp,
              product.onlineMrp(),
              product.onlinePrice(),
              StockRules.money(cost)));
    }
    return StockRules.inventoryCsv(rows);
  }

  @Transactional
  public InventoryBody getInventory(String productId) {
    UUID pharmacyId = open(StockRules.INVENTORY_READ, StockRules.INVENTORY_DENIED).pharmacyId();
    pharmacy(pharmacyId, false);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public InventoryBody reorder(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    int level =
        check(
            () ->
                StockRules.reorder(fields(body) == null ? null : fields(body).get("reorderLevel")));
    product.reorder(level);
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  /** Copies a catalogue change to every shelf, so that reading a shelf never has to write. */
  @Transactional
  public void followCatalog(DrugPublic drug) {
    follow(StockSnapshots.drug(drug));
  }

  @Transactional
  public void followCatalog(FmcgPublic row) {
    follow(StockSnapshots.fmcg(row));
  }

  private void follow(Snapshot snapshot) {
    Set<UUID> open = new HashSet<>(batches.openLoose(snapshot.productId()));
    List<InventoryProduct> rows = products.findByProductId(snapshot.productId());
    for (InventoryProduct product : rows) {
      follow(product, snapshot, open.contains(product.getPharmacyId()));
    }
    products.saveAll(rows);
  }

  private static void follow(InventoryProduct product, Snapshot snapshot, boolean openLoose) {
    product.catalog(
        snapshot.packagingType(),
        snapshot.qtyAmount(),
        snapshot.qtyUnit(),
        snapshot.looselySellable(),
        false,
        openLoose);
  }

  @Transactional
  public InventoryBody sellLoose(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    boolean on = check(() -> StockRules.sellLoose(fields(body)));
    syncLoose(pharmacyId, product);
    check(
        () -> {
          product.sellLoose(on);
          return Boolean.TRUE;
        });
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public InventoryBody onlineSellable(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    boolean on = check(() -> StockRules.onlineSellable(fields(body)));
    product.onlineSellable(on);
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public InventoryBody hsn(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    String code = check(() -> StockRules.hsn(fields(body)));
    product.hsn(code);
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public InventoryBody onlinePrice(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    StockRules.Online online = check(() -> StockRules.online(fields(body)));
    if (batches.findByPharmacyIdAndProductIdOrderByBatchNoAsc(pharmacyId, productId).stream()
        .anyMatch(batch -> batch.getQty() > 0 && batch.getMrp().compareTo(online.mrp()) < 0)) {
      throw ApiException.badRequest(StockRules.ONLINE_ABOVE_PACK);
    }
    product.online(online.mrp(), online.price());
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public InventoryBody clearOnlinePrice(String productId) {
    UUID pharmacyId = open(StockRules.INVENTORY_UPDATE, StockRules.INVENTORY_LOCKED).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    product.online(null, null);
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional(readOnly = true)
  public RackPage listRacks(String page, String size) {
    UUID pharmacyId = open(StockRules.RACKS_READ, StockRules.RACKS_DENIED).pharmacyId();
    pharmacy(pharmacyId, false);
    return rackPage(pharmacyId, page, size);
  }

  @Transactional(readOnly = true)
  public String exportRacks(String q) {
    UUID pharmacyId = open(StockRules.RACKS_EXPORT, StockRules.RACKS_EXPORT_DENIED).pharmacyId();
    pharmacy(pharmacyId, false);
    List<ProductView> products = inventoryViews(pharmacyId, null, "all", true);
    String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    YearMonth month = clock.month();
    List<StockRules.RackCsvRow> rows = new ArrayList<>();
    for (ProductView product : products) {
      if (!needle.isEmpty() && !rackHit(product, needle)) {
        continue;
      }
      List<BatchView> batches =
          product.batches().isEmpty() ? List.of(emptyBatch()) : product.batches();
      for (BatchView batch : batches) {
        String expiry = batch.expiry();
        String months = "";
        String status = "";
        if (!expiry.isBlank()) {
          int delta = monthIndex(expiry) - (month.getYear() * 12 + month.getMonthValue());
          months = String.valueOf(delta);
          if (delta < 0) {
            status = "Expired";
          } else if (delta <= 4) {
            status = "Expiring (" + delta + "mo)";
          } else {
            status = "OK";
          }
        }
        String rack =
            product.rack() == null ? "UNASSIGNED" : product.rack().trim().toUpperCase(Locale.ROOT);
        String alt =
            product.rackAlt() == null ? "" : product.rackAlt().trim().toUpperCase(Locale.ROOT);
        BigDecimal rate = decimal(batch.rate());
        BigDecimal mrp = decimal(batch.mrp());
        rows.add(
            new StockRules.RackCsvRow(
                rack,
                alt,
                product.name(),
                product.composition(),
                product.marketer(),
                product.pack(),
                product.form(),
                product.type(),
                batch.batchNo(),
                expiry,
                months,
                status,
                batch.qty(),
                batch.rate(),
                batch.mrp(),
                rate == null
                    ? ""
                    : StockRules.money(rate.multiply(BigDecimal.valueOf(batch.qty()))),
                mrp == null
                    ? ""
                    : StockRules.money(mrp.multiply(BigDecimal.valueOf(batch.qty())))));
      }
    }
    rows.sort(
        Comparator.comparing(StockRules.RackCsvRow::rack, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(StockRules.RackCsvRow::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(StockRules.RackCsvRow::batchNo, String.CASE_INSENSITIVE_ORDER));
    return StockRules.rackCsv(rows);
  }

  @Transactional
  public RackPage createRack(JsonNode body) {
    UUID pharmacyId = open(StockRules.RACKS_CREATE, StockRules.RACKS_DENIED_CREATE).pharmacyId();
    pharmacy(pharmacyId, true);
    String code = check(() -> StockRules.rack(value(body, "rack")));
    if (racks.existsByPharmacyIdAndCode(pharmacyId, code)) {
      throw ApiException.conflict(StockRules.RACK_USED);
    }
    try {
      racks.saveAndFlush(Rack.create(pharmacyId, code));
    } catch (DataIntegrityViolationException ex) {
      if (racks.existsByPharmacyIdAndCode(pharmacyId, code)) {
        throw ApiException.conflict(StockRules.RACK_USED);
      }
      throw ex;
    }
    return rackPage(pharmacyId, null, null);
  }

  @Transactional
  public InventoryBody location(String productId, JsonNode body) {
    UUID pharmacyId = open(StockRules.RACKS_UPDATE, StockRules.RACKS_DENIED_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    InventoryProduct product = findProduct(pharmacyId, productId);
    Map<String, Object> fields = fields(body);
    Slot rack = check(() -> StockRules.slot(fields, "rack"));
    Slot alt = check(() -> StockRules.slot(fields, "rackAlt"));
    product.locate(
        rack.present() ? rack.code() : product.getRack(),
        alt.present() ? alt.code() : product.getRackAlt());
    products.saveAndFlush(product);
    return new InventoryBody(one(pharmacyId, productId));
  }

  @Transactional
  public RackPage bulkLocation(JsonNode body) {
    UUID pharmacyId = open(StockRules.RACKS_UPDATE, StockRules.RACKS_DENIED_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Map<String, Object> fields = fields(body);
    List<String> ids = check(() -> StockRules.bulkIds(fields == null ? null : fields.get("ids")));
    String code = check(() -> StockRules.rack(fields.get("rack")));
    List<InventoryProduct> rows = products.findByPharmacyIdAndProductIdIn(pharmacyId, ids);
    if (rows.size() != ids.size()) {
      throw ApiException.notFound(StockRules.PRODUCT_MISSING);
    }
    for (InventoryProduct product : rows) {
      product.locate(code, product.getRackAlt());
    }
    products.saveAll(rows);
    return rackPage(pharmacyId, null, null);
  }

  @Transactional(readOnly = true)
  public MedicineSearch search(String q, String limit) {
    UUID pharmacyId =
        openAny(
                List.of(StockRules.PURCHASE_CREATE, StockRules.INVENTORY_ADJUST),
                StockRules.CANNOT_CREATE)
            .pharmacyId();
    pharmacy(pharmacyId, false);
    String text = check(() -> StockRules.query(q));
    int cap = check(() -> StockRules.limit(limit));
    SearchResult result =
        catalog(pharmacyId, () -> catalogSearch.search(text, Integer.toString(cap)));
    return new MedicineSearch(StockSnapshots.search(result));
  }

  @Transactional(readOnly = true)
  public Validation validate(JsonNode body) {
    UUID pharmacyId = open(StockRules.PURCHASE_CREATE, StockRules.CANNOT_CREATE).pharmacyId();
    pharmacy(pharmacyId, false);
    Map<String, Object> fields = fields(body);
    List<String> ids =
        check(() -> StockRules.productIds(fields == null ? null : fields.get("ids")));
    return validation(pharmacyId, ids);
  }

  public record LineView(
      int position,
      String productId,
      String name,
      String batchNo,
      String expiry,
      int qty,
      int freeQty,
      String rate,
      String discount,
      String mrp,
      int gst,
      String amount,
      int returnedQty,
      int returnedFree,
      int onHand,
      String reason) {}

  public record DocumentView(
      String id,
      String type,
      String purchaseId,
      String distributorId,
      String distributorName,
      String invoiceNo,
      LocalDate invoiceDate,
      Instant recordedAt,
      String taxable,
      String gst,
      boolean interstate,
      String total,
      int ledgerAmount,
      long units,
      List<LineView> lines,
      String reason) {}

  public record StatsView(
      String purchasesThisMonth,
      int purchaseCount,
      int outstanding,
      String returnsThisMonth,
      int returnCount) {}

  public record PurchasePage(
      List<DocumentView> purchases, StatsView stats, int page, int size, int total) {}

  public record PurchaseBody(DocumentView purchase) {}

  public record BatchView(
      String batchNo,
      String expiry,
      int qty,
      String rate,
      String mrp,
      int gst,
      int looseQty,
      int paidQty,
      boolean loosePaid) {}

  public record ProductView(
      String productId,
      String name,
      String marketer,
      String composition,
      String form,
      String pack,
      String type,
      int reorderLevel,
      String rack,
      String rackAlt,
      boolean prescriptionRequired,
      String hsn,
      String onlineMrp,
      String onlinePrice,
      String packagingType,
      String qtyAmount,
      String qtyUnit,
      boolean looselySellable,
      boolean sellLoose,
      boolean onlineSellable,
      Integer unitsPerPack,
      List<BatchView> batches) {}

  public record InventorySummary(
      int skuCount,
      long unitCount,
      String cost,
      String retail,
      int lowCount,
      int outCount,
      int expiringCount,
      String expiringCost) {}

  public record InventoryPage(
      List<ProductView> products, InventorySummary summary, int page, int size, int total) {}

  public record InventoryBody(ProductView product) {}

  public record RackProduct(String productId, String name, String rack) {}

  public record RackPage(
      List<String> racks, List<RackProduct> products, int page, int size, long total) {}

  public record MedicineSearch(List<StockSnapshots.Hit> medicines) {}

  public record ValidProduct(
      String productId,
      String name,
      String marketer,
      String composition,
      String form,
      String pack,
      String type,
      String mrp) {}

  public record Validation(
      List<ValidProduct> products, List<String> missing, List<String> ambiguous) {}

  private record Paper(Instant recordedAt, String code, Purchase purchase, PurchaseReturn sent) {}

  private record PaperBound(
      int fromOpen,
      LocalDate from,
      int toOpen,
      LocalDate to,
      int distributorOpen,
      String distributor,
      int productOpen,
      Collection<UUID> purchaseIds,
      int textOpen,
      String needle) {}

  private PaperBound paperBound(Dates dates, Set<UUID> allowed, String distributor, String q) {
    String needle = q == null || q.isBlank() ? "%" : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
    Collection<UUID> ids = allowed == null || allowed.isEmpty() ? List.of(new UUID(0, 0)) : allowed;
    return new PaperBound(
        dates.from() == null ? 1 : 0,
        dates.from() == null ? LocalDate.EPOCH : dates.from(),
        dates.to() == null ? 1 : 0,
        dates.to() == null ? LocalDate.EPOCH : dates.to(),
        distributor == null ? 1 : 0,
        distributor == null ? "" : distributor,
        allowed == null ? 1 : 0,
        ids,
        q == null || q.isBlank() ? 1 : 0,
        needle);
  }

  private List<Paper> readPurchasePapers(
      UUID pharmacyId, PaperBound bound, int limit, long offset) {
    List<Object[]> rows =
        purchases.papers(
            pharmacyId,
            bound.fromOpen(),
            bound.from(),
            bound.toOpen(),
            bound.to(),
            bound.distributorOpen(),
            bound.distributor(),
            bound.productOpen(),
            bound.purchaseIds(),
            bound.textOpen(),
            bound.needle(),
            limit,
            offset);
    List<Paper> papers = new ArrayList<>();
    if (rows == null) {
      return papers;
    }
    List<UUID> purchaseIds = new ArrayList<>();
    List<UUID> returnIds = new ArrayList<>();
    for (Object[] row : rows) {
      UUID id = row[1] instanceof UUID value ? value : UUID.fromString(String.valueOf(row[1]));
      if ("purchase".equals(String.valueOf(row[0]))) {
        purchaseIds.add(id);
      } else {
        returnIds.add(id);
      }
    }
    Map<UUID, Purchase> bought = new HashMap<>();
    for (Purchase purchase : purchases.findByPharmacyIdAndIdIn(pharmacyId, purchaseIds)) {
      bought.put(purchase.getId(), purchase);
    }
    Map<UUID, PurchaseReturn> sent = new HashMap<>();
    if (!returnIds.isEmpty()) {
      for (PurchaseReturn row : returns.findByPharmacyIdAndIdIn(pharmacyId, returnIds)) {
        sent.put(row.getId(), row);
      }
    }
    for (Object[] row : rows) {
      UUID id = row[1] instanceof UUID value ? value : UUID.fromString(String.valueOf(row[1]));
      if ("purchase".equals(String.valueOf(row[0]))) {
        Purchase purchase = bought.get(id);
        if (purchase != null) {
          papers.add(new Paper(purchase.getRecordedAt(), purchase.getCode(), purchase, null));
        }
      } else {
        PurchaseReturn returned = sent.get(id);
        if (returned != null) {
          papers.add(new Paper(returned.getRecordedAt(), returned.getCode(), null, returned));
        }
      }
    }
    return papers;
  }

  private long countPurchasePapers(UUID pharmacyId, PaperBound bound) {
    return purchases.countPapers(
        pharmacyId,
        bound.fromOpen(),
        bound.from(),
        bound.toOpen(),
        bound.to(),
        bound.distributorOpen(),
        bound.distributor(),
        bound.productOpen(),
        bound.purchaseIds(),
        bound.textOpen(),
        bound.needle());
  }

  private record Classified(
      Map<String, Snapshot> snapshots, List<String> missing, List<String> ambiguous) {}

  private void postLedger(
      UUID pharmacyId,
      Principal actor,
      String distributorCode,
      String type,
      Bill bill,
      String reference,
      String note) {
    if (!StockRules.posts(bill.ledgerRupees())) {
      return;
    }
    ledger.post(
        new LedgerEntry(
            pharmacyId,
            actor.accountId(),
            distributorCode,
            type,
            bill.ledgerRupees(),
            reference,
            note));
  }

  private Map<String, Snapshot> requireSnapshots(UUID pharmacyId, List<String> ids) {
    Classified classified =
        classify(catalog(pharmacyId, () -> catalogProducts.many(String.join(",", ids))), ids);
    if (!classified.ambiguous().isEmpty()) {
      throw ApiException.badRequest(StockRules.AMBIGUOUS);
    }
    for (String id : ids) {
      if (!classified.snapshots().containsKey(id)) {
        throw ApiException.badRequest(StockRules.PRODUCT_MISSING);
      }
    }
    return classified.snapshots();
  }

  private Validation validation(UUID pharmacyId, List<String> ids) {
    Classified classified =
        classify(catalog(pharmacyId, () -> catalogProducts.many(String.join(",", ids))), ids);
    List<ValidProduct> views = new ArrayList<>();
    for (String id : ids) {
      Snapshot snapshot = classified.snapshots().get(id);
      if (snapshot == null) {
        continue;
      }
      views.add(
          new ValidProduct(
              snapshot.productId(),
              snapshot.name(),
              snapshot.marketer(),
              snapshot.composition(),
              snapshot.form(),
              snapshot.pack(),
              snapshot.type(),
              snapshot.mrp()));
    }
    return new Validation(views, classified.missing(), classified.ambiguous());
  }

  private Classified classify(PublicProducts found, List<String> ids) {
    Map<String, DrugPublic> drugs = new HashMap<>();
    if (found.drug() != null) {
      for (DrugPublic drug : found.drug()) {
        drugs.put(drug.productId(), drug);
      }
    }
    Map<String, FmcgPublic> fmcg = new HashMap<>();
    if (found.fmcg() != null) {
      for (FmcgPublic row : found.fmcg()) {
        fmcg.put(row.productId(), row);
      }
    }
    Map<String, Snapshot> snapshots = new LinkedHashMap<>();
    List<String> missing = new ArrayList<>();
    List<String> ambiguous = new ArrayList<>();
    for (String id : ids) {
      DrugPublic drug = drugs.get(id);
      FmcgPublic row = fmcg.get(id);
      if (drug != null && row != null) {
        ambiguous.add(id);
      } else if (drug != null) {
        snapshots.put(id, StockSnapshots.drug(drug));
      } else if (row != null) {
        snapshots.put(id, StockSnapshots.fmcg(row));
      } else {
        missing.add(id);
      }
    }
    return new Classified(snapshots, missing, ambiguous);
  }

  private List<DocumentView> renderPurchases(
      UUID pharmacyId, List<Purchase> rows, Map<String, String> names) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = rows.stream().map(Purchase::getId).toList();
    Map<UUID, List<PurchaseLine>> lines = linesByPurchase(ids);
    Map<UUID, Map<Integer, int[]>> sent = returnedByPurchase(ids);
    Set<String> productIds = productIds(lines);
    Map<String, InventoryProduct> shelf = loadProducts(pharmacyId, productIds);
    Map<String, InventoryBatch> stock = loadBatches(pharmacyId, productIds);
    List<DocumentView> views = new ArrayList<>();
    for (Purchase purchase : rows) {
      List<LineView> viewLines = new ArrayList<>();
      long units = 0;
      for (PurchaseLine line : lines.getOrDefault(purchase.getId(), List.of())) {
        int[] returned =
            sent.getOrDefault(purchase.getId(), Map.of())
                .getOrDefault(line.getPosition(), new int[2]);
        units += (long) line.getQty() + line.getFreeQty();
        viewLines.add(lineView(line, shelf, stock, returned[0], returned[1]));
      }
      views.add(document("purchase", null, purchase.getCode(), purchase, names, viewLines, units));
    }
    return views;
  }

  private List<DocumentView> renderReturns(
      UUID pharmacyId, List<PurchaseReturn> rows, Map<String, String> names) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> parentIds = rows.stream().map(PurchaseReturn::getPurchaseId).distinct().toList();
    Map<UUID, Purchase> parents = new HashMap<>();
    for (Purchase parent : purchases.findByPharmacyIdAndIdIn(pharmacyId, parentIds)) {
      parents.put(parent.getId(), parent);
    }
    Map<UUID, List<PurchaseLine>> lines = linesByPurchase(parentIds);
    List<UUID> returnIds = rows.stream().map(PurchaseReturn::getId).toList();
    Map<UUID, List<PurchaseReturnLine>> sentLines = new HashMap<>();
    for (PurchaseReturnLine line : returnLines.findByReturnIdIn(returnIds)) {
      sentLines.computeIfAbsent(line.getReturnId(), id -> new ArrayList<>()).add(line);
    }
    Set<String> productIds = productIds(lines);
    Map<String, InventoryProduct> shelf = loadProducts(pharmacyId, productIds);
    Map<String, InventoryBatch> stock = loadBatches(pharmacyId, productIds);
    List<DocumentView> views = new ArrayList<>();
    for (PurchaseReturn row : rows) {
      Purchase parent = parents.get(row.getPurchaseId());
      if (parent == null) {
        throw ApiException.notFound(StockRules.PURCHASE_MISSING);
      }
      Map<Integer, PurchaseLine> byPosition = new HashMap<>();
      for (PurchaseLine line : lines.getOrDefault(parent.getId(), List.of())) {
        byPosition.put(line.getPosition(), line);
      }
      List<PurchaseReturnLine> group =
          new ArrayList<>(sentLines.getOrDefault(row.getId(), List.of()));
      group.sort(Comparator.comparingInt(PurchaseReturnLine::getPosition));
      List<LineView> viewLines = new ArrayList<>();
      long units = 0;
      for (PurchaseReturnLine line : group) {
        PurchaseLine source = byPosition.get(line.getPosition());
        if (source == null) {
          throw ApiException.notFound(StockRules.PURCHASE_MISSING);
        }
        units += (long) line.getQty() + line.getFreeQty();
        viewLines.add(
            new LineView(
                line.getPosition(),
                source.getProductId(),
                productName(shelf, source.getProductId()),
                source.getBatchNo(),
                source.getExpiry(),
                line.getQty(),
                line.getFreeQty(),
                StockRules.money(source.getRate()),
                StockRules.money(source.getDiscount()),
                StockRules.money(source.getMrp()),
                source.getGst(),
                StockRules.money(
                    StockRules.charged(source.getRate(), line.getQty(), source.getDiscount())),
                line.getQty(),
                line.getFreeQty(),
                onHand(stock, source.getProductId(), source.getBatchNo()),
                line.getReason()));
      }
      views.add(
          new DocumentView(
              row.getCode(),
              "return",
              parent.getCode(),
              row.getDistributorCode(),
              names.get(row.getDistributorCode()),
              row.getInvoiceNo(),
              row.getInvoiceDate(),
              row.getRecordedAt(),
              StockRules.money(row.getTaxable()),
              StockRules.money(row.getGst()),
              parent.isInterstate(),
              StockRules.money(row.getTotal()),
              row.getLedgerAmount(),
              units,
              viewLines,
              row.getReason()));
    }
    return views;
  }

  private DocumentView document(
      String type,
      String purchaseId,
      String code,
      Purchase purchase,
      Map<String, String> names,
      List<LineView> lines,
      long units) {
    return new DocumentView(
        code,
        type,
        purchaseId,
        purchase.getDistributorCode(),
        names.get(purchase.getDistributorCode()),
        purchase.getInvoiceNo(),
        purchase.getInvoiceDate(),
        purchase.getRecordedAt(),
        StockRules.money(purchase.getTaxable()),
        StockRules.money(purchase.getGst()),
        purchase.isInterstate(),
        StockRules.money(purchase.getTotal()),
        purchase.getLedgerAmount(),
        units,
        lines,
        null);
  }

  private LineView lineView(
      PurchaseLine line,
      Map<String, InventoryProduct> shelf,
      Map<String, InventoryBatch> stock,
      int returnedQty,
      int returnedFree) {
    return new LineView(
        line.getPosition(),
        line.getProductId(),
        productName(shelf, line.getProductId()),
        line.getBatchNo(),
        line.getExpiry(),
        line.getQty(),
        line.getFreeQty(),
        StockRules.money(line.getRate()),
        StockRules.money(line.getDiscount()),
        StockRules.money(line.getMrp()),
        line.getGst(),
        StockRules.money(line.getAmount()),
        returnedQty,
        returnedFree,
        onHand(stock, line.getProductId(), line.getBatchNo()),
        null);
  }

  private ProductView one(UUID pharmacyId, String productId) {
    InventoryProduct product = findProduct(pharmacyId, productId);
    return productFromBatches(product, syncLoose(pharmacyId, product), true);
  }

  private List<InventoryBatch> syncLoose(UUID pharmacyId, InventoryProduct product) {
    List<InventoryBatch> held =
        batches.findByPharmacyIdAndProductIdOrderByBatchNoAsc(pharmacyId, product.getProductId());
    Snapshot snapshot =
        snapshots(pharmacyId, List.of(product.getProductId())).get(product.getProductId());
    if (snapshot != null) {
      follow(product, snapshot, held.stream().anyMatch(batch -> batch.getLooseQty() > 0));
      products.saveAndFlush(product);
    }
    return held;
  }

  private Map<String, Snapshot> snapshots(UUID pharmacyId, List<String> ids) {
    Map<String, Snapshot> found = new LinkedHashMap<>();
    for (int from = 0; from < ids.size(); from += CatalogRules.IDS_CAP) {
      List<String> chunk = ids.subList(from, Math.min(ids.size(), from + CatalogRules.IDS_CAP));
      Classified classified =
          classify(catalog(pharmacyId, () -> catalogProducts.many(String.join(",", chunk))), chunk);
      found.putAll(classified.snapshots());
    }
    return found;
  }

  private ProductView productFromFacts(
      InventoryProduct product, List<BatchFact> facts, boolean costs) {
    List<BatchView> views = new ArrayList<>();
    for (BatchFact fact : facts) {
      views.add(
          batchView(
              fact.batchNo(),
              fact.expiry(),
              fact.qty(),
              fact.rate(),
              fact.mrp(),
              fact.gst(),
              costs,
              fact.looseQty(),
              fact.paidQty(),
              fact.loosePaid()));
    }
    return productView(product, views);
  }

  private ProductView productFromBatches(
      InventoryProduct product, List<InventoryBatch> rows, boolean costs) {
    List<BatchView> views = new ArrayList<>();
    for (InventoryBatch batch : rows) {
      views.add(
          batchView(
              batch.getBatchNo(),
              batch.getExpiry(),
              batch.getQty(),
              batch.getRate(),
              batch.getMrp(),
              batch.getGst(),
              costs,
              batch.getLooseQty(),
              batch.getPaidQty(),
              batch.isLoosePaid()));
    }
    return productView(product, views);
  }

  private ProductView productView(InventoryProduct product, List<BatchView> views) {
    return new ProductView(
        product.getProductId(),
        product.getName(),
        product.getMarketer(),
        product.getComposition(),
        product.getForm(),
        product.getPack(),
        product.getType(),
        product.getReorderLevel(),
        product.getRack(),
        product.getRackAlt(),
        product.isPrescriptionRequired(),
        product.getHsn(),
        StockRules.money(product.getOnlineMrp()),
        StockRules.money(product.getOnlinePrice()),
        product.getPackagingType(),
        product.getQtyAmount() == null
            ? null
            : product.getQtyAmount().stripTrailingZeros().toPlainString(),
        product.getQtyUnit(),
        product.isLooselySellable(),
        product.isSellLoose(),
        product.isOnlineSellable(),
        product.getUnitsPerPack(),
        views);
  }

  private static BatchView batchView(
      String batchNo,
      String expiry,
      int qty,
      BigDecimal rate,
      BigDecimal mrp,
      int gst,
      boolean costs,
      int looseQty,
      int paidQty,
      boolean loosePaid) {
    return new BatchView(
        batchNo,
        expiry,
        qty,
        costs ? StockRules.money(rate) : null,
        StockRules.money(mrp),
        gst,
        looseQty,
        paidQty,
        loosePaid);
  }

  private RackPage rackPage(UUID pharmacyId, String page, String size) {
    PageQuery query = check(() -> StockRules.page(page, size));
    Page<Rack> result =
        racks.findByPharmacyIdOrderByCodeAsc(
            pharmacyId, PageRequest.of(query.page() - 1, query.size()));
    List<String> codes = new ArrayList<>();
    for (Rack rack : result.getContent()) {
      codes.add(rack.getCode());
    }
    List<RackProduct> placed = new ArrayList<>();
    if (!codes.isEmpty()) {
      for (InventoryProduct product : products.findOnRacks(pharmacyId, codes)) {
        placed.add(new RackProduct(product.getProductId(), product.getName(), product.getRack()));
      }
    }
    return new RackPage(codes, placed, query.page(), query.size(), result.getTotalElements());
  }

  private StatsView stats(
      UUID pharmacyId,
      List<Distributor> supplierRows,
      List<Purchase> bought,
      List<PurchaseReturn> sent) {
    BigDecimal purchaseTotal = BigDecimal.ZERO;
    int purchaseCount = 0;
    for (Purchase purchase : bought) {
      if (thisMonth(purchase.getRecordedAt())) {
        purchaseCount++;
        purchaseTotal = purchaseTotal.add(purchase.getTotal());
      }
    }
    BigDecimal returnTotal = BigDecimal.ZERO;
    int returnCount = 0;
    for (PurchaseReturn row : sent) {
      if (thisMonth(row.getRecordedAt())) {
        returnCount++;
        returnTotal = returnTotal.add(row.getTotal());
      }
    }
    Map<UUID, List<DistributorRules.Line>> lines = new HashMap<>();
    for (DistributorTransaction entry : transactions.findByPharmacyId(pharmacyId)) {
      lines
          .computeIfAbsent(entry.getDistributorId(), id -> new ArrayList<>())
          .add(new DistributorRules.Line(entry.getType(), entry.getAmountRupees()));
    }
    long outstanding = 0;
    for (Distributor distributor : supplierRows) {
      outstanding +=
          DistributorRules.outstanding(
              distributor.draft().openingBalanceRupees(),
              lines.getOrDefault(distributor.getId(), List.of()));
    }
    return new StatsView(
        StockRules.money(purchaseTotal),
        purchaseCount,
        StockRules.fit(outstanding),
        StockRules.money(returnTotal),
        returnCount);
  }

  private boolean thisMonth(Instant recordedAt) {
    LocalDate day = clock.date(recordedAt);
    YearMonth month = clock.month();
    return !day.isBefore(month.atDay(1)) && day.isBefore(month.plusMonths(1).atDay(1));
  }

  private List<ProductView> inventoryViews(
      UUID pharmacyId, String q, String filter, boolean costs) {
    List<InventoryProduct> rows = products.findByPharmacyId(pharmacyId);
    Map<String, List<BatchFact>> grouped = new HashMap<>();
    for (BatchFact fact : batches.facts(pharmacyId)) {
      grouped.computeIfAbsent(fact.productId(), id -> new ArrayList<>()).add(fact);
    }
    YearMonth month = clock.month();
    List<InventoryProduct> matched = new ArrayList<>();
    for (InventoryProduct product : rows) {
      List<BatchFact> facts = grouped.getOrDefault(product.getProductId(), List.of());
      Shelf shelf = StockRules.shelf(facts, product.getReorderLevel(), month);
      if (!hit(product, facts, q)) {
        continue;
      }
      if (!StockRules.listed(
          filter, shelf.units(), product.getReorderLevel(), shelf.expiring(), shelf.expired())) {
        continue;
      }
      matched.add(product);
    }
    matched.sort(
        Comparator.comparing(
                (InventoryProduct product) -> StockRules.exact(product.getProductId(), q) ? 0 : 1)
            .thenComparing(product -> product.getName().toLowerCase(Locale.ROOT))
            .thenComparing(InventoryProduct::getProductId));
    List<ProductView> visible = new ArrayList<>();
    for (InventoryProduct product : matched) {
      visible.add(
          productFromFacts(
              product, grouped.getOrDefault(product.getProductId(), List.of()), costs));
    }
    return visible;
  }

  private static List<BatchView> held(List<BatchView> batches) {
    List<BatchView> rows = new ArrayList<>();
    for (BatchView batch : batches) {
      if (batch.qty() > 0 || batch.looseQty() > 0) {
        rows.add(batch);
      }
    }
    return rows;
  }

  private static boolean rackHit(ProductView product, String needle) {
    String haystack =
        (product.name()
                + " "
                + (product.composition() == null ? "" : product.composition())
                + " "
                + (product.marketer() == null ? "" : product.marketer()))
            .toLowerCase(Locale.ROOT);
    if (haystack.contains(needle)) {
      return true;
    }
    String rack = product.rack() == null ? "" : product.rack().toLowerCase(Locale.ROOT);
    String alt = product.rackAlt() == null ? "" : product.rackAlt().toLowerCase(Locale.ROOT);
    return rack.contains(needle) || alt.contains(needle);
  }

  private static BatchView emptyBatch() {
    return new BatchView("", "", 0, "", "", 0, 0, 0, false);
  }

  private static int monthIndex(String expiry) {
    String[] parts = expiry.split("-");
    if (parts.length < 2) {
      return 0;
    }
    try {
      return Integer.parseInt(parts[0]) * 12 + Integer.parseInt(parts[1]);
    } catch (NumberFormatException ex) {
      return 0;
    }
  }

  private static BigDecimal decimal(String raw) {
    if (raw.isBlank()) {
      return null;
    }
    return new BigDecimal(raw);
  }

  private static boolean hit(InventoryProduct product, List<BatchFact> facts, String q) {
    if (StockRules.textHit(
        q,
        product.getName(),
        product.getComposition(),
        product.getMarketer(),
        product.getProductId(),
        product.getRack(),
        product.getRackAlt())) {
      return true;
    }
    for (BatchFact fact : facts) {
      if (StockRules.textHit(q, fact.batchNo())) {
        return true;
      }
    }
    return false;
  }

  private Set<UUID> allowedPurchases(UUID pharmacyId, String productId) {
    String id = blank(productId);
    if (id == null) {
      return null;
    }
    return new HashSet<>(purchaseLines.purchaseIds(pharmacyId, id));
  }

  private Map<UUID, List<PurchaseLine>> linesByPurchase(Collection<UUID> purchaseIds) {
    Map<UUID, List<PurchaseLine>> grouped = new HashMap<>();
    for (PurchaseLine line : purchaseLines.findByPurchaseIdIn(purchaseIds)) {
      grouped.computeIfAbsent(line.getPurchaseId(), id -> new ArrayList<>()).add(line);
    }
    for (List<PurchaseLine> group : grouped.values()) {
      group.sort(Comparator.comparingInt(PurchaseLine::getPosition));
    }
    return grouped;
  }

  private Map<Integer, int[]> returned(UUID purchaseId) {
    return returnedByPurchase(List.of(purchaseId)).getOrDefault(purchaseId, Map.of());
  }

  private Map<Integer, List<Integer>> priorPaid(UUID purchaseId) {
    List<PurchaseReturn> rows = new ArrayList<>(returns.findByPurchaseIdIn(List.of(purchaseId)));
    rows.sort(
        Comparator.comparing(PurchaseReturn::getRecordedAt).thenComparing(PurchaseReturn::getCode));
    Map<Integer, List<Integer>> takes = new HashMap<>();
    if (rows.isEmpty()) {
      return takes;
    }
    Map<UUID, List<PurchaseReturnLine>> lines = new HashMap<>();
    for (PurchaseReturnLine line :
        returnLines.findByReturnIdIn(rows.stream().map(PurchaseReturn::getId).toList())) {
      lines.computeIfAbsent(line.getReturnId(), id -> new ArrayList<>()).add(line);
    }
    for (PurchaseReturn row : rows) {
      for (PurchaseReturnLine line : lines.getOrDefault(row.getId(), List.of())) {
        if (line.getQty() > 0) {
          takes
              .computeIfAbsent(line.getPosition(), position -> new ArrayList<>())
              .add(line.getQty());
        }
      }
    }
    return takes;
  }

  private Map<UUID, Map<Integer, int[]>> returnedByPurchase(Collection<UUID> purchaseIds) {
    Map<UUID, Map<Integer, int[]>> totals = new HashMap<>();
    List<PurchaseReturn> rows = returns.findByPurchaseIdIn(purchaseIds);
    if (rows.isEmpty()) {
      return totals;
    }
    Map<UUID, UUID> returnToPurchase = new HashMap<>();
    List<UUID> returnIds = new ArrayList<>();
    for (PurchaseReturn row : rows) {
      returnToPurchase.put(row.getId(), row.getPurchaseId());
      returnIds.add(row.getId());
    }
    for (PurchaseReturnLine line : returnLines.findByReturnIdIn(returnIds)) {
      int[] bucket =
          totals
              .computeIfAbsent(returnToPurchase.get(line.getReturnId()), id -> new HashMap<>())
              .computeIfAbsent(line.getPosition(), position -> new int[2]);
      bucket[0] += line.getQty();
      bucket[1] += line.getFreeQty();
    }
    return totals;
  }

  private static Set<String> productIds(Map<UUID, List<PurchaseLine>> lines) {
    Set<String> ids = new HashSet<>();
    for (List<PurchaseLine> group : lines.values()) {
      for (PurchaseLine line : group) {
        ids.add(line.getProductId());
      }
    }
    return ids;
  }

  private Map<String, InventoryProduct> loadProducts(UUID pharmacyId, Set<String> productIds) {
    if (productIds.isEmpty()) {
      return Map.of();
    }
    return indexProducts(products.findByPharmacyIdAndProductIdIn(pharmacyId, productIds));
  }

  private Map<String, InventoryBatch> loadBatches(UUID pharmacyId, Set<String> productIds) {
    if (productIds.isEmpty()) {
      return Map.of();
    }
    return indexBatches(batches.findByPharmacyIdAndProductIdIn(pharmacyId, productIds));
  }

  private static Map<String, InventoryProduct> indexProducts(List<InventoryProduct> rows) {
    Map<String, InventoryProduct> indexed = new HashMap<>();
    for (InventoryProduct row : rows) {
      indexed.put(row.getProductId(), row);
    }
    return indexed;
  }

  private static Map<String, InventoryBatch> indexBatches(List<InventoryBatch> rows) {
    Map<String, InventoryBatch> indexed = new HashMap<>();
    for (InventoryBatch row : rows) {
      indexed.put(StockRules.batchKey(row.getProductId(), row.getBatchNo()), row);
    }
    return indexed;
  }

  private static String productName(Map<String, InventoryProduct> shelf, String productId) {
    InventoryProduct product = shelf.get(productId);
    if (product == null) {
      return productId;
    }
    return product.getName();
  }

  private static int onHand(Map<String, InventoryBatch> stock, String productId, String batchNo) {
    InventoryBatch batch = stock.get(StockRules.batchKey(productId, batchNo));
    if (batch == null) {
      return 0;
    }
    return batch.getQty();
  }

  private InventoryProduct findProduct(UUID pharmacyId, String productId) {
    return products
        .findByPharmacyIdAndProductId(pharmacyId, productId)
        .orElseThrow(() -> ApiException.notFound(StockRules.PRODUCT_MISSING));
  }

  private static Map<String, String> names(List<Distributor> rows) {
    Map<String, String> names = new HashMap<>();
    for (Distributor distributor : rows) {
      names.put(distributor.getCode(), distributor.draft().name());
    }
    return names;
  }

  private static String blank(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private <T> T catalog(UUID pharmacyId, Supplier<T> call) {
    try {
      return call.get();
    } catch (ApiException ex) {
      if (ex.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
        log.error("catalog failed pharmacyId={} requestId={}", pharmacyId, MDC.get("request_id"));
      }
      throw ex;
    }
  }

  private Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private Principal openAny(List<String> keys, String denied) {
    Principal actor = CurrentPrincipal.require();
    for (String key : keys) {
      if (AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
        return actor;
      }
    }
    throw ApiException.forbidden(denied);
  }

  private Pharmacy pharmacy(UUID pharmacyId, boolean lock) {
    Optional<Pharmacy> row =
        lock ? pharmacies.lockById(pharmacyId) : pharmacies.findById(pharmacyId);
    if (row.isEmpty()) {
      throw ApiException.notFound(StockRules.PHARMACY_MISSING);
    }
    return row.get();
  }

  private static Object value(JsonNode body, String key) {
    Map<String, Object> fields = fields(body);
    if (fields == null) {
      return null;
    }
    return fields.get(key);
  }

  static Map<String, Object> fields(JsonNode body) {
    if (body == null || !body.isObject()) {
      return null;
    }
    Map<String, Object> values = new LinkedHashMap<>();
    body.properties().forEach(entry -> values.put(entry.getKey(), json(entry.getValue())));
    return values;
  }

  private static Object json(JsonNode node) {
    if (node.isNull()) {
      return null;
    }
    if (node.isObject()) {
      Map<String, Object> values = new LinkedHashMap<>();
      node.properties().forEach(entry -> values.put(entry.getKey(), json(entry.getValue())));
      return values;
    }
    if (node.isArray()) {
      List<Object> values = new ArrayList<>();
      node.forEach(child -> values.add(json(child)));
      return values;
    }
    if (node.isNumber()) {
      return node.decimalValue();
    }
    if (node.isBoolean()) {
      return node.booleanValue();
    }
    return node.asText();
  }

  static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (StockRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    } catch (StockRules.Conflict conflict) {
      throw ApiException.conflict(conflict.getMessage());
    }
  }

  /** Suppliers start their numbers again on 1 April. */
  private boolean invoiceUsed(UUID pharmacyId, PurchaseDraft draft) {
    LocalDate april = draft.invoiceDate().minusMonths(3).withDayOfYear(1).plusMonths(3);
    return purchases.existsByPharmacyIdAndDistributorCodeAndInvoiceNoAndInvoiceDateBetween(
        pharmacyId,
        draft.distributorCode(),
        draft.invoiceNo(),
        april,
        april.plusYears(1).minusDays(1));
  }
}
