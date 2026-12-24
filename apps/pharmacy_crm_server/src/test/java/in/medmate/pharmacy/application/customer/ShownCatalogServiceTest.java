package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.CategoryResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProduct;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ShownCatalogServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final CatalogSearchService search = mock(CatalogSearchService.class);
  private final CatalogProductService products = mock(CatalogProductService.class);
  private final InventoryProductRepository stock = mock(InventoryProductRepository.class);
  private final ShownCatalogService shown =
      new ShownCatalogService(
          search, products, stock, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void customersAndAnonymousSeeOnlyListedProducts() {
    SearchResult listed = new SearchResult(List.of(), List.of());
    when(stock.listedOnline("2026-12")).thenReturn(List.of("DR1", "FM2"));
    when(search.search("crocin", "5", Set.of("DR1", "FM2"))).thenReturn(listed);
    assertThat(shown.search("crocin", "5")).isSameAs(listed);

    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.CUSTOMER,
            null,
            false,
            false,
            null,
            List.of(),
            List.of()));
    CategoryResult page = new CategoryResult(List.of(), List.of(), 1, 5, 0);
    when(search.browse("Pain", "1", "5", Set.of("DR1", "FM2"))).thenReturn(page);
    assertThat(shown.browse("Pain", "1", "5")).isSameAs(page);
    verify(stock, times(1)).listedOnline("2026-12");
    when(stock.listedOnline(any(), any()))
        .thenAnswer(
            call ->
                call.<Collection<String>>getArgument(1).stream()
                    .filter(Set.of("DR1", "FM2")::contains)
                    .toList());

    DrugPublic kept = drug("DR1");
    DrugPublic hidden = drug("DR2");
    FmcgPublic soap = fmcg("FM1");
    FmcgPublic keptSoap = fmcg("FM2");
    when(products.many("DR1,DR2,FM1,FM2,GONE"))
        .thenReturn(
            new PublicProducts(List.of(kept, hidden), List.of(soap, keptSoap), List.of("GONE")));
    var many = shown.many("DR1,DR2,FM1,FM2,GONE");
    assertThat(many.drug()).containsExactly(kept);
    assertThat(many.fmcg()).containsExactly(keptSoap);
    assertThat(many.missing()).containsExactly("GONE", "DR2", "FM1");
    when(products.many("FM1"))
        .thenReturn(new PublicProducts(List.of(), List.of(soap), List.of("FM1")));
    assertThat(shown.many("FM1").missing()).containsExactly("FM1");

    when(products.many("GONE"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("GONE")));
    assertThat(shown.many("GONE").missing()).containsExactly("GONE");

    when(products.one("DR1")).thenReturn(new PublicProduct(List.of(kept), List.of()));
    assertThat(shown.one("DR1").drug()).containsExactly(kept);
    when(products.one("DR2")).thenReturn(new PublicProduct(List.of(hidden), List.of()));
    assertThatThrownBy(() -> shown.one("DR2"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Product was not found");
  }

  @Test
  void theListOfShownProductsIsReadAgainAfterAWhile() {
    Clock moving = mock(Clock.class);
    when(moving.getZone()).thenReturn(ZoneOffset.UTC);
    when(moving.instant()).thenReturn(NOW);
    ShownCatalogService later =
        new ShownCatalogService(search, products, stock, new AppClock(moving));
    later.search("crocin", "5");
    later.search("crocin", "5");
    verify(stock, times(1)).listedOnline(any());
    when(moving.instant()).thenReturn(NOW.plusSeconds(3600));
    later.search("crocin", "5");
    verify(stock, times(2)).listedOnline(any());
  }

  @Test
  void staffStillSearchTheWholeCatalog() {
    SearchResult all = new SearchResult(List.of(), List.of());
    when(search.search("crocin", "5")).thenReturn(all);
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    assertThat(shown.search("crocin", "5")).isSameAs(all);
    verify(stock, never()).listedOnline(any());

    CategoryResult page = new CategoryResult(List.of(), List.of(), 1, 5, 0);
    when(search.browse("Pain", "1", "5")).thenReturn(page);
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_OWNER,
            UUID.randomUUID(),
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    assertThat(shown.browse("Pain", "1", "5")).isSameAs(page);

    PublicProducts found = new PublicProducts(List.of(drug("DR2")), List.of(), List.of());
    when(products.many("DR2")).thenReturn(found);
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of("support")));
    assertThat(shown.many("DR2")).isSameAs(found);

    PublicProduct one = new PublicProduct(List.of(drug("DR2")), List.of());
    when(products.one("DR2")).thenReturn(one);
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_STAFF,
            UUID.randomUUID(),
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    assertThat(shown.one("DR2")).isSameAs(one);

    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.CUSTOMER,
            null,
            true,
            false,
            null,
            List.of(),
            List.of()));
    when(stock.listedOnline("2026-12")).thenReturn(List.of());
    when(search.search(eq("crocin"), eq("5"), eq(Set.of())))
        .thenReturn(new SearchResult(List.of(), List.of()));
    assertThat(shown.search("crocin", "5").drug()).isEmpty();
  }

  private static DrugPublic drug(String id) {
    return new DrugPublic(
        id, "Catalog", null, null, null, null, null, null, null, null, "strip", null, null, null,
        null, null, false, null, null, null, null, false, List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
  }

  private static FmcgPublic fmcg(String id) {
    return new FmcgPublic(
        id, "Goods", null, null, null, null, "bottle", null, null, null, null, null, null, null,
        null, null, null, false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
  }
}
