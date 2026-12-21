package in.medmate.pharmacy.feature.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.CatalogList;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Categories;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.CategoryResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPage;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPage;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProduct;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.StaffProducts;
import in.medmate.pharmacy.application.catalog.CatalogListService;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.application.catalog.CatalogWriteService;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CatalogControllersTest {

  private final CatalogSearchService search = mock(CatalogSearchService.class);
  private final CatalogProductService products = mock(CatalogProductService.class);
  private final CatalogListService lists = mock(CatalogListService.class);
  private final CatalogWriteService writes = mock(CatalogWriteService.class);
  private final ObjectMapper json = new ObjectMapper();
  private final Principal admin =
      new Principal(
          UUID.randomUUID(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of());

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void publicRoutesDelegate() {
    CatalogSearchController searchController = new CatalogSearchController(search);
    SearchResult result = new SearchResult(List.of(), List.of());
    when(search.search("crocin", "2")).thenReturn(result);
    assertThat(searchController.search("crocin", "2", null, null, null).getBody().data())
        .isSameAs(result);
    assertThat(searchController.search("crocin", "2", "  ", null, null).getBody().data())
        .isSameAs(result);
    CategoryResult category = new CategoryResult(List.of(), List.of(), 1, 5, 0);
    when(search.browse("Pain", "1", "5")).thenReturn(category);
    assertThat(searchController.search(null, null, "Pain", "1", "5").getBody().data())
        .isSameAs(category);

    CatalogProductController productController = new CatalogProductController(products);
    PublicProducts page = new PublicProducts(List.of(), List.of(), List.of("missing"));
    when(products.many("DR100,missing")).thenReturn(page);
    assertThat(productController.many("DR100,missing").getBody().data()).isSameAs(page);
    PublicProduct one = new PublicProduct(List.of(), List.of());
    when(products.one("DR100")).thenReturn(one);
    assertThat(productController.one("DR100").getBody().data()).isSameAs(one);
  }

  @Test
  void staffRoutesRequireAPrincipalAndReturnTheEnvelope() throws Exception {
    CurrentPrincipal.set(admin);
    CatalogStaffController controller = new CatalogStaffController(lists, writes);
    CatalogList list =
        new CatalogList(new DrugPage(List.of(), 1, 25, 0, 0), new FmcgPage(List.of(), 1, 25, 0, 0));
    when(lists.list(admin, "drug", "q", "any", "yes", "tab", "syrup", null, "gsk", "2", "10"))
        .thenReturn(list);
    assertThat(
            controller
                .list("drug", "q", "any", "yes", "tab", "syrup", null, "gsk", "2", "10")
                .getBody()
                .data())
        .isSameAs(list);
    Categories categories = new Categories(List.of("Pain"));
    when(lists.categories(admin)).thenReturn(categories);
    assertThat(controller.categories().getBody().data()).isSameAs(categories);

    StaffProducts created = new StaffProducts(List.of(), List.of());
    when(writes.createDrug(
            org.mockito.ArgumentMatchers.eq(admin), org.mockito.ArgumentMatchers.any()))
        .thenReturn(created);
    assertThat(controller.createDrug(json.readTree("{\"productId\":\"DR100\"}")).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.createFmcg(json.readTree("[]")).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    when(writes.updateDrug(
            org.mockito.ArgumentMatchers.eq(admin),
            org.mockito.ArgumentMatchers.eq("DR100"),
            org.mockito.ArgumentMatchers.any()))
        .thenReturn(created);
    when(writes.updateFmcg(
            org.mockito.ArgumentMatchers.eq(admin),
            org.mockito.ArgumentMatchers.eq("OT1"),
            org.mockito.ArgumentMatchers.any()))
        .thenReturn(created);
    assertThat(controller.updateDrug("DR100", json.readTree("null")).getStatusCode().value())
        .isEqualTo(200);
    assertThat(controller.updateFmcg("OT1", json.readTree("{}")).getBody().data())
        .isSameAs(created);
    verify(writes)
        .createDrug(org.mockito.ArgumentMatchers.eq(admin), org.mockito.ArgumentMatchers.any());
  }

  @Test
  void missingPrincipalDoesNotReachTheService() {
    CatalogStaffController controller = new CatalogStaffController(lists, writes);
    assertThatThrownBy(
            () -> controller.list(null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void jsonObjectsAndConstructors() throws Exception {
    assertThat(JsonBodies.object(null)).isEmpty();
    assertThat(JsonBodies.object(json.readTree("[]"))).isEmpty();
    assertThat(JsonBodies.object(json.readTree("{\"productId\":\"DR100\",\"mrp\":25}")))
        .containsEntry("productId", "DR100");
    Constructor<?> constructor = JsonBodies.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }
}
