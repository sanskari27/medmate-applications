package in.medmate.pharmacy.application.customer;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.CategoryResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProduct;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogIo;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShownCatalogService {

  private final CatalogSearchService search;
  private final CatalogProductService products;
  private final InventoryProductRepository stock;
  private final AppClock clock;

  public ShownCatalogService(
      CatalogSearchService search,
      CatalogProductService products,
      InventoryProductRepository stock,
      AppClock clock) {
    this.search = search;
    this.products = products;
    this.stock = stock;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public SearchResult search(String q, String limit) {
    if (fullCatalog()) {
      return search.search(q, limit);
    }
    return search.search(q, limit, listed());
  }

  @Transactional(readOnly = true)
  public CategoryResult browse(String category, String page, String size) {
    if (fullCatalog()) {
      return search.browse(category, page, size);
    }
    return search.browse(category, page, size, listed());
  }

  @Transactional(readOnly = true)
  public PublicProducts many(String ids) {
    PublicProducts found = products.many(ids);
    if (fullCatalog()) {
      return found;
    }
    Set<String> shown = new HashSet<>(listed());
    List<DrugPublic> drugs = new ArrayList<>();
    List<FmcgPublic> goods = new ArrayList<>();
    List<String> missing = new ArrayList<>(found.missing());
    for (DrugPublic drug : found.drug()) {
      if (shown.contains(drug.productId())) {
        drugs.add(drug);
      } else {
        missing.add(drug.productId());
      }
    }
    for (FmcgPublic row : found.fmcg()) {
      if (shown.contains(row.productId())) {
        goods.add(row);
      } else if (!missing.contains(row.productId())) {
        missing.add(row.productId());
      }
    }
    return new PublicProducts(drugs, goods, missing);
  }

  @Transactional(readOnly = true)
  public PublicProduct one(String productId) {
    PublicProduct found = products.one(productId);
    if (fullCatalog()) {
      return found;
    }
    String id = CatalogIo.parse(() -> CatalogRules.pathId(productId));
    if (!listed().contains(id)) {
      throw ApiException.notFound("Product was not found");
    }
    return found;
  }

  private List<String> listed() {
    return stock.listedOnline(clock.month().toString());
  }

  private static boolean fullCatalog() {
    Principal principal = CurrentPrincipal.current();
    if (principal == null || principal.disabled()) {
      return false;
    }
    return principal.kind() == AccountKind.ADMIN
        || principal.kind() == AccountKind.PLATFORM_STAFF
        || principal.kind() == AccountKind.PHARMACY_OWNER
        || principal.kind() == AccountKind.PHARMACY_STAFF;
  }
}
