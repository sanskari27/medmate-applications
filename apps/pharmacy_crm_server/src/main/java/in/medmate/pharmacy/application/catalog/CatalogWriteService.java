package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.StaffProducts;
import in.medmate.pharmacy.application.stock.StockService;
import in.medmate.pharmacy.domain.catalog.CatalogProduct;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.DrugDraft;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.domain.catalog.FmcgDraft;
import in.medmate.pharmacy.persistence.catalog.CatalogProductRepository;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogWriteService {

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;
  private final CatalogProductRepository products;
  private final AppClock clock;
  private final StockService stock;

  public CatalogWriteService(
      DrugRepository drugs,
      FmcgRepository fmcg,
      CatalogProductRepository products,
      AppClock clock,
      StockService stock) {
    this.drugs = drugs;
    this.fmcg = fmcg;
    this.products = products;
    this.clock = clock;
    this.stock = stock;
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts createDrug(Principal principal, Map<String, Object> body) {
    CatalogIo.requireEditor(principal);
    DrugDraft draft = CatalogIo.parse(() -> CatalogRules.drug(body));
    return insert(
        draft.productId(),
        () -> {
          products.save(new CatalogProduct(draft.productId()));
          Drug saved = drugs.save(Drug.create(draft, principal.accountId(), clock.instant()));
          return new StaffProducts(List.of(CatalogViews.staffDrug(saved)), List.of());
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts updateDrug(Principal principal, String rawId, Map<String, Object> body) {
    CatalogIo.requireEditor(principal);
    String id = CatalogIo.parse(() -> CatalogRules.pathId(rawId));
    DrugDraft draft = CatalogIo.parse(() -> CatalogRules.drug(body));
    CatalogIo.check(() -> CatalogRules.same(id, draft.productId()));
    return change(
        () -> {
          Drug drug =
              drugs.findById(id).orElseThrow(() -> ApiException.notFound("Product was not found"));
          drug.replace(draft, principal.accountId(), clock.instant());
          StaffProducts saved =
              new StaffProducts(List.of(CatalogViews.staffDrug(drugs.save(drug))), List.of());
          stock.followCatalogLoose(id, draft.looselySellable());
          return saved;
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts createFmcg(Principal principal, Map<String, Object> body) {
    CatalogIo.requireEditor(principal);
    FmcgDraft draft = CatalogIo.parse(() -> CatalogRules.fmcg(body));
    return insert(
        draft.productId(),
        () -> {
          products.save(new CatalogProduct(draft.productId()));
          Fmcg saved = fmcg.save(Fmcg.create(draft, principal.accountId(), clock.instant()));
          return new StaffProducts(List.of(), List.of(CatalogViews.staffFmcg(saved)));
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts updateFmcg(Principal principal, String rawId, Map<String, Object> body) {
    CatalogIo.requireEditor(principal);
    String id = CatalogIo.parse(() -> CatalogRules.pathId(rawId));
    FmcgDraft draft = CatalogIo.parse(() -> CatalogRules.fmcg(body));
    CatalogIo.check(() -> CatalogRules.same(id, draft.productId()));
    return change(
        () -> {
          Fmcg row =
              fmcg.findById(id).orElseThrow(() -> ApiException.notFound("Product was not found"));
          row.replace(draft, principal.accountId(), clock.instant());
          StaffProducts saved =
              new StaffProducts(List.of(), List.of(CatalogViews.staffFmcg(fmcg.save(row))));
          stock.followCatalogLoose(id, draft.looselySellable());
          return saved;
        });
  }

  private <T> T insert(String productId, Supplier<T> save) {
    if (products.existsById(productId)) {
      throw ApiException.conflict("Product already exists");
    }
    try {
      return save.get();
    } catch (DataIntegrityViolationException ex) {
      throw ApiException.conflict("Product already exists");
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  private <T> T change(Supplier<T> save) {
    try {
      return save.get();
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }
}
