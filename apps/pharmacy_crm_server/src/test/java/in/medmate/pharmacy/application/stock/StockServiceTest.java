package in.medmate.pharmacy.application.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.application.distributors.DistributorLedger;
import in.medmate.pharmacy.application.distributors.DistributorLedger.LedgerEntry;
import in.medmate.pharmacy.application.stock.StockService.DocumentView;
import in.medmate.pharmacy.application.stock.StockService.InventoryPage;
import in.medmate.pharmacy.application.stock.StockService.ProductView;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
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
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

class StockServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-13T20:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final PurchaseRepository purchases = org.mockito.Mockito.mock(PurchaseRepository.class);
  private final PurchaseLineRepository purchaseLines =
      org.mockito.Mockito.mock(PurchaseLineRepository.class);
  private final PurchaseReturnRepository returns =
      org.mockito.Mockito.mock(PurchaseReturnRepository.class);
  private final PurchaseReturnLineRepository returnLines =
      org.mockito.Mockito.mock(PurchaseReturnLineRepository.class);
  private final InventoryProductRepository products =
      org.mockito.Mockito.mock(InventoryProductRepository.class);
  private final InventoryBatchRepository batches =
      org.mockito.Mockito.mock(InventoryBatchRepository.class);
  private final InventoryMovementRepository movements =
      org.mockito.Mockito.mock(InventoryMovementRepository.class);
  private final RackRepository racks = org.mockito.Mockito.mock(RackRepository.class);
  private final DistributorRepository distributors =
      org.mockito.Mockito.mock(DistributorRepository.class);
  private final DistributorTransactionRepository transactions =
      org.mockito.Mockito.mock(DistributorTransactionRepository.class);
  private final PharmacyRepository pharmacies = org.mockito.Mockito.mock(PharmacyRepository.class);
  private final DistributorLedger ledger = org.mockito.Mockito.mock(DistributorLedger.class);
  private final CatalogSearchService catalogSearch =
      org.mockito.Mockito.mock(CatalogSearchService.class);
  private final CatalogProductService catalogProducts =
      org.mockito.Mockito.mock(CatalogProductService.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final StockService service =
      new StockService(
          purchases,
          purchaseLines,
          returns,
          returnLines,
          products,
          batches,
          movements,
          racks,
          distributors,
          transactions,
          pharmacies,
          ledger,
          catalogSearch,
          catalogProducts,
          clock);

  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final List<Purchase> purchaseRows = new ArrayList<>();
  private final List<PurchaseLine> lineRows = new ArrayList<>();
  private final List<PurchaseReturn> returnRows = new ArrayList<>();
  private final List<PurchaseReturnLine> returnLineRows = new ArrayList<>();
  private final List<InventoryProduct> productRows = new ArrayList<>();
  private final List<InventoryBatch> batchRows = new ArrayList<>();
  private final List<InventoryMovement> movementRows = new ArrayList<>();
  private final List<Rack> rackRows = new ArrayList<>();
  private final List<Distributor> distributorRows = new ArrayList<>();
  private final List<DistributorTransaction> transactionRows = new ArrayList<>();

  @BeforeEach
  void memory() {
    Pharmacy pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(purchases.saveAndFlush(any()))
        .thenAnswer(invocation -> keep(purchaseRows, invocation.getArgument(0)));
    when(purchases.findByPharmacyId(pharmacyId))
        .thenAnswer(invocation -> List.copyOf(purchaseRows));
    when(purchases.findByPharmacyIdAndCode(any(), anyString()))
        .thenAnswer(
            invocation ->
                purchaseRows.stream()
                    .filter(row -> row.getCode().equals(invocation.getArgument(1)))
                    .findFirst());
    when(purchases.findByPharmacyIdAndIdIn(any(), any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(1);
              return purchaseRows.stream().filter(row -> ids.contains(row.getId())).toList();
            });
    when(purchases.papers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any(), anyInt(), anyLong()))
        .thenAnswer(invocation -> purchasePapers(invocation, true));
    when(purchases.countPapers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any()))
        .thenAnswer(invocation -> (long) purchasePapers(invocation, false).size());
    when(purchases.existsByPharmacyIdAndDistributorCodeAndInvoiceNoAndInvoiceDateBetween(
            any(), anyString(), anyString(), any(), any()))
        .thenAnswer(
            invocation ->
                purchaseRows.stream()
                    .anyMatch(
                        row ->
                            row.getDistributorCode().equals(invocation.getArgument(1))
                                && row.getInvoiceNo().equals(invocation.getArgument(2))));
    when(purchases.codeNumbers(pharmacyId))
        .thenAnswer(
            invocation ->
                purchaseRows.stream()
                    .map(row -> Integer.parseInt(row.getCode().substring(4)))
                    .toList());
    when(purchaseLines.saveAll(any()))
        .thenAnswer(
            invocation -> {
              Iterable<PurchaseLine> rows = invocation.getArgument(0);
              rows.forEach(lineRows::add);
              return rows;
            });
    when(purchaseLines.findByPurchaseIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return lineRows.stream().filter(row -> ids.contains(row.getPurchaseId())).toList();
            });
    when(purchaseLines.findByPurchaseIdOrderByPositionAsc(any()))
        .thenAnswer(
            invocation ->
                lineRows.stream()
                    .filter(row -> row.getPurchaseId().equals(invocation.getArgument(0)))
                    .sorted(Comparator.comparingInt(PurchaseLine::getPosition))
                    .toList());
    when(purchaseLines.purchaseIds(any(), anyString()))
        .thenAnswer(
            invocation ->
                lineRows.stream()
                    .filter(row -> row.getProductId().equals(invocation.getArgument(1)))
                    .map(PurchaseLine::getPurchaseId)
                    .distinct()
                    .toList());
    when(returns.saveAndFlush(any()))
        .thenAnswer(invocation -> keep(returnRows, invocation.getArgument(0)));
    when(returns.findByPharmacyId(pharmacyId)).thenAnswer(invocation -> List.copyOf(returnRows));
    when(returns.findByPharmacyIdAndCode(any(), anyString()))
        .thenAnswer(
            invocation ->
                returnRows.stream()
                    .filter(row -> row.getCode().equals(invocation.getArgument(1)))
                    .findFirst());
    when(returns.findByPurchaseIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return returnRows.stream().filter(row -> ids.contains(row.getPurchaseId())).toList();
            });
    when(returns.findByPharmacyIdAndIdIn(any(), any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(1);
              return returnRows.stream().filter(row -> ids.contains(row.getId())).toList();
            });
    when(returns.codeNumbers(pharmacyId))
        .thenAnswer(
            invocation ->
                returnRows.stream()
                    .map(row -> Integer.parseInt(row.getCode().substring(4)))
                    .toList());
    when(returnLines.save(any()))
        .thenAnswer(invocation -> keep(returnLineRows, invocation.getArgument(0)));
    when(returnLines.findByReturnIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return returnLineRows.stream()
                  .filter(row -> ids.contains(row.getReturnId()))
                  .toList();
            });
    when(products.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              InventoryProduct row = invocation.getArgument(0);
              productRows.removeIf(saved -> saved.getProductId().equals(row.getProductId()));
              productRows.add(row);
              return row;
            });
    when(products.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(products.findByPharmacyId(pharmacyId)).thenAnswer(invocation -> List.copyOf(productRows));
    when(products.findByPharmacyIdAndProductId(any(), anyString()))
        .thenAnswer(
            invocation ->
                productRows.stream()
                    .filter(row -> row.getProductId().equals(invocation.getArgument(1)))
                    .findFirst());
    when(products.findByPharmacyIdAndProductIdIn(any(), any()))
        .thenAnswer(
            invocation -> {
              Collection<String> ids = invocation.getArgument(1);
              return productRows.stream().filter(row -> ids.contains(row.getProductId())).toList();
            });
    when(batches.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              InventoryBatch row = invocation.getArgument(0);
              batchRows.removeIf(
                  saved ->
                      saved.getProductId().equals(row.getProductId())
                          && saved.getBatchNo().equals(row.getBatchNo()));
              batchRows.add(row);
              return row;
            });
    when(batches.findByPharmacyIdAndProductIdIn(any(), any()))
        .thenAnswer(
            invocation -> {
              Collection<String> ids = invocation.getArgument(1);
              return batchRows.stream().filter(row -> ids.contains(row.getProductId())).toList();
            });
    when(batches.findByPharmacyIdAndProductIdOrderByBatchNoAsc(any(), anyString()))
        .thenAnswer(
            invocation ->
                batchRows.stream()
                    .filter(row -> row.getProductId().equals(invocation.getArgument(1)))
                    .sorted(Comparator.comparing(InventoryBatch::getBatchNo))
                    .toList());
    when(batches.facts(pharmacyId))
        .thenAnswer(
            invocation ->
                batchRows.stream()
                    .map(
                        row ->
                            new BatchFact(
                                row.getProductId(),
                                row.getBatchNo(),
                                row.getExpiry(),
                                row.getQty(),
                                row.getPaidQty(),
                                row.getRate(),
                                row.getMrp(),
                                row.getGst(),
                                false,
                                null,
                                row.getLooseQty(),
                                row.isLoosePaid()))
                    .toList());
    when(movements.save(any()))
        .thenAnswer(invocation -> keep(movementRows, invocation.getArgument(0)));
    when(racks.saveAndFlush(any()))
        .thenAnswer(invocation -> keep(rackRows, invocation.getArgument(0)));
    when(racks.existsByPharmacyIdAndCode(any(), anyString()))
        .thenAnswer(
            invocation ->
                rackRows.stream().anyMatch(row -> row.getCode().equals(invocation.getArgument(1))));
    when(racks.findByPharmacyIdOrderByCodeAsc(any(), any()))
        .thenAnswer(
            invocation -> {
              Pageable pageable = invocation.getArgument(1);
              List<Rack> sorted =
                  rackRows.stream().sorted(Comparator.comparing(Rack::getCode)).toList();
              int start = (int) Math.min(pageable.getOffset(), sorted.size());
              int end = (int) Math.min((long) start + pageable.getPageSize(), sorted.size());
              return new PageImpl<>(sorted.subList(start, end), pageable, sorted.size());
            });
    when(distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId))
        .thenAnswer(invocation -> List.copyOf(distributorRows));
    when(distributors.findByPharmacyIdAndCode(any(), anyString()))
        .thenAnswer(
            invocation ->
                distributorRows.stream()
                    .filter(row -> row.getCode().equals(invocation.getArgument(1)))
                    .findFirst());
    when(transactions.findByPharmacyId(pharmacyId))
        .thenAnswer(invocation -> List.copyOf(transactionRows));
    when(catalogProducts.many(any()))
        .thenReturn(new PublicProducts(List.of(drug("DR100")), List.of(), List.of()));
    when(catalogSearch.search(any(), any())).thenReturn(new SearchResult(List.of(), List.of()));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void purchasePostsTheLedgerAndValuesFreeUnitsAtZero() throws Exception {
    owner();
    distributor(true, true);
    DocumentView created = service.createPurchase(purchase("INV-1", "10.50", 2, 1, 0)).purchase();
    assertThat(created.id()).isEqualTo("PUR-001");
    assertThat(created.type()).isEqualTo("purchase");
    assertThat(created.purchaseId()).isNull();
    assertThat(created.distributorId()).isEqualTo("DST-001");
    assertThat(created.distributorName()).isEqualTo("North Wind");
    assertThat(created.ledgerAmount()).isEqualTo(21);
    assertThat(created.taxable()).isEqualTo("21.00");
    assertThat(created.units()).isEqualTo(3);
    assertThat(created.lines()).hasSize(1);
    assertThat(created.lines().get(0).onHand()).isEqualTo(3);
    assertThat(created.lines().get(0).freeQty()).isEqualTo(1);
    assertThat(created.lines().get(0).name()).isEqualTo("Para");
    assertThat(batchRows.get(0).getPaidQty()).isEqualTo(2);
    assertThat(batchRows.get(0).getQty()).isEqualTo(3);
    assertThat(productRows.get(0).getReorderLevel()).isEqualTo(20);
    assertThat(productRows.get(0).isSellLoose()).isTrue();
    assertThat(productRows.get(0).getUnitsPerPack()).isEqualTo(10);
    assertThat(productRows.get(0).getPackagingType()).isEqualTo("Strip");
    assertThat(movementRows).hasSize(1);
    assertThat(movementRows.get(0).getKind()).isEqualTo(StockRules.PURCHASE_KIND);
    assertThat(movementRows.get(0).getRate()).isEqualByComparingTo("10.50");
    assertThat(movementRows.get(0).getFreeQty()).isEqualTo(1);
    ArgumentCaptor<LedgerEntry> posted = ArgumentCaptor.forClass(LedgerEntry.class);
    verify(ledger).post(posted.capture());
    assertThat(posted.getValue().type()).isEqualTo("purchase");
    assertThat(posted.getValue().amountRupees()).isEqualTo(21);
    assertThat(posted.getValue().reference()).isEqualTo("PUR-001");
    assertThat(posted.getValue().note()).isEqualTo("INV-1");
    assertThat(posted.getValue().distributorCode()).isEqualTo("DST-001");

    transactionRows.add(
        DistributorTransaction.create(
            pharmacyId,
            distributorRows.get(0).getId(),
            1,
            "purchase",
            21,
            "PUR-001",
            "INV-1",
            null,
            null,
            accountId,
            NOW));
    purchaseRows.add(
        Purchase.create(
            pharmacyId,
            9,
            StockRules.purchase(
                java.util.Map.of(
                    "distributorId",
                    "DST-001",
                    "invoiceNo",
                    "OLD",
                    "invoiceDate",
                    "2020-01-01",
                    "lines",
                    java.util.List.of(
                        java.util.Map.of(
                            "productId",
                            "DR100",
                            "batchNo",
                            "OLD",
                            "expiry",
                            "2027-06",
                            "qty",
                            new BigDecimal("1"),
                            "freeQty",
                            new BigDecimal("0"),
                            "rate",
                            "1.00",
                            "mrp",
                            "1.00",
                            "gst",
                            new BigDecimal("0")))),
                LocalDate.of(2020, 1, 1)),
            accountId,
            Instant.parse("2020-01-01T00:00:00Z")));
    purchaseRows.add(
        Purchase.create(
            pharmacyId,
            8,
            StockRules.purchase(
                java.util.Map.of(
                    "distributorId",
                    "DST-001",
                    "invoiceNo",
                    "LATER",
                    "invoiceDate",
                    "2026-12-15",
                    "lines",
                    java.util.List.of(
                        java.util.Map.of(
                            "productId",
                            "DR100",
                            "batchNo",
                            "LATER",
                            "expiry",
                            "2027-06",
                            "qty",
                            new BigDecimal("1"),
                            "freeQty",
                            new BigDecimal("0"),
                            "rate",
                            "1.00",
                            "mrp",
                            "1.00",
                            "gst",
                            new BigDecimal("0")))),
                LocalDate.of(2026, 12, 15)),
            accountId,
            Instant.parse("2026-12-15T00:00:00Z")));
    returnRows.add(
        PurchaseReturn.create(
            pharmacyId,
            7,
            purchaseRows.get(0),
            new StockRules.Bill(
                purchaseRows.get(0).getTaxable(),
                purchaseRows.get(0).getGst(),
                purchaseRows.get(0).getTotal(),
                purchaseRows.get(0).getLedgerAmount()),
            accountId,
            Instant.parse("2020-01-02T00:00:00Z"),
            "Damaged"));
    var page = service.listPurchases(null, null, null, null, null, null, null);
    when(purchases.papers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any(), anyInt(), anyLong()))
        .thenReturn(null);
    assertThat(service.listPurchases(null, null, null, null, null, null, null).purchases())
        .isEmpty();
    when(purchases.papers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any(), anyInt(), anyLong()))
        .thenAnswer(invocation -> purchasePapers(invocation, true));
    assertThat(page.total()).isEqualTo(4);
    assertThat(page.stats().returnCount()).isZero();
    assertThat(page.stats().purchasesThisMonth()).isEqualTo("21.00");
    assertThat(page.stats().purchaseCount()).isEqualTo(1);
    assertThat(page.stats().outstanding()).isEqualTo(21);
    assertThat(page.purchases()).extracting(DocumentView::id).contains("PUR-001");

    InventoryPage shelf = service.listInventory(null, null, null, null);
    assertThat(shelf.summary().cost()).isEqualTo("21.00");
    assertThat(shelf.summary().lowCount()).isEqualTo(1);
    assertThat(shelf.summary().outCount()).isZero();
    assertThat(shelf.summary().expiringCount()).isEqualTo(1);
    assertThat(shelf.products().get(0).batches().get(0).rate()).isEqualTo("10.50");
    assertThat(service.listInventory("1", "25", "b1", "low").products()).hasSize(1);
    assertThat(service.listInventory(null, null, "missing", "all").products()).isEmpty();
    assertThat(service.listInventory(null, null, null, "out").products()).isEmpty();
    staff(StockRules.BILLING_READ);
    assertThat(
            service.listInventory(null, null, null, null).products().get(0).batches().get(0).rate())
        .isNull();
    assertThat(service.listInventory(null, null, null, null).summary().cost()).isNull();
    assertThat(service.listInventory(null, null, null, null).summary().expiringCost()).isNull();
    assertThat(service.listInventory(null, null, null, null).summary().retail()).isEqualTo("54.00");
    staff(StockRules.OFFERS_READ);
    assertThat(service.listInventory(null, null, "para", "expiring").products()).hasSize(1);
    owner();
    ProductView detail = service.getInventory("DR100").product();
    assertThat(detail.batches()).hasSize(1);
    assertThat(detail.batches().get(0).rate()).isEqualTo("10.50");
    verify(batches).findByPharmacyIdAndProductIdOrderByBatchNoAsc(pharmacyId, "DR100");
    assertThat(service.getPurchase("PUR-009").purchase().lines()).isEmpty();
    productRows.add(
        InventoryProduct.create(
            pharmacyId, "OTHER", "xDR100x", null, null, null, null, null, false, 20));
    assertThat(service.listInventory(null, null, "DR100", "all").products()).hasSize(2);
    assertThat(service.listInventory(null, null, null, "all").products()).hasSize(2);
    productRows.clear();
    batchRows.clear();
    DocumentView bare = service.getPurchase("PUR-001").purchase();
    assertThat(bare.lines().get(0).name()).isEqualTo("DR100");
    assertThat(bare.lines().get(0).onHand()).isZero();
  }

  @Test
  void aMismatchedSecondReceiptIsRejectedAndAMatchOnlyAddsQuantity() throws Exception {
    owner();
    distributor(true, true);
    service.createPurchase(purchase("INV-1", "10.50", 2, 0, 0));
    service.reorder("DR100", JSON.readTree("{\"reorderLevel\":5}"));
    assertThatThrownBy(() -> service.reorder("DR100", null))
        .hasMessage("Reorder level must be zero or more");
    batchRows.get(0).correct(null, null, new BigDecimal("17.00"), null);
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-2", "11.00", 1, 0, 0)))
        .isInstanceOf(ApiException.class)
        .hasMessage(StockRules.BATCH_TERMS);
    batchRows.get(0).correct(null, null, new BigDecimal("18.00"), null);
    assertThat(batchRows.get(0).getQty()).isEqualTo(2);
    assertThat(batchRows.get(0).getRate()).isEqualByComparingTo("10.50");
    batchRows.get(0).sellParts(0, 1, true, 10);
    DocumentView second = service.createPurchase(purchase("INV-3", "10.50", 1, 1, 0)).purchase();
    assertThat(second.id()).isEqualTo("PUR-002");
    assertThat(batchRows.get(0).getQty()).isEqualTo(3);
    assertThat(batchRows.get(0).getPaidQty()).isEqualTo(2);
    assertThat(batchRows.get(0).getLooseQty()).isEqualTo(9);
    assertThat(productRows.get(0).getUnitsPerPack()).isEqualTo(10);
    assertThat(service.getInventory("DR100").product().unitsPerPack()).isEqualTo(10);
    when(catalogProducts.many(any()))
        .thenReturn(
            new PublicProducts(List.of(drug("DR100"), drug("DR200")), List.of(), List.of()));
    service.createPurchase(
        JSON.readTree(
            "{\"distributorId\":\"DST-001\",\"invoiceNo\":\"INV-5\",\"invoiceDate\":\"2026-11-14\",\"lines\":["
                + "{\"productId\":\"DR200\",\"batchNo\":\"B2\",\"expiry\":\"2026-11\",\"qty\":1,\"freeQty\":0,\"rate\":10.50,\"mrp\":\"18.00\",\"gst\":0}]}"));
    service.createPurchase(
        JSON.readTree(
            "{\"distributorId\":\"DST-001\",\"invoiceNo\":\"INV-4\",\"invoiceDate\":\"2026-11-14\",\"lines\":["
                + "{\"productId\":\"DR100\",\"batchNo\":\"B1\",\"expiry\":\"2026-11\",\"qty\":1,\"freeQty\":0,\"rate\":10.50,\"mrp\":\"18.00\",\"gst\":0},"
                + "{\"productId\":\"DR200\",\"batchNo\":\"B2\",\"expiry\":\"2026-11\",\"qty\":1,\"freeQty\":0,\"rate\":10.50,\"mrp\":\"18.00\",\"gst\":0}]}"));
    assertThat(productRows.get(0).getReorderLevel()).isEqualTo(5);
    assertThat(service.getPurchase("PUR-001").purchase().lines().get(0).returnedQty()).isZero();
  }

  @Test
  void aReturnPostsWhenItIsAtLeastARupeeAndRefusesANegativeBatch() throws Exception {
    owner();
    distributor(true, true);
    service.createPurchase(purchase("INV-1", "10.50", 2, 1, 0));
    assertThatThrownBy(
            () ->
                service.returnPurchase(
                    "PUR-001",
                    null,
                    JSON.readTree(
                        "{\"reason\":\"Damaged\",\"lines\":[{\"position\":1,\"qty\":9,\"freeQty\":0}]}")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Return is more than the quantity received");
    assertThat(batchRows.get(0).getQty()).isEqualTo(3);
    DocumentView sent =
        service
            .returnPurchase(
                "PUR-001",
                null,
                JSON.readTree(
                    "{\"reason\":\"Damaged\",\"lines\":[{\"position\":1,\"qty\":1,\"freeQty\":0}]}"))
            .purchase();
    returnLineRows.add(
        PurchaseReturnLine.create(
            pharmacyId, returnRows.get(0).getId(), new StockRules.Asked(1, 0, 0)));
    service.returnPurchase(
        "PUR-001",
        null,
        JSON.readTree(
            "{\"reason\":\"Expired\",\"lines\":[{\"position\":1,\"qty\":1,\"freeQty\":0,\"reason\":\"Near expiry\"}]}"));
    assertThat(sent.type()).isEqualTo("return");
    assertThat(sent.reason()).isEqualTo("Damaged");
    assertThat(sent.lines().get(0).reason()).isEqualTo("Damaged");
    assertThat(sent.id()).isEqualTo("RET-001");
    assertThat(sent.purchaseId()).isEqualTo("PUR-001");
    assertThat(sent.ledgerAmount()).isEqualTo(11);
    assertThat(batchRows.get(0).getQty()).isEqualTo(1);
    assertThat(batchRows.get(0).getPaidQty()).isZero();
    assertThat(movementRows.get(1).getKind()).isEqualTo(StockRules.RETURN_KIND);
    assertThat(movementRows.get(1).getDocumentCode()).isEqualTo("RET-001");
    ArgumentCaptor<LedgerEntry> posted = ArgumentCaptor.forClass(LedgerEntry.class);
    verify(ledger, org.mockito.Mockito.atLeastOnce()).post(posted.capture());
    assertThat(posted.getAllValues().get(1).type()).isEqualTo("return");
    assertThat(posted.getAllValues().get(1).amountRupees()).isEqualTo(11);
    assertThat(posted.getAllValues().get(1).note()).isEqualTo("PUR-001");
    assertThat(service.getPurchase("RET-001").purchase().lines().get(0).onHand()).isEqualTo(1);
    assertThat(service.getPurchase("PUR-001").purchase().lines().get(0).returnedQty()).isEqualTo(2);
    assertThat(
            service.listPurchases(null, null, null, "2026-12-01", "2026-12-02", null, null).total())
        .isZero();
    assertThat(service.listPurchases(null, null, null, null, null, null, "NO-SUCH").total())
        .isZero();
    returnLineRows.add(
        PurchaseReturnLine.create(
            pharmacyId, returnRows.get(0).getId(), new StockRules.Asked(9, 1, 0)));
    assertThatThrownBy(() -> service.getPurchase("RET-001")).hasMessage("Purchase was not found");
    returnLineRows.remove(returnLineRows.size() - 1);
    assertThat(service.listPurchases("2", "25", null, null, null, null, null).purchases())
        .isEmpty();
    assertThat(service.listInventory(null, null, null, "expired").total()).isZero();
    owner();
    Purchase headerOnly =
        Purchase.create(
            pharmacyId,
            6,
            StockRules.purchase(
                java.util.Map.of(
                    "distributorId",
                    "DST-001",
                    "invoiceNo",
                    "BARE",
                    "invoiceDate",
                    "2026-11-14",
                    "lines",
                    java.util.List.of(
                        java.util.Map.of(
                            "productId",
                            "DR100",
                            "batchNo",
                            "Z",
                            "expiry",
                            "2027-06",
                            "qty",
                            new BigDecimal("1"),
                            "freeQty",
                            new BigDecimal("0"),
                            "rate",
                            "1",
                            "mrp",
                            "1",
                            "gst",
                            new BigDecimal("0")))),
                clock.today()),
            accountId,
            NOW);
    purchaseRows.add(headerOnly);
    assertThatThrownBy(
            () ->
                service.returnPurchase(
                    headerOnly.getCode(),
                    null,
                    JSON.readTree(
                        "{\"reason\":\"Damaged\",\"lines\":[{\"position\":1,\"qty\":1,\"freeQty\":0}]}")))
        .hasMessage("Return line was not found");
    service.createPurchase(purchase("INV-FREE", "10.50", 0, 1, 0));
    verify(ledger, org.mockito.Mockito.times(3)).post(any());
  }

  @Test
  void catalogAndDistributorFailuresDoNotWriteTheShelf() throws Exception {
    owner();
    assertThatThrownBy(() -> service.createPurchase(null))
        .isInstanceOf(ApiException.class)
        .hasMessage("Distributor is required");
    distributor(false, true);
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Distributor cannot be used for purchases");
    distributorRows.clear();
    distributor(true, false);
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Distributor cannot be used for purchases");
    distributorRows.clear();
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Distributor was not found");
    distributor(true, true);
    doThrow(ApiException.unavailable("down")).when(catalogProducts).many(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    doThrow(ApiException.badRequest("no")).when(catalogProducts).many(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("no");
    doReturn(new PublicProducts(List.of(drug("DR100")), List.of(fmcg("DR100")), List.of()))
        .when(catalogProducts)
        .many(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Product id is ambiguous");
    doReturn(new PublicProducts(List.of(), List.of(), List.of("DR100")))
        .when(catalogProducts)
        .many(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Product was not found");
    doReturn(new PublicProducts(null, null, List.of())).when(catalogProducts).many(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Product was not found");
    doReturn(new PublicProducts(List.of(drug("DR100")), List.of(), List.of()))
        .when(catalogProducts)
        .many(any());
    service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0));
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0)))
        .hasMessage("Invoice number is already used");
    doReturn(false, true)
        .when(purchases)
        .existsByPharmacyIdAndDistributorCodeAndInvoiceNoAndInvoiceDateBetween(
            any(), anyString(), anyString(), any(), any());
    doThrow(new DataIntegrityViolationException("dup")).when(purchases).saveAndFlush(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-2", "10.50", 1, 0, 0)))
        .hasMessage("Invoice number is already used");
    doReturn(false)
        .when(purchases)
        .existsByPharmacyIdAndDistributorCodeAndInvoiceNoAndInvoiceDateBetween(
            any(), anyString(), anyString(), any(), any());
    doThrow(new DataIntegrityViolationException("other")).when(purchases).saveAndFlush(any());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-3", "10.50", 1, 0, 0)))
        .isInstanceOf(DataIntegrityViolationException.class);
    verify(ledger, org.mockito.Mockito.times(1)).post(any());
    assertThat(service.search("para", null).medicines()).isEmpty();
    doReturn(
            new SearchResult(
                List.of(
                    new DrugSummary(
                        "DR100", "Para", null, "GSK", null, null, "25.00", true, "Strip", null,
                        null, null)),
                List.of(
                    new FmcgSummary(
                        "FM1", "Soap", null, null, "Acme", "Soap", null, "10.00", "Bottle", null,
                        null, null))))
        .when(catalogSearch)
        .search(any(), any());
    assertThat(service.search("para", "80").medicines()).hasSize(2);
    doThrow(ApiException.unavailable("down")).when(catalogSearch).search(any(), any());
    assertThatThrownBy(() -> service.search("para", "2"))
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    doReturn(new PublicProducts(List.of(drug("DR100")), List.of(fmcg("FM1")), List.of("MISS")))
        .when(catalogProducts)
        .many(any());
    var validated =
        service.validate(JSON.readTree("{\"ids\":[\"DR100\",\"FM1\",\"MISS\",\"DR100\"]}"));
    assertThat(validated.products()).hasSize(2);
    assertThat(validated.missing()).containsExactly("MISS");
    assertThat(validated.ambiguous()).isEmpty();
  }

  @Test
  void racksHsnAndOnlinePriceStayOnTheProduct() throws Exception {
    owner();
    distributor(true, true);
    service.createPurchase(purchase("INV-1", "10.50", 1, 0, 0));
    assertThat(service.createRack(JSON.readTree("{\"rack\":\"a3-12\"}")).racks())
        .containsExactly("A3-12");
    assertThatThrownBy(() -> service.createRack(JSON.readTree("{\"rack\":\"A3-12\"}")))
        .hasMessage("That rack already exists");
    doReturn(false, true).when(racks).existsByPharmacyIdAndCode(any(), anyString());
    doThrow(new DataIntegrityViolationException("dup")).when(racks).saveAndFlush(any());
    assertThatThrownBy(() -> service.createRack(JSON.readTree("{\"rack\":\"B1\"}")))
        .hasMessage("That rack already exists");
    doReturn(false).when(racks).existsByPharmacyIdAndCode(any(), anyString());
    doThrow(new DataIntegrityViolationException("other")).when(racks).saveAndFlush(any());
    assertThatThrownBy(() -> service.createRack(JSON.readTree("{\"rack\":\"B2\"}")))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(service.listRacks("2", "25").racks()).isEmpty();
    when(products.findOnRacks(any(), any())).thenReturn(List.copyOf(productRows));
    assertThat(service.listRacks(null, null).total()).isEqualTo(1);
    ProductView located = service.location("DR100", JSON.readTree("{\"rack\":\"a1\"}")).product();
    assertThat(located.rack()).isEqualTo("A1");
    assertThat(located.rackAlt()).isNull();
    ProductView cleared =
        service.location("DR100", JSON.readTree("{\"rack\":null,\"rackAlt\":\"c2\"}")).product();
    assertThat(cleared.rack()).isNull();
    assertThat(cleared.rackAlt()).isEqualTo("C2");
    assertThat(service.location("DR100", JSON.readTree("{}")).product().rackAlt()).isEqualTo("C2");
    assertThat(service.location("DR100", null).product().rack()).isNull();
    assertThat(service.bulkLocation(JSON.readTree("{\"ids\":[\"DR100\"],\"rack\":\"b9\"}")).total())
        .isEqualTo(1);
    assertThat(productRows.get(0).getRack()).isEqualTo("B9");
    assertThat(productRows.get(0).getRackAlt()).isEqualTo("C2");
    assertThatThrownBy(
            () ->
                service.bulkLocation(
                    JSON.readTree("{\"ids\":[\"DR100\",\"MISS\"],\"rack\":\"b9\"}")))
        .hasMessage("Product was not found");
    assertThat(service.hsn("DR100", JSON.readTree("{\"hsn\":\"300490\"}")).product().hsn())
        .isEqualTo("300490");
    assertThat(service.hsn("DR100", JSON.readTree("{\"hsn\":\"\"}")).product().hsn()).isNull();
    batchRows.forEach(batch -> batch.correct(null, null, new BigDecimal("120.00"), null));
    assertThatThrownBy(
            () ->
                service.onlinePrice(
                    "DR100", JSON.readTree("{\"onlineMrp\":\"120.01\",\"onlinePrice\":\"99.00\"}")))
        .hasMessage(StockRules.ONLINE_ABOVE_PACK);
    assertThat(
            service
                .onlinePrice(
                    "DR100", JSON.readTree("{\"onlineMrp\":\"120.00\",\"onlinePrice\":\"99.00\"}"))
                .product()
                .onlinePrice())
        .isEqualTo("99.00");
    assertThat(service.getInventory("DR100").product().onlineSellable()).isTrue();
    assertThat(
            service
                .onlineSellable("DR100", JSON.readTree("{\"onlineSellable\":false}"))
                .product()
                .onlineSellable())
        .isFalse();
    assertThat(service.clearOnlinePrice("DR100").product().onlineMrp()).isNull();
    assertThatThrownBy(() -> service.getInventory("missing")).hasMessage("Product was not found");
    when(catalogProducts.many(any()))
        .thenReturn(new PublicProducts(List.of(drug("DR100", false)), List.of(), List.of()));
    assertThat(service.getInventory("DR100").product().looselySellable()).isFalse();
    assertThat(service.getInventory("DR100").product().sellLoose()).isFalse();
    assertThatThrownBy(() -> service.sellLoose("DR100", JSON.readTree("{\"sellLoose\":true}")))
        .hasMessage("This product cannot be sold loose");
    when(catalogProducts.many(any()))
        .thenReturn(new PublicProducts(List.of(drug("DR100", true)), List.of(), List.of()));
    ProductView loose = service.getInventory("DR100").product();
    assertThat(loose.looselySellable()).isTrue();
    assertThat(loose.unitsPerPack()).isEqualTo(10);
    assertThat(
            service.sellLoose("DR100", JSON.readTree("{\"sellLoose\":true}")).product().sellLoose())
        .isTrue();
    when(products.findByProductId("DR100")).thenAnswer(invocation -> List.copyOf(productRows));
    service.followCatalog(drug("DR100", false));
    assertThat(productRows.get(0).isSellLoose()).isFalse();
    assertThat(productRows.get(0).isLooselySellable()).isFalse();
    service.followCatalog(fmcg("DR100"));
    service.followCatalog(drug("DR100", true));
    assertThat(productRows.get(0).isLooselySellable()).isTrue();
    assertThat(productRows.get(0).isSellLoose()).isFalse();
    assertThatThrownBy(
            () -> service.returnPurchase("missing", null, JSON.readTree("{\"lines\":[]}")))
        .hasMessage("Purchase was not found");
    assertThat(
            service
                .listPurchases(null, null, "north", "2026-11-01", "2026-11-14", "DR100", "DST-001")
                .total())
        .isEqualTo(1);
    assertThat(service.listPurchases(null, null, "zzzz", null, null, "NO-PRODUCT", null).total())
        .isZero();
    assertThat(service.listPurchases(null, null, null, null, null, " ", " ").total()).isEqualTo(1);
    assertThat(service.listPurchases(null, null, "  ", null, null, null, null).total())
        .isPositive();
    when(purchases.countPapers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any()))
        .thenReturn(0L);
    assertThat(service.exportPurchases(null, null, null, null, null)).contains("type");
    when(purchases.countPapers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any()))
        .thenReturn(Long.MAX_VALUE);
    assertThat(service.listPurchases(null, null, null, null, null, null, null).total())
        .isEqualTo(Integer.MAX_VALUE);
    assertThat(service.exportPurchases(null, null, null, null, null)).contains("type");
    when(purchases.countPapers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any()))
        .thenAnswer(invocation -> (long) purchasePapers(invocation, false).size());
    when(purchases.papers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any(), anyInt(), anyLong()))
        .thenReturn(
            List.of(
                new Object[] {"purchase", UUID.randomUUID().toString()},
                new Object[] {"return", UUID.randomUUID()}));
    assertThat(service.listPurchases(null, null, null, null, null, null, null).purchases())
        .isEmpty();
    when(purchases.papers(
            any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(),
            any(), anyInt(), anyLong()))
        .thenAnswer(invocation -> purchasePapers(invocation, true));
    assertThatThrownBy(() -> service.createRack(null)).hasMessage("Rack code is required");
    assertThatThrownBy(() -> service.createRack(JSON.readTree("[]")))
        .hasMessage("Rack code is required");
    assertThat(
            service
                .listPurchases(null, null, null, "2026-12-01", "2026-12-02", null, "OTHER")
                .total())
        .isZero();
  }

  @Test
  void readersAreCheckedAndAnOrphanReturnIsNotFound() throws Exception {
    assertThatThrownBy(() -> service.listPurchases(null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    signIn(AccountKind.PHARMACY_STAFF, "approved", false, List.of());
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "1", 1, 0, 0)))
        .hasMessage("Purchases cannot be created");
    signIn(AccountKind.PHARMACY_STAFF, "pending", false, List.of(StockRules.PURCHASE_READ));
    assertThatThrownBy(() -> service.listPurchases(null, null, null, null, null, null, null))
        .hasMessage("Purchases cannot be read");
    signIn(AccountKind.PHARMACY_OWNER, "approved", true, List.of());
    assertThatThrownBy(() -> service.listInventory(null, null, null, null))
        .hasMessage("Inventory cannot be read");
    signIn(AccountKind.PHARMACY_STAFF, "approved", false, List.of(StockRules.BILLING_READ));
    assertThat(service.listInventory(null, null, null, "all").total()).isZero();
    signIn(AccountKind.PHARMACY_STAFF, "approved", false, List.of());
    assertThatThrownBy(() -> service.listInventory(null, null, null, null))
        .hasMessage("Inventory cannot be read");
    assertThatThrownBy(() -> service.reorder("DR", JSON.readTree("{\"reorderLevel\":1}")))
        .hasMessage("Inventory cannot be updated");
    assertThatThrownBy(() -> service.listRacks(null, null)).hasMessage("Racks cannot be read");
    assertThatThrownBy(() -> service.createRack(JSON.readTree("{\"rack\":\"A1\"}")))
        .hasMessage("Racks cannot be created");
    assertThatThrownBy(() -> service.location("DR", JSON.readTree("{}")))
        .hasMessage("Racks cannot be updated");
    assertThatThrownBy(
            () -> service.returnPurchase("PUR-001", null, JSON.readTree("{\"lines\":[]}")))
        .hasMessage("Purchases cannot be returned");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    owner();
    assertThatThrownBy(() -> service.listPurchases(null, null, null, null, null, "  ", " "))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    distributor(true, true);
    when(catalogProducts.many(any()))
        .thenReturn(new PublicProducts(List.of(drug("DR100")), List.of(), List.of()));
    assertThatThrownBy(() -> service.createPurchase(purchase("INV-1", "1", 1, 0, 0)))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    when(pharmacies.lockById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    service.createPurchase(purchase("INV-1", "10.00", 1, 0, 0));
    PurchaseReturn orphan =
        PurchaseReturn.create(
            pharmacyId,
            4,
            purchaseRows.get(0),
            purchaseRows.get(0).getTotal() == null
                ? null
                : new StockRules.Bill(
                    purchaseRows.get(0).getTaxable(),
                    purchaseRows.get(0).getGst(),
                    purchaseRows.get(0).getTotal(),
                    purchaseRows.get(0).getLedgerAmount()),
            accountId,
            NOW,
            "Damaged");
    returnRows.add(orphan);
    purchaseRows.clear();
    assertThatThrownBy(() -> service.getPurchase(orphan.getCode()))
        .hasMessage("Purchase was not found");
    assertThatThrownBy(() -> service.getPurchase("NOPE")).hasMessage("Purchase was not found");
    assertThatThrownBy(
            () ->
                service.onlinePrice(
                    "missing", JSON.readTree("{\"onlineMrp\":\"1\",\"onlinePrice\":\"1\"}")))
        .hasMessage("Product was not found");
    assertThatThrownBy(() -> service.hsn("missing", JSON.readTree("{\"hsn\":\"3004\"}")))
        .hasMessage("Product was not found");
    assertThatThrownBy(() -> service.clearOnlinePrice("missing"))
        .hasMessage("Product was not found");
    assertThatThrownBy(() -> service.bulkLocation(null)).hasMessage("Product is required");
    assertThatThrownBy(() -> service.location("missing", null)).hasMessage("Product was not found");
    assertThatThrownBy(() -> service.validate(null)).hasMessage("Send 1 to 200 product ids");
    assertThatThrownBy(() -> service.search("a", "0")).hasMessage("q must be 2 to 80 characters");
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", false, List.of());
  }

  private void staff(String key) {
    signIn(AccountKind.PHARMACY_STAFF, "approved", false, List.of(key));
  }

  private void signIn(AccountKind kind, String status, boolean disabled, List<String> keys) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, disabled, false, status, keys, List.of()));
  }

  private void distributor(boolean active, boolean show) {
    distributorRows.add(
        Distributor.create(
            pharmacyId,
            distributorRows.size() + 1,
            new Draft(
                "North Wind",
                null,
                "9000000000",
                null,
                null,
                null,
                null,
                null,
                null,
                "30 days credit",
                0,
                active,
                show)));
  }

  private com.fasterxml.jackson.databind.JsonNode purchase(
      String invoice, String rate, int qty, int free, int gst) throws Exception {
    return JSON.readTree(purchaseJson(invoice, rate, qty, free, gst));
  }

  private static String purchaseJson(String invoice, String rate, int qty, int free, int gst) {
    return "{\"distributorId\":\"DST-001\",\"invoiceNo\":\""
        + invoice
        + "\",\"invoiceDate\":\"2026-11-14\",\"flag\":true,\"note\":null,\"lines\":[{"
        + "\"productId\":\"DR100\",\"batchNo\":\"B1\",\"expiry\":\"2026-11\",\"qty\":"
        + qty
        + ",\"freeQty\":"
        + free
        + ",\"rate\":"
        + rate
        + ",\"mrp\":\"18.00\",\"gst\":"
        + gst
        + "}]}";
  }

  private static <T> T keep(List<T> rows, T row) {
    rows.add(row);
    return row;
  }

  private static DrugPublic drug(String id) {
    return drug(id, true);
  }

  private static DrugPublic drug(String id, boolean looselySellable) {
    return new DrugPublic(
        id,
        "Para",
        null,
        "GSK",
        "Medicine",
        null,
        null,
        null,
        null,
        null,
        "Strip",
        new BigDecimal("10"),
        "count",
        null,
        "Tablet",
        "25.00",
        true,
        null,
        null,
        null,
        "Strip",
        looselySellable,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private List<Object[]> purchasePapers(
      org.mockito.invocation.InvocationOnMock invocation, boolean page) {
    int fromOpen = invocation.getArgument(1);
    LocalDate from = invocation.getArgument(2);
    int toOpen = invocation.getArgument(3);
    LocalDate to = invocation.getArgument(4);
    int distributorOpen = invocation.getArgument(5);
    String distributor = invocation.getArgument(6);
    int productOpen = invocation.getArgument(7);
    Collection<UUID> purchaseIds = invocation.getArgument(8);
    int textOpen = invocation.getArgument(9);
    String needle = invocation.getArgument(10);
    String folded = needle == null ? "" : needle.replace("%", "");
    List<Object[]> rows = new ArrayList<>();
    for (Purchase purchase : purchaseRows) {
      if (fromOpen == 0 && from != null && purchase.getInvoiceDate().isBefore(from)) {
        continue;
      }
      if (toOpen == 0 && to != null && purchase.getInvoiceDate().isAfter(to)) {
        continue;
      }
      if (distributorOpen == 0
          && distributor != null
          && !distributor.equals(purchase.getDistributorCode())) {
        continue;
      }
      if (productOpen == 0 && purchaseIds != null && !purchaseIds.contains(purchase.getId())) {
        continue;
      }
      if (textOpen == 0
          && !purchaseText(
              purchase.getCode(), purchase.getInvoiceNo(), purchase.getDistributorCode(), folded)) {
        continue;
      }
      rows.add(
          new Object[] {
            "purchase", purchase.getId(), purchase.getRecordedAt(), purchase.getCode()
          });
    }
    for (PurchaseReturn row : returnRows) {
      LocalDate recorded = row.getRecordedAt().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
      if (fromOpen == 0 && from != null && recorded.isBefore(from)) {
        continue;
      }
      if (toOpen == 0 && to != null && recorded.isAfter(to)) {
        continue;
      }
      if (distributorOpen == 0
          && distributor != null
          && !distributor.equals(row.getDistributorCode())) {
        continue;
      }
      if (productOpen == 0 && purchaseIds != null && !purchaseIds.contains(row.getPurchaseId())) {
        continue;
      }
      if (textOpen == 0
          && !purchaseText(row.getCode(), row.getInvoiceNo(), row.getDistributorCode(), folded)) {
        continue;
      }
      rows.add(new Object[] {"return", row.getId(), row.getRecordedAt(), row.getCode()});
    }
    rows.sort(
        Comparator.comparing((Object[] row) -> (Instant) row[2])
            .reversed()
            .thenComparing(row -> String.valueOf(row[3]), Comparator.reverseOrder()));
    if (!page) {
      return rows;
    }
    int limit = invocation.getArgument(11);
    long offset = invocation.getArgument(12);
    int start = (int) Math.min(offset, rows.size());
    int end = Math.min(start + limit, rows.size());
    return rows.subList(start, end);
  }

  private boolean purchaseText(String code, String invoice, String distributorCode, String folded) {
    if (folded.isBlank()) {
      return true;
    }
    String name = "";
    for (Distributor distributor : distributorRows) {
      if (distributor.getCode().equals(distributorCode)) {
        name = distributor.getName();
      }
    }
    return StockRules.textHit(folded, code, invoice, name);
  }

  private static FmcgPublic fmcg(String id) {
    return new FmcgPublic(
        id,
        "Soap",
        null,
        "Acme",
        "Soap",
        null,
        "Bottle",
        null,
        null,
        null,
        null,
        "10.00",
        null,
        null,
        null,
        null,
        null,
        false,
        List.of(),
        List.of(),
        List.of("Glycerin"),
        List.of(),
        List.of(),
        List.of());
  }
}
