package in.medmate.pharmacy.application.prep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.prep.PrepService.Created;
import in.medmate.pharmacy.application.prep.PrepService.ExportFile;
import in.medmate.pharmacy.application.prep.PrepService.LineView;
import in.medmate.pharmacy.application.prep.PrepService.Sheet;
import in.medmate.pharmacy.application.prep.PrepService.Summary;
import in.medmate.pharmacy.domain.prep.PrepLine;
import in.medmate.pharmacy.domain.prep.PrepList;
import in.medmate.pharmacy.domain.prep.PrepRules;
import in.medmate.pharmacy.domain.prep.PrepRules.Line;
import in.medmate.pharmacy.persistence.prep.PrepLineRepository;
import in.medmate.pharmacy.persistence.prep.PrepListRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class PrepServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final PrepListRepository lists = mock(PrepListRepository.class);
  private final PrepLineRepository lines = mock(PrepLineRepository.class);
  private final CatalogProductService catalogProducts = mock(CatalogProductService.class);
  private final InventoryBatchRepository batches = mock(InventoryBatchRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final PrepService service =
      new PrepService(lists, lines, catalogProducts, batches, clock, audit);

  @BeforeEach
  void setUp() {
    when(lists.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(lists.findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(any())).thenReturn(List.of());
    when(lists.findByIdAndOwnerAccountId(any(), any())).thenReturn(Optional.empty());
    when(lists.lock(any(), any())).thenReturn(Optional.empty());
    when(lists.existsByOwnerAccountIdAndNameKey(any(), any())).thenReturn(false);
    when(lists.existsByOwnerAccountIdAndNameKeyAndIdNot(any(), any(), any())).thenReturn(false);
    when(lines.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(lines.findByListIdOrderByPositionAsc(any())).thenReturn(List.of());
    when(lines.countByListId(any())).thenReturn(0L);
    when(lines.counts(any())).thenReturn(List.of());
    principal(AccountKind.ADMIN, false);
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void onlyAdminAndSalesMayOpenASheet() {
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.list())
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    verify(lists, never()).findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(any());

    principal(AccountKind.PHARMACY_OWNER, false);
    assertDenied(() -> service.list());
    principal(AccountKind.PLATFORM_STAFF, false, "support");
    assertDenied(() -> service.get(UUID.randomUUID()));
    principal(AccountKind.ADMIN, true);
    assertDenied(() -> service.create(null));
    principal(AccountKind.PLATFORM_STAFF, false, "sales");
    assertThat(service.list().lists()).isEmpty();
    principal(AccountKind.ADMIN, false);
    clearInvocations(lines);
    assertThat(service.list().lists()).isEmpty();
    verify(lines, never()).counts(any());
  }

  @Test
  void listKeepsRepositoryOrderAndCounts() {
    PrepList older = PrepList.create(accountId, "Older", NOW);
    PrepList newer = PrepList.create(accountId, "Newer", NOW);
    when(lists.findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(accountId))
        .thenReturn(List.of(newer, older));
    when(lines.counts(any())).thenReturn(List.<Object[]>of(new Object[] {newer.getId(), 2L}));
    List<Summary> page = service.list().lists();
    assertThat(page).extracting(Summary::name).containsExactly("Newer", "Older");
    assertThat(page.get(0).lineCount()).isEqualTo(2);
    assertThat(page.get(0).updatedAt()).isEqualTo(NOW);
    assertThat(page.get(1).lineCount()).isZero();
  }

  @Test
  void createTrimsTheNameAndRejectsADuplicate() throws Exception {
    Created created = service.create(json("{\"name\":\"  City opening  \"}"));
    assertThat(created.list().name()).isEqualTo("City opening");
    assertThat(created.list().lineCount()).isZero();
    assertThat(created.list().updatedAt()).isEqualTo(NOW);
    ArgumentCaptor<PrepList> saved = ArgumentCaptor.forClass(PrepList.class);
    verify(lists).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getOwnerAccountId()).isEqualTo(accountId);
    assertThat(saved.getValue().getNameKey()).isEqualTo("city opening");
    assertThat(saved.getValue().getId()).isEqualTo(created.list().id());

    when(lists.existsByOwnerAccountIdAndNameKey(accountId, "city opening")).thenReturn(true);
    clearInvocations(lists);
    assertConflict(() -> service.create(json("{\"name\":\"City opening\"}")), PrepRules.NAME_TAKEN);
    verify(lists, never()).saveAndFlush(any());

    when(lists.existsByOwnerAccountIdAndNameKey(any(), any())).thenReturn(false);
    doThrow(new DataIntegrityViolationException("dup")).when(lists).saveAndFlush(any());
    assertConflict(() -> service.create(json("{\"name\":\"Other\"}")), PrepRules.NAME_TAKEN);

    doAnswer(invocation -> invocation.getArgument(0)).when(lists).saveAndFlush(any());
    assertBad(() -> service.create(null), PrepRules.NAME_REQUIRED);
    assertBad(() -> service.create(json("[]")), PrepRules.NAME_REQUIRED);
    assertBad(() -> service.create(json("{\"name\":\"  \"}")), PrepRules.NAME_REQUIRED);
    assertBad(() -> service.create(json("{\"name\":4}")), PrepRules.NAME_REQUIRED);
    assertBad(
        () -> service.create(json("{\"name\":\"" + "n".repeat(81) + "\"}")), PrepRules.NAME_LONG);
  }

  @Test
  void renameUpdatesTheSameSheetAndMissingSheetsAreNotFound() throws Exception {
    PrepList sheet = owned("City opening");
    when(lines.countByListId(sheet.getId())).thenReturn(4L);
    Created renamed = service.rename(sheet.getId(), json("{\"name\":\"City opening stock\"}"));
    assertThat(renamed.list().name()).isEqualTo("City opening stock");
    assertThat(renamed.list().lineCount()).isEqualTo(4);
    assertThat(sheet.getNameKey()).isEqualTo("city opening stock");
    verify(lists)
        .existsByOwnerAccountIdAndNameKeyAndIdNot(accountId, "city opening stock", sheet.getId());

    when(lists.existsByOwnerAccountIdAndNameKeyAndIdNot(accountId, "taken", sheet.getId()))
        .thenReturn(true);
    clearInvocations(lists);
    assertConflict(
        () -> service.rename(sheet.getId(), json("{\"name\":\"Taken\"}")), PrepRules.NAME_TAKEN);
    verify(lists, never()).saveAndFlush(any());

    assertNotFound(() -> service.rename(UUID.randomUUID(), json("{\"name\":\"City\"}")));
    assertNotFound(() -> service.get(UUID.randomUUID()));
    assertNotFound(() -> service.delete(UUID.randomUUID()));
  }

  @Test
  void getReturnsDraftNullsAndStoredMoneyAsText() throws Exception {
    PrepList sheet = owned("City opening");
    PrepLine draft =
        PrepLine.create(sheet.getId(), 1, PrepRules.lines(List.of(idOnly("DR100"))).get(0));
    PrepLine complete =
        PrepLine.create(
            sheet.getId(), 2, PrepRules.lines(List.of(completeRow("DR200", "B1"))).get(0));
    when(lines.findByListIdOrderByPositionAsc(sheet.getId())).thenReturn(List.of(draft, complete));
    Sheet body = service.get(sheet.getId());
    assertThat(body.list().name()).isEqualTo("City opening");
    LineView first = body.list().lines().get(0);
    LineView second = body.list().lines().get(1);
    assertThat(first.batchNo()).isNull();
    assertThat(first.rate()).isNull();
    assertThat(first.mrp()).isNull();
    assertThat(first.gst()).isNull();
    assertThat(first.position()).isEqualTo(1);
    assertThat(draft.getListId()).isEqualTo(sheet.getId());
    assertThat(second.batchNo()).isEqualTo("B1");
    assertThat(second.rate()).isEqualTo("12.50");
    assertThat(second.mrp()).isEqualTo("25.00");
    assertThat(second.gst()).isEqualTo(12);
    assertThat(second.qty()).isEqualTo(10);
    assertThat(second.free()).isZero();
    String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(body.list());
    assertThat(json)
        .contains("\"rate\":\"12.50\"", "\"batchNo\":null", "\"mrp\":null", "\"gst\":12");
  }

  @Test
  void replaceWritesTheArrayInOrderAndClearsOnEmpty() throws Exception {
    PrepList sheet = owned("City opening");
    service.replace(sheet.getId(), json("{\"lines\":[]}"));
    verify(lines).deleteForList(sheet.getId());
    verify(lines, never()).saveAll(any());
    verify(lists).saveAndFlush(sheet);

    clearInvocations(lines, lists);
    service.replace(
        sheet.getId(),
        json(
            """
            {"lines":[
              {"position":9,"productId":" DR100 ","productName":" Draft "},
              {"productId":"DR200","productName":"Second","batchNo":"B9","expiry":"2027-08",
               "qty":4,"free":2,"rate":"9.50","mrp":"1.00","gst":12}
            ]}
            """));
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<PrepLine>> saved = ArgumentCaptor.forClass(List.class);
    verify(lines).saveAll(saved.capture());
    assertThat(saved.getValue()).hasSize(2);
    assertThat(saved.getValue().get(0).getPosition()).isEqualTo(1);
    assertThat(saved.getValue().get(0).getProductId()).isEqualTo("DR100");
    assertThat(saved.getValue().get(0).getBatchNo()).isEmpty();
    assertThat(saved.getValue().get(0).getRate()).isNull();
    assertThat(saved.getValue().get(1).getPosition()).isEqualTo(2);
    assertThat(saved.getValue().get(1).getRate()).isEqualByComparingTo("9.50");
    assertThat(saved.getValue().get(1).getGst()).isEqualTo(12);
    assertThat(sheet.getUpdatedAt()).isEqualTo(NOW);

    clearInvocations(lines);
    assertBad(() -> service.replace(sheet.getId(), null), PrepRules.LINES_INVALID);
    assertBad(() -> service.replace(sheet.getId(), json("[]")), PrepRules.LINES_INVALID);
    assertBad(
        () -> service.replace(sheet.getId(), json("{\"lines\":[1]}")), PrepRules.LINES_INVALID);
    assertBad(
        () ->
            service.replace(
                sheet.getId(),
                json(
                    """
                    {"lines":[
                      {"productId":"DR100","productName":"A","batchNo":"B1"},
                      {"productId":"DR100","productName":"A","batchNo":"B1"}
                    ]}
                    """)),
        PrepRules.DUPLICATE);
    assertBad(
        () ->
            service.replace(
                sheet.getId(),
                json(
                    """
                    {"lines":[{"productId":"DR100","productName":"A","rate":"10000000000.00"}]}
                    """)),
        "Row 1: Rate is not valid");
    verify(lines, never()).deleteForList(any());
    assertNotFound(() -> service.replace(UUID.randomUUID(), json("{\"lines\":[]}")));
  }

  @Test
  void deleteRemovesTheOwnedSheet() {
    PrepList sheet = owned("City opening");
    service.delete(sheet.getId());
    verify(lists).delete(sheet);
  }

  @Test
  void exportUsesCatalogNameAndMrpAndDoesNotWrite() {
    PrepList sheet = owned("City opening");
    PrepLine line =
        PrepLine.create(
            sheet.getId(),
            1,
            new Line(
                "DR100",
                "Counter draft label",
                "B1",
                "2027-01",
                10,
                0,
                new BigDecimal("12.50"),
                new BigDecimal("1.00"),
                12));
    when(lines.findByListIdOrderByPositionAsc(sheet.getId())).thenReturn(List.of(line));
    when(catalogProducts.many("DR100"))
        .thenReturn(
            new PublicProducts(
                List.of(
                    drug("other", "Other", null, "1.00"),
                    drug("DR100", "Crocin, 500 mg", "Ignored", "25.00")),
                null,
                List.of()));
    clearInvocations(lists, lines);
    ExportFile file = service.export(sheet.getId());
    assertThat(file.fileName()).isEqualTo("city-opening.csv");
    assertThat(file.body())
        .isEqualTo(
            """
            # This file is not a goods receipt.
            product_id,product_name,batch_no,expiry,qty,free,rate,mrp,gst
            DR100,"Crocin, 500 mg",B1,2027-01,10,0,12.50,25.00,
            """);
    verify(catalogProducts).many("DR100");
    verify(lists, never()).saveAndFlush(any());
    verify(lines, never()).saveAll(any());
    verify(lines, never()).deleteForList(any());
    verify(lists, never()).delete(any());
  }

  @Test
  void exportFillsGstFromTheInventoryBatchWhenTheCatalogHasNone() {
    PrepList sheet = owned("City opening");
    PrepLine line =
        PrepLine.create(
            sheet.getId(),
            1,
            new Line(
                "DR100",
                "Counter draft label",
                "B1",
                "2027-01",
                10,
                0,
                new BigDecimal("12.50"),
                new BigDecimal("1.00"),
                12));
    when(lines.findByListIdOrderByPositionAsc(sheet.getId())).thenReturn(List.of(line));
    when(catalogProducts.many("DR100"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("DR100", "Crocin, 500 mg", null, "25.00")), List.of(), List.of()));
    when(batches.gstFor("DR100", "B1")).thenReturn(List.of(5));
    assertThat(service.export(sheet.getId()).body()).contains(",25.00,5\n");
    when(batches.gstFor("DR100", "B1")).thenReturn(List.of());
    assertThat(service.export(sheet.getId()).body()).contains(",25.00,\n");
  }

  @Test
  void exportLooksUpARepeatedProductOnce() {
    PrepList sheet = owned("City opening");
    Line first =
        new Line(
            "DR100",
            "Draft",
            "B1",
            "2027-01",
            1,
            0,
            new BigDecimal("9.50"),
            new BigDecimal("1.00"),
            5);
    Line second =
        new Line(
            "DR100",
            "Draft",
            "B2",
            "2027-02",
            0,
            1,
            new BigDecimal("9.50"),
            new BigDecimal("1.00"),
            5);
    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(
            List.of(
                PrepLine.create(sheet.getId(), 1, first),
                PrepLine.create(sheet.getId(), 2, second)));
    when(catalogProducts.many("DR100"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("DR100", "Catalog", null, "25.00")), List.of(), List.of()));
    ExportFile file = service.export(sheet.getId());
    assertThat(file.body()).contains("Catalog,B1").contains("Catalog,B2");
    verify(catalogProducts).many("DR100");
  }

  @Test
  void exportTakesDisplayNameOrTheIdWhenTheCatalogNameIsBlank() {
    PrepList sheet = owned("---");
    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(List.of(PrepLine.create(sheet.getId(), 1, complete("DR100"))));
    when(catalogProducts.many("DR100"))
        .thenReturn(
            new PublicProducts(List.of(drug("DR100", " ", " Shown ", null)), List.of(), List.of()));
    ExportFile shown = service.export(sheet.getId());
    assertThat(shown.fileName()).isEqualTo("inventory.csv");
    assertThat(shown.body()).contains("Shown,B1,2027-01,10,0,12.50,,\n");
    assertThat(shown.body()).doesNotContain("1.00");

    when(catalogProducts.many("DR100"))
        .thenReturn(
            new PublicProducts(
                null,
                List.of(
                    fmcg("nope", "X", null, "1.00"), fmcg("DR100", null, " Shelf soap ", "4.00")),
                List.of()));
    assertThat(service.export(sheet.getId()).body()).contains("Shelf soap,B1").contains("4.00");

    when(catalogProducts.many("DR100"))
        .thenReturn(new PublicProducts(List.of(drug("DR100", " ", " ", null)), null, List.of()));
    assertThat(service.export(sheet.getId()).body()).contains("DR100,B1");
  }

  @Test
  void exportRefusesAMissingOrAmbiguousProductAndAnIncompleteSheet() {
    PrepList sheet = owned("City opening");
    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(
            List.of(
                PrepLine.create(sheet.getId(), 1, complete("MISS")),
                PrepLine.create(sheet.getId(), 2, complete("OK"))));
    when(catalogProducts.many("MISS"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("MISS")));
    when(catalogProducts.many("OK"))
        .thenReturn(
            new PublicProducts(List.of(drug("OK", "Ok", null, "2.00")), List.of(), List.of()));
    assertConflict(() -> service.export(sheet.getId()), "Row 1: Product was not found");
    verify(catalogProducts, never()).many("OK");

    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(
            List.of(
                PrepLine.create(sheet.getId(), 1, complete("OK")),
                PrepLine.create(sheet.getId(), 2, complete("MISS"))));
    assertConflict(() -> service.export(sheet.getId()), "Row 2: Product was not found");

    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(List.of(PrepLine.create(sheet.getId(), 1, complete("BOTH"))));
    when(catalogProducts.many("BOTH"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("BOTH", "Drug", null, "1.00")),
                List.of(fmcg("BOTH", "Fmcg", null, "2.00")),
                List.of()));
    assertConflict(() -> service.export(sheet.getId()), "Row 1: Product id is ambiguous");

    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(
            List.of(
                PrepLine.create(
                    sheet.getId(),
                    1,
                    new Line("DR100", "Draft", "", null, null, null, null, null, null))));
    clearInvocations(catalogProducts);
    assertBad(() -> service.export(sheet.getId()), "Row 1: Batch number is required");
    verify(catalogProducts, never()).many(any());

    when(lines.findByListIdOrderByPositionAsc(sheet.getId())).thenReturn(List.of());
    assertBad(() -> service.export(sheet.getId()), PrepRules.EMPTY);
  }

  @Test
  void catalogOutageIsLoggedAsUnavailableWithoutTheDatabaseMessage() {
    PrepList sheet = owned("City opening");
    when(lines.findByListIdOrderByPositionAsc(sheet.getId()))
        .thenReturn(List.of(PrepLine.create(sheet.getId(), 1, complete("DR100"))));
    doThrow(ApiException.unavailable("bind secret=1")).when(catalogProducts).many("DR100");
    assertThatThrownBy(() -> service.export(sheet.getId()))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
              assertThat(ex.getMessage()).isEqualTo(PrepRules.CATALOG_DOWN);
              assertThat(ex.getCause()).isNull();
            });
    doThrow(ApiException.badRequest("bad ids")).when(catalogProducts).many("DR100");
    assertBad(() -> service.export(sheet.getId()), "bad ids");
  }

  private PrepList owned(String name) {
    PrepList sheet = PrepList.create(accountId, name, NOW);
    when(lists.findByIdAndOwnerAccountId(sheet.getId(), accountId)).thenReturn(Optional.of(sheet));
    when(lists.lock(accountId, sheet.getId())).thenReturn(Optional.of(sheet));
    return sheet;
  }

  private static Line complete(String productId) {
    return new Line(
        productId,
        "Draft",
        "B1",
        "2027-01",
        10,
        0,
        new BigDecimal("12.50"),
        new BigDecimal("1.00"),
        12);
  }

  private static java.util.Map<String, Object> idOnly(String productId) {
    return java.util.Map.of("productId", productId, "productName", "Draft");
  }

  private static java.util.Map<String, Object> completeRow(String productId, String batch) {
    java.util.Map<String, Object> row = new java.util.HashMap<>();
    row.put("productId", productId);
    row.put("productName", "Draft");
    row.put("batchNo", batch);
    row.put("expiry", "2027-01");
    row.put("qty", 10);
    row.put("free", 0);
    row.put("rate", "12.50");
    row.put("mrp", "25.00");
    row.put("gst", 12);
    return row;
  }

  private void principal(AccountKind kind, boolean disabled, String... subtypes) {
    CurrentPrincipal.set(
        new Principal(
            accountId,
            kind,
            kind == AccountKind.PHARMACY_OWNER ? pharmacyId : null,
            disabled,
            false,
            null,
            List.of(),
            List.of(subtypes)));
  }

  private static JsonNode json(String raw) throws Exception {
    return JSON.readTree(raw);
  }

  private static void assertDenied(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(PrepRules.DENIED)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.FORBIDDEN);
  }

  private static void assertBad(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.BAD_REQUEST);
  }

  private static void assertConflict(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.CONFLICT);
  }

  private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(PrepRules.MISSING)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.NOT_FOUND);
  }

  private static DrugPublic drug(String id, String name, String display, String mrp) {
    return new DrugPublic(
        id, name, display, null, null, null, null, null, null, null, null, null, null, null, null,
        mrp, false, null, null, null, null, false, List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of());
  }

  private static FmcgPublic fmcg(String id, String name, String display, String mrp) {
    return new FmcgPublic(
        id, name, display, null, null, null, null, null, null, null, null, mrp, null, null, null,
        null, null, false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
  }
}
