package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProduct;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogProductService {

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;

  public CatalogProductService(DrugRepository drugs, FmcgRepository fmcg) {
    this.drugs = drugs;
    this.fmcg = fmcg;
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public PublicProducts many(String rawIds) {
    List<String> ids = CatalogIo.parse(() -> CatalogRules.ids(rawIds));
    try {
      Map<String, Drug> drugById = indexDrugs(drugs.findByProductIdIn(ids));
      Map<String, Fmcg> fmcgById = indexFmcg(fmcg.findByProductIdIn(ids));
      List<DrugPublic> drug = new ArrayList<>();
      List<FmcgPublic> fmcgRows = new ArrayList<>();
      List<String> missing = new ArrayList<>();
      for (String id : ids) {
        Drug foundDrug = drugById.get(id);
        Fmcg foundFmcg = fmcgById.get(id);
        if (foundDrug == null && foundFmcg == null) {
          missing.add(id);
        }
        if (foundDrug != null) {
          drug.add(CatalogViews.publicDrug(foundDrug));
        }
        if (foundFmcg != null) {
          fmcgRows.add(CatalogViews.publicFmcg(foundFmcg));
        }
      }
      return new PublicProducts(drug, fmcgRows, missing);
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public PublicProduct one(String rawId) {
    String id = CatalogIo.parse(() -> CatalogRules.pathId(rawId));
    try {
      var drug = drugs.findById(id);
      var fmcgRow = fmcg.findById(id);
      if (drug.isEmpty() && fmcgRow.isEmpty()) {
        throw ApiException.notFound("Product was not found");
      }
      return new PublicProduct(
          drug.map(CatalogViews::publicDrug).map(List::of).orElse(List.of()),
          fmcgRow.map(CatalogViews::publicFmcg).map(List::of).orElse(List.of()));
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  private static Map<String, Drug> indexDrugs(List<Drug> rows) {
    Map<String, Drug> byId = new HashMap<>();
    for (Drug row : rows) {
      byId.put(row.getProductId(), row);
    }
    return byId;
  }

  private static Map<String, Fmcg> indexFmcg(List<Fmcg> rows) {
    Map<String, Fmcg> byId = new HashMap<>();
    for (Fmcg row : rows) {
      byId.put(row.getProductId(), row);
    }
    return byId;
  }
}
