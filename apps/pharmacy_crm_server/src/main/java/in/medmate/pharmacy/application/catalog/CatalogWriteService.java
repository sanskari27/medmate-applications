package in.medmate.pharmacy.application.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.StaffProducts;
import in.medmate.pharmacy.application.stock.StockService;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.catalog.CatalogProduct;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.DrugDraft;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.domain.catalog.FmcgDraft;
import in.medmate.pharmacy.domain.identity.StaffRight;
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

  private static final TypeReference<Map<String, Object>> FIELDS = new TypeReference<>() {};

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;
  private final CatalogProductRepository products;
  private final AppClock clock;
  private final StaffAudit audit;
  private final StockService stock;
  private final ObjectMapper json;

  public CatalogWriteService(
      DrugRepository drugs,
      FmcgRepository fmcg,
      CatalogProductRepository products,
      AppClock clock,
      StaffAudit audit,
      StockService stock,
      ObjectMapper json) {
    this.drugs = drugs;
    this.fmcg = fmcg;
    this.products = products;
    this.clock = clock;
    this.audit = audit;
    this.stock = stock;
    this.json = json;
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts createDrug(Principal principal, Map<String, Object> body) {
    CatalogIo.require(StaffRight.CATALOG_ACT, principal);
    DrugDraft draft = CatalogIo.parse(() -> CatalogRules.drug(body));
    return insert(
        draft.productId(),
        () -> {
          products.save(new CatalogProduct(draft.productId()));
          Drug saved =
              drugs.saveAndFlush(Drug.create(draft, principal.accountId(), clock.instant()));
          log(draft.productId(), Map.of(), fields(CatalogViews.staffDrug(saved)));
          return new StaffProducts(List.of(CatalogViews.staffDrug(saved)), List.of());
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts updateDrug(Principal principal, String rawId, Map<String, Object> body) {
    CatalogIo.require(StaffRight.CATALOG_ACT, principal);
    String id = CatalogIo.parse(() -> CatalogRules.pathId(rawId));
    DrugDraft draft = CatalogIo.parse(() -> CatalogRules.drug(body));
    CatalogIo.check(() -> CatalogRules.same(id, draft.productId()));
    return change(
        () -> {
          Drug drug =
              drugs.lockById(id).orElseThrow(() -> ApiException.notFound("Product was not found"));
          Map<String, Object> before = fields(CatalogViews.staffDrug(drug));
          drug.replace(draft, principal.accountId(), clock.instant());
          Drug saved = drugs.saveAndFlush(drug);
          log(id, before, fields(CatalogViews.staffDrug(saved)));
          stock.followCatalog(CatalogViews.publicDrug(saved));
          return new StaffProducts(List.of(CatalogViews.staffDrug(saved)), List.of());
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts createFmcg(Principal principal, Map<String, Object> body) {
    CatalogIo.require(StaffRight.CATALOG_ACT, principal);
    FmcgDraft draft = CatalogIo.parse(() -> CatalogRules.fmcg(body));
    return insert(
        draft.productId(),
        () -> {
          products.save(new CatalogProduct(draft.productId()));
          Fmcg saved =
              fmcg.saveAndFlush(Fmcg.create(draft, principal.accountId(), clock.instant()));
          log(draft.productId(), Map.of(), fields(CatalogViews.staffFmcg(saved)));
          return new StaffProducts(List.of(), List.of(CatalogViews.staffFmcg(saved)));
        });
  }

  @Transactional(transactionManager = "catalogTransactionManager")
  public StaffProducts updateFmcg(Principal principal, String rawId, Map<String, Object> body) {
    CatalogIo.require(StaffRight.CATALOG_ACT, principal);
    String id = CatalogIo.parse(() -> CatalogRules.pathId(rawId));
    FmcgDraft draft = CatalogIo.parse(() -> CatalogRules.fmcg(body));
    CatalogIo.check(() -> CatalogRules.same(id, draft.productId()));
    return change(
        () -> {
          Fmcg row =
              fmcg.lockById(id).orElseThrow(() -> ApiException.notFound("Product was not found"));
          Map<String, Object> before = fields(CatalogViews.staffFmcg(row));
          row.replace(draft, principal.accountId(), clock.instant());
          Fmcg saved = fmcg.saveAndFlush(row);
          log(id, before, fields(CatalogViews.staffFmcg(saved)));
          stock.followCatalog(CatalogViews.publicFmcg(saved));
          return new StaffProducts(List.of(), List.of(CatalogViews.staffFmcg(saved)));
        });
  }

  /** The catalogue has taken the change, and the pharmacies' stock does not follow it yet. */
  private void log(String id, Map<String, Object> before, Map<String, Object> after) {
    audit.catalogue(AuditEntry.of("catalog.change", AuditFields.PRODUCT, id).change(before, after));
  }

  private Map<String, Object> fields(Object staffView) {
    return json.convertValue(staffView, FIELDS);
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
