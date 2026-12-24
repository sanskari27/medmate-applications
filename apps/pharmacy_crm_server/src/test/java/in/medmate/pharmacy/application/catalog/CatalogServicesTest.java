package in.medmate.pharmacy.application.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.StaffProducts;
import in.medmate.pharmacy.application.stock.StockService;
import in.medmate.pharmacy.domain.catalog.CatalogProduct;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.persistence.catalog.CatalogProductRepository;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class CatalogServicesTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final DrugRepository drugs = mock(DrugRepository.class);
  private final FmcgRepository fmcg = mock(FmcgRepository.class);
  private final CatalogProductRepository products = mock(CatalogProductRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneOffset.UTC));
  private final CatalogSearchService search = new CatalogSearchService(drugs, fmcg);
  private final CatalogListService lists = new CatalogListService(drugs, fmcg);
  private final CatalogProductService reads = new CatalogProductService(drugs, fmcg);
  private final StockService stock = mock(StockService.class);
  private final CatalogWriteService writes =
      new CatalogWriteService(drugs, fmcg, products, clock, audit, stock, new ObjectMapper());
  private final Principal admin =
      new Principal(
          UUID.randomUUID(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
  private final Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);

  @BeforeEach
  void stubs() {
    when(drugs.list(
            anyBoolean(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    when(fmcg.list(
            anyBoolean(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of());
    when(fmcg.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of());
    when(drugs.listSearch(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    when(fmcg.listSearch(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    when(drugs.findByProductIdIn(any())).thenReturn(List.of());
    when(fmcg.findByProductIdIn(any())).thenReturn(List.of());
    when(products.existsById(anyString())).thenReturn(false);
    when(products.save(any())).thenAnswer(call -> call.getArgument(0));
    when(drugs.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    when(fmcg.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
  }

  @Test
  void searchOrdersEachSideAndFailsTheWholeRequest() throws Exception {
    assertThat(search.search("ab", null).drug()).isEmpty();
    assertThat(search.search("ab", "1").fmcg()).isEmpty();
    Drug drug =
        Drug.create(CatalogRules.drug(minimalDrug("DR100", "Crocin")), admin.accountId(), NOW);
    Fmcg row = Fmcg.create(CatalogRules.fmcg(minimalFmcg("OT1", "Wash")), admin.accountId(), NOW);
    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of("DR100"));
    when(fmcg.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of("OT1"));
    when(drugs.findByProductIdIn(any())).thenReturn(List.of(drug));
    when(fmcg.findByProductIdIn(any())).thenReturn(List.of(row));
    SearchResult found = search.search("crocin", "7");
    assertThat(found.drug()).hasSize(1);
    assertThat(found.drug().get(0).mrp()).isEqualTo("25.00");
    assertThat(found.drug().get(0).pack()).isEqualTo("Strip");
    assertThat(found.fmcg()).hasSize(1);
    ArgumentCaptor<Pageable> drugPages = ArgumentCaptor.forClass(Pageable.class);
    verify(drugs, times(3)).hitIds(anyString(), anyString(), anyString(), drugPages.capture());
    Pageable sized = drugPages.getAllValues().get(2);
    assertThat(sized.getPageSize()).isEqualTo(7);
    ArgumentCaptor<Pageable> fmcgPages = ArgumentCaptor.forClass(Pageable.class);
    verify(fmcg, atLeastOnce()).hitIds(anyString(), anyString(), anyString(), fmcgPages.capture());
    assertThat(found.fmcg().get(0).mrp()).isNull();

    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenThrow(new DataRetrievalFailureException("bind secret-value"));
    Logger logger = (Logger) LoggerFactory.getLogger(CatalogIo.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    MDC.put("request_id", "req-1");
    org.mockito.Mockito.clearInvocations(fmcg);
    try {
      assertThatThrownBy(() -> search.search("crocin", null))
          .isInstanceOf(ApiException.class)
          .hasMessage(CatalogIo.UNAVAILABLE);
      verify(fmcg, never()).hitIds(anyString(), anyString(), anyString(), any(Pageable.class));
    } finally {
      logger.detachAppender(appender);
      MDC.remove("request_id");
    }
    assertThat(appender.list).hasSize(1);
    assertThat(appender.list.get(0).getFormattedMessage()).contains("req-1");
    assertThat(appender.list.get(0).getFormattedMessage()).doesNotContain("secret-value");
    assertThat(appender.list.get(0).getThrowableProxy()).isNull();
    assertThatThrownBy(() -> search.search("a", null)).isInstanceOf(ApiException.class);
  }

  @Test
  void searchAmongListedIdsSkipsTheCatalogWhenNoneAreShown() {
    assertThat(search.search("crocin", "5", List.of()).drug()).isEmpty();
    verify(drugs, never()).hitIds(anyString(), anyString(), anyString(), any(Pageable.class));
    Drug drug =
        Drug.create(CatalogRules.drug(minimalDrug("DR100", "Crocin")), admin.accountId(), NOW);
    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of("DR100", "DR200"));
    when(fmcg.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of());
    when(drugs.findByProductIdIn(any())).thenReturn(List.of(drug));
    assertThat(search.search("crocin", "5", List.of("DR100")).drug()).hasSize(1);
    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(List.of("DR100", "DR200", "DR300", "DR400", "DR500", "DR600"));
    assertThat(search.search("crocin", "1", java.util.Set.of("DR100")).drug()).hasSize(1);
    java.util.ArrayList<String> many = new java.util.ArrayList<>();
    for (int i = 0; i < 40; i++) {
      many.add("DR" + i);
    }
    when(drugs.hitIds(anyString(), anyString(), anyString(), any(Pageable.class)))
        .thenReturn(many)
        .thenReturn(List.of());
    when(drugs.findByProductIdIn(any())).thenReturn(List.of(drug));
    assertThat(search.search("crocin", "1", List.of("DR0")).drug()).hasSize(1);
    when(drugs.countByCategoryAmong("Pain", List.of("DR100"))).thenReturn(1L);
    when(fmcg.countByCategoryAmong("Pain", List.of("DR100"))).thenReturn(0L);
    when(drugs.countPicturedByCategoryAmong("Pain", List.of("DR100"))).thenReturn(0L);
    when(fmcg.countPicturedByCategoryAmong("Pain", List.of("DR100"))).thenReturn(0L);
    when(drugs.byCategoryAmong(anyString(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(drug)));
    assertThat(search.browse("Pain", "1", "5", List.of("DR100")).drug()).hasSize(1);
    assertThat(search.browse("Pain", "1", "5", List.of()).total()).isZero();
    Fmcg wash = Fmcg.create(CatalogRules.fmcg(minimalFmcg("OT1", "Wash")), admin.accountId(), NOW);
    when(drugs.countByCategoryAmong("Skin", List.of("OT1"))).thenReturn(0L);
    when(fmcg.countByCategoryAmong("Skin", List.of("OT1"))).thenReturn(1L);
    when(drugs.countPicturedByCategoryAmong("Skin", List.of("OT1"))).thenReturn(0L);
    when(fmcg.countPicturedByCategoryAmong("Skin", List.of("OT1"))).thenReturn(0L);
    when(fmcg.byCategoryAmong(anyString(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(wash)));
    assertThat(search.browse("Skin", "1", "5", List.of("OT1")).fmcg()).hasSize(1);
  }

  @Test
  void browsePagesACategoryAndFallsBackToText() {
    Drug drug =
        Drug.create(CatalogRules.drug(minimalDrug("DR100", "Crocin")), admin.accountId(), NOW);
    when(drugs.countByCategory("Pain")).thenReturn(1L);
    when(fmcg.countByCategory("Pain")).thenReturn(1L);
    when(drugs.byCategory(anyString(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(drug)));
    when(fmcg.byCategory(anyString(), any(Pageable.class)))
        .thenReturn(
            new PageImpl<>(
                List.of(
                    Fmcg.create(
                        CatalogRules.fmcg(minimalFmcg("OT1", "Wash")), admin.accountId(), NOW))));
    var first = search.browse("Pain", "1", "1");
    assertThat(first.drug()).hasSize(1);
    assertThat(first.fmcg()).isEmpty();
    assertThat(first.total()).isEqualTo(2);
    var mixed = search.browse("Pain", "1", "2");
    assertThat(mixed.drug()).hasSize(1);
    assertThat(mixed.fmcg()).hasSize(1);
    var second = search.browse("Pain", "2", "1");
    assertThat(second.drug()).isEmpty();
    assertThat(second.fmcg()).hasSize(1);
    when(fmcg.countByCategory("Pain")).thenReturn(0L);
    assertThat(search.browse("Pain", "1", "5").fmcg()).isEmpty();
    assertThat(search.browse("Pain", "3", "1").drug()).isEmpty();

    when(drugs.countByCategory("Skin")).thenReturn(1L);
    when(fmcg.countByCategory("Skin")).thenReturn(1L);
    when(drugs.countPicturedByCategory("Skin")).thenReturn(0L);
    when(fmcg.countPicturedByCategory("Skin")).thenReturn(1L);
    var picturedFirst = search.browse("Skin", "1", "1");
    assertThat(picturedFirst.drug()).isEmpty();
    assertThat(picturedFirst.fmcg()).hasSize(1);
    var picturedThenPlain = search.browse("Skin", "2", "1");
    assertThat(picturedThenPlain.drug()).hasSize(1);
    assertThat(picturedThenPlain.fmcg()).isEmpty();

    when(drugs.countByCategory("Fever")).thenReturn(0L);
    when(fmcg.countByCategory("Fever")).thenReturn(0L);
    assertThat(search.browse("Fever", "1", "5").total()).isZero();
    assertThatThrownBy(() -> search.browse("a", "1", "5")).isInstanceOf(ApiException.class);
    when(drugs.countByCategory("Pain")).thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(() -> search.browse("Pain", null, null)).isInstanceOf(ApiException.class);
  }

  @Test
  void staffListSkipsASideAndFailsInsteadOfAShortPage() {
    assertThatThrownBy(
            () -> lists.list(customer, null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage("This action is not allowed.");
    assertThatThrownBy(
            () -> lists.list(null, null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class);
    assertThat(
            lists
                .list(admin, null, null, null, null, null, null, null, null, null, null)
                .drug()
                .items())
        .isEmpty();
    Drug drug =
        Drug.create(CatalogRules.drug(minimalDrug("DR100", "Crocin")), admin.accountId(), NOW);
    when(drugs.list(
            anyBoolean(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(
            new PageImpl<>(
                List.of(drug), org.springframework.data.domain.PageRequest.of(0, 25), 4));
    Fmcg row = Fmcg.create(CatalogRules.fmcg(minimalFmcg("OT1", "Wash")), admin.accountId(), NOW);
    when(fmcg.list(
            anyBoolean(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(row)));
    when(drugs.listSearch(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(
            new PageImpl<>(
                List.of(drug), org.springframework.data.domain.PageRequest.of(0, 25), 1));
    var both =
        lists.list(admin, null, "crocin", "present", "no", "tab", "tablet", null, "gsk", "2", "10");
    assertThat(both.drug().items()).hasSize(1);
    assertThat(both.drug().total()).isEqualTo(1);
    assertThat(both.drug().page()).isEqualTo(2);
    assertThat(both.drug().missingDisplayName()).isEqualTo(1);
    assertThat(both.fmcg().total()).isZero();
    when(fmcg.listSearch(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(row)));
    var fmcgSearch =
        lists.list(admin, "fmcg", "wash", "present", null, null, null, "soap", null, null, null);
    assertThat(fmcgSearch.fmcg().items()).hasSize(1);
    var fmcgOnly =
        lists.list(admin, "fmcg", null, "missing", null, null, null, "soap", null, null, null);
    assertThat(fmcgOnly.drug().items()).isEmpty();
    assertThat(fmcgOnly.fmcg().items()).hasSize(1);
    assertThat(fmcgOnly.fmcg().missingDisplayName()).isEqualTo(1);
    var drugMissing =
        lists.list(admin, "drug", null, "missing", null, null, null, null, null, null, null);
    assertThat(drugMissing.drug().missingDisplayName()).isEqualTo(drugMissing.drug().total());
    var neither =
        lists.list(admin, "both", null, null, "yes", null, null, "soap", null, null, null);
    assertThat(neither.drug().total()).isZero();
    assertThat(neither.fmcg().total()).isZero();
    when(drugs.list(
            anyBoolean(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(String.class),
            any(Pageable.class)))
        .thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(
            () -> lists.list(admin, null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogIo.UNAVAILABLE);
    when(drugs.categoryLabels("pain", 20)).thenReturn(List.of("Pain"));
    assertThat(lists.categories(admin, "Pain", null).categories()).containsExactly("Pain");
    when(drugs.categoryLabels("", 20)).thenReturn(List.of("Pain", "Skin"));
    assertThat(lists.categories(admin, null, null).categories()).containsExactly("Pain", "Skin");
    when(drugs.categoryLabels("", 20)).thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(() -> lists.categories(admin, null, null)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> lists.categories(admin, "a".repeat(81), null))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogRules.QUERY);
    assertThatThrownBy(
            () -> lists.list(admin, "nope", null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogRules.FILTER);
  }

  @Test
  void productReadsKeepRequestOrderAndUseThePathLengthRule() throws Exception {
    Drug drug = Drug.create(CatalogRules.drug(fullDrug()), admin.accountId(), NOW);
    Fmcg row = Fmcg.create(CatalogRules.fmcg(fullFmcg()), admin.accountId(), NOW);
    when(drugs.findByProductIdIn(any())).thenReturn(List.of(drug));
    when(fmcg.findByProductIdIn(any())).thenReturn(List.of(row));
    var page = reads.many("DR100,missing,OT1");
    assertThat(page.drug()).extracting(item -> item.productId()).containsExactly("DR100");
    assertThat(page.fmcg()).extracting(item -> item.productId()).containsExactly("OT1");
    assertThat(page.missing()).containsExactly("missing");
    ObjectMapper json = new ObjectMapper();
    assertThat(json.writeValueAsString(page.drug().get(0)))
        .doesNotContain("marketerAddress", "sourceFile");
    assertThat(json.writeValueAsString(page.drug().get(0))).contains("\"package\":\"Strip\"");
    drug.getUses().add(null);
    drug.getIngredients().add(null);
    drug.getSafety().add(null);
    drug.getFacts().add(null);
    drug.getQuestions().add(null);
    drug.getInteractions().add(null);
    row.getCategories().add(null);
    Drug sparse =
        Drug.create(CatalogRules.drug(minimalDrug("DR1", "Plain")), admin.accountId(), NOW);
    assertThat(CatalogViews.drugSummary(drug).image()).isEqualTo("https://img");
    drug.getImages().add(0, null);
    assertThat(CatalogViews.drugSummary(drug).image()).isEqualTo("https://img");
    sparse.getImages().add("  ");
    assertThat(CatalogViews.drugSummary(sparse).image()).isNull();
    sparse.getImages().add("https://later");
    assertThat(CatalogViews.drugSummary(sparse).image()).isEqualTo("https://later");
    assertThat(CatalogViews.publicDrug(sparse).uses()).isEmpty();
    assertThat(CatalogViews.publicDrug(drug).uses()).containsExactly("Pain");
    assertThat(CatalogViews.publicDrug(drug).ingredients()).hasSize(1);
    assertThat(CatalogViews.publicDrug(drug).safety()).hasSize(1);
    assertThat(CatalogViews.publicDrug(drug).facts()).hasSize(1);
    assertThat(CatalogViews.publicDrug(drug).questions()).hasSize(1);
    assertThat(CatalogViews.publicDrug(drug).interactions()).hasSize(1);
    assertThat(CatalogViews.fmcgSummary(row).image()).isEqualTo("https://img");
    assertThat(CatalogViews.publicFmcg(row).categories()).containsExactly("Skin");
    assertThat(json.writeValueAsString(CatalogViews.staffDrug(drug)))
        .contains(
            "marketerAddress",
            "sourceFile",
            "\"packagingType\":\"Strip\"",
            "\"looselySellable\":true");
    assertThat(json.writeValueAsString(CatalogViews.publicDrug(drug)))
        .contains("\"packagingType\":\"Strip\"", "\"qtyUnit\":\"count\"");
    assertThat(json.writeValueAsString(page.fmcg().get(0)))
        .doesNotContain("marketerAddress", "sourceFile");
    assertThat(json.writeValueAsString(CatalogViews.staffFmcg(row)))
        .contains("marketerAddress", "\"packagingType\":\"Bottle\"", "\"looselySellable\":false");
    when(drugs.findByProductIdIn(any())).thenReturn(List.of());
    when(fmcg.findByProductIdIn(any())).thenReturn(List.of());
    assertThat(reads.many("gone").missing()).containsExactly("gone");
    when(drugs.findById("DR100")).thenReturn(Optional.of(drug));
    when(fmcg.findById("DR100")).thenReturn(Optional.empty());
    assertThat(reads.one(" DR100 ").drug()).hasSize(1);
    assertThat(reads.one(" DR100 ").fmcg()).isEmpty();
    when(drugs.findById("OT1")).thenReturn(Optional.empty());
    when(fmcg.findById("OT1")).thenReturn(Optional.of(row));
    assertThat(reads.one("OT1").fmcg()).hasSize(1);
    when(drugs.findById("BOTH")).thenReturn(Optional.of(drug));
    when(fmcg.findById("BOTH")).thenReturn(Optional.of(row));
    assertThat(reads.one("BOTH").drug()).hasSize(1);
    assertThat(reads.one("BOTH").fmcg()).hasSize(1);
    when(drugs.findById("NO")).thenReturn(Optional.empty());
    when(fmcg.findById("NO")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> reads.one("NO"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product was not found");
    assertThatThrownBy(() -> reads.one(" "))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogRules.PRODUCT);
    assertThatThrownBy(() -> reads.many(" "))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogRules.IDS);
    when(drugs.findById("DR100")).thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(() -> reads.one("DR100"))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogIo.UNAVAILABLE);
    when(drugs.findByProductIdIn(any())).thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(() -> reads.many("DR100")).isInstanceOf(ApiException.class);
  }

  @Test
  void writesStoreTheActorAndRejectTheSecondKind() {
    assertThatThrownBy(() -> writes.createDrug(customer, minimalDrug("DR100", "Crocin")))
        .isInstanceOf(ApiException.class)
        .hasMessage("This action is not allowed.");
    StaffProducts created = writes.createDrug(admin, fullDrug());
    assertThat(created.drug()).hasSize(1);
    assertThat(created.fmcg()).isEmpty();
    assertThat(created.drug().get(0).mrp()).isEqualTo("25.50");
    assertThat(created.drug().get(0).ingredients().get(0).name()).isEqualTo("Paracetamol");
    assertThat(created.drug().get(0).marketerAddress()).isEqualTo("Mumbai");
    ArgumentCaptor<Drug> saved = ArgumentCaptor.forClass(Drug.class);
    verify(drugs).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getCreatedBy()).isEqualTo(admin.accountId());
    assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
    assertThat(saved.getValue().getUpdatedBy()).isEqualTo(admin.accountId());
    ArgumentCaptor<CatalogProduct> id = ArgumentCaptor.forClass(CatalogProduct.class);
    verify(products).save(id.capture());
    assertThat(id.getValue().getProductId()).isEqualTo("DR100");

    when(products.existsById("DR100")).thenReturn(true);
    assertThatThrownBy(() -> writes.createFmcg(admin, minimalFmcg("DR100", "Wash")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product already exists");
    when(products.existsById("OT1")).thenReturn(false);
    doThrow(new DataIntegrityViolationException("duplicate")).when(products).save(any());
    assertThatThrownBy(() -> writes.createDrug(admin, minimalDrug("OT1", "Other")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product already exists");
    doReturn(new CatalogProduct("DR9")).when(products).save(any());
    doThrow(new DataRetrievalFailureException("down")).when(drugs).saveAndFlush(any());
    assertThatThrownBy(() -> writes.createDrug(admin, minimalDrug("DR9", "Other")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogIo.UNAVAILABLE);

    when(products.save(any())).thenAnswer(call -> call.getArgument(0));
    when(fmcg.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    StaffProducts fmcgCreated = writes.createFmcg(admin, fullFmcg());
    assertThat(fmcgCreated.fmcg().get(0).pack()).isEqualTo("Bottle");
    assertThat(fmcgCreated.drug()).isEmpty();

    Drug existing =
        Drug.create(CatalogRules.drug(minimalDrug("DR100", "Crocin")), admin.accountId(), NOW);
    when(drugs.lockById("DR100")).thenReturn(Optional.of(existing));
    org.mockito.Mockito.doAnswer(call -> call.getArgument(0)).when(drugs).saveAndFlush(any());
    Map<String, Object> renamed = minimalDrug("DR100", "Crocin Plus");
    StaffProducts updated = writes.updateDrug(admin, " DR100 ", renamed);
    assertThat(updated.drug().get(0).productName()).isEqualTo("Crocin Plus");
    verify(stock).followCatalog(any(DrugPublic.class));
    assertThat(existing.getCreatedAt()).isEqualTo(NOW);
    assertThat(existing.getUpdatedAt()).isEqualTo(NOW);
    when(drugs.lockById("NO")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> writes.updateDrug(admin, "NO", minimalDrug("NO", "Missing")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product was not found");
    assertThatThrownBy(() -> writes.updateDrug(admin, "DR100", minimalDrug("OTHER", "Crocin")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogRules.PRODUCT);
    when(drugs.lockById("DR100")).thenThrow(new DataRetrievalFailureException("down"));
    assertThatThrownBy(() -> writes.updateDrug(admin, "DR100", minimalDrug("DR100", "Crocin")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogIo.UNAVAILABLE);

    Fmcg existingFmcg =
        Fmcg.create(CatalogRules.fmcg(minimalFmcg("OT1", "Wash")), admin.accountId(), NOW);
    when(fmcg.lockById("OT1")).thenReturn(Optional.of(existingFmcg));
    StaffProducts fmcgUpdated = writes.updateFmcg(admin, "OT1", minimalFmcg("OT1", "Wash Plus"));
    assertThat(fmcgUpdated.fmcg().get(0).productName()).isEqualTo("Wash Plus");
    verify(stock).followCatalog(any(FmcgPublic.class));
    assertThat(existingFmcg.getCreatedBy()).isEqualTo(admin.accountId());
    assertThat(existingFmcg.getCreatedAt()).isEqualTo(NOW);
    assertThat(existingFmcg.getUpdatedBy()).isEqualTo(admin.accountId());
    assertThat(existingFmcg.getUpdatedAt()).isEqualTo(NOW);
    when(fmcg.lockById("NO")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> writes.updateFmcg(admin, "NO", minimalFmcg("NO", "Missing")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product was not found");
    when(fmcg.lockById("OT1")).thenThrow(new DataIntegrityViolationException("clash"));
    assertThatThrownBy(() -> writes.updateFmcg(admin, "OT1", minimalFmcg("OT1", "Wash")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CatalogIo.UNAVAILABLE);
    assertThatThrownBy(() -> writes.createDrug(admin, Map.of())).isInstanceOf(ApiException.class);
  }

  @Test
  void viewConstructors() throws Exception {
    for (Class<?> type : List.of(CatalogIo.class, CatalogViews.class, CatalogDocuments.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
  }

  private static Map<String, Object> minimalDrug(String id, String name) {
    return new java.util.LinkedHashMap<>(
        Map.of(
            "productId",
            id,
            "productName",
            name,
            "prescriptionRequired",
            false,
            "package",
            "Strip",
            "mrp",
            25));
  }

  private static Map<String, Object> minimalFmcg(String id, String name) {
    return Map.of("productId", id, "productName", name, "package", "Bottle", "type", "Soap");
  }

  private static Map<String, Object> fullDrug() {
    Map<String, Object> body =
        new java.util.LinkedHashMap<>(minimalDrug("DR100", "Crocin Advance"));
    body.put("mrp", 25.5);
    body.put("packagingType", "Strip");
    body.put("looselySellable", true);
    body.put("qtyUnit", "count");
    body.put("marketerAddress", "Mumbai");
    body.put("sourceFile", "sheet.csv");
    body.put("categories", List.of("Pain"));
    body.put("uses", List.of("Pain"));
    body.put("sideEffects", List.of("Nausea"));
    body.put("images", List.of("https://img"));
    body.put(
        "ingredients",
        List.of(Map.of("name", "Paracetamol", "strength", "500 mg", "amount", 500, "unit", "mg")));
    body.put("safety", List.of(Map.of("topic", "Liver", "level", "caution", "detail", "Limit")));
    body.put("facts", List.of(Map.of("label", "Habit", "value", "no")));
    body.put("questions", List.of(Map.of("question", "When?", "answer", "Night")));
    body.put(
        "interactions",
        List.of(
            Map.of(
                "drug",
                "Warfarin",
                "route",
                "oral",
                "severity",
                "moderate",
                "otherProduct",
                "OT1",
                "interactsWith",
                "blood",
                "detail",
                "Monitor")));
    return body;
  }

  private static Map<String, Object> fullFmcg() {
    Map<String, Object> body = new java.util.LinkedHashMap<>(minimalFmcg("OT1", "Daily Wash"));
    body.put("marketerAddress", "Mumbai");
    body.put("sourceFile", "fmcg.csv");
    body.put("categories", List.of("Skin"));
    body.put("highlights", List.of("Mild"));
    body.put("ingredients", List.of("Water"));
    body.put("benefits", List.of("Soft"));
    body.put("safety", List.of("External"));
    body.put("images", List.of("https://img"));
    body.put("mrp", 10);
    body.put("packagingType", "Bottle");
    body.put("looselySellable", false);
    body.put("qtyUnit", "ml");
    return body;
  }
}
