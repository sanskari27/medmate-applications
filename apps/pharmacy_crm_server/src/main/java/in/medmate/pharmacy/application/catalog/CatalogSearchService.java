package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.CategoryResult;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Browse;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Search;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogSearchService {

  private static final Sort DRUG_SORT =
      Sort.by(Sort.Order.asc("productName"), Sort.Order.asc("productId"));
  private static final Sort FMCG_SORT =
      Sort.by(Sort.Order.asc("productName").nullsLast(), Sort.Order.asc("productId"));

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;

  public CatalogSearchService(DrugRepository drugs, FmcgRepository fmcg) {
    this.drugs = drugs;
    this.fmcg = fmcg;
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public SearchResult search(String q, String limit) {
    Search query = CatalogIo.parse(() -> CatalogRules.search(q, limit));
    try {
      return new SearchResult(
          drugs
              .list(
                  true,
                  query.exact(),
                  query.contains(),
                  query.prefix(),
                  "any",
                  "any",
                  null,
                  null,
                  null,
                  PageRequest.of(0, query.limit(), DRUG_SORT))
              .getContent()
              .stream()
              .map(CatalogViews::drugSummary)
              .toList(),
          fmcg(query));
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public CategoryResult browse(String category, String page, String size) {
    Browse query = CatalogIo.parse(() -> CatalogRules.browse(category, page, size));
    try {
      long drugTotal = drugs.countByCategory(query.category());
      long fmcgTotal = fmcg.countByCategory(query.category());
      long total = drugTotal + fmcgTotal;
      if (total == 0) {
        SearchResult text = search(query.category(), String.valueOf(Math.min(query.size(), 50)));
        return new CategoryResult(
            text.drug(), text.fmcg(), 1, query.size(), text.drug().size() + text.fmcg().size());
      }
      int from = (query.page() - 1) * query.size();
      List<DrugSummary> drugRows = List.of();
      List<FmcgSummary> fmcgRows = List.of();
      if (from < drugTotal) {
        drugRows =
            drugs
                .byCategory(query.category(), new OffsetPages(from, query.size(), DRUG_SORT))
                .stream()
                .map(CatalogViews::drugSummary)
                .toList();
        int remain = query.size() - drugRows.size();
        if (remain > 0 && fmcgTotal > 0) {
          fmcgRows =
              fmcg.byCategory(query.category(), new OffsetPages(0, remain, FMCG_SORT)).stream()
                  .map(CatalogViews::fmcgSummary)
                  .toList();
        }
      } else if (fmcgTotal > 0) {
        int offset = (int) (from - drugTotal);
        fmcgRows =
            fmcg
                .byCategory(query.category(), new OffsetPages(offset, query.size(), FMCG_SORT))
                .stream()
                .map(CatalogViews::fmcgSummary)
                .toList();
      }
      return new CategoryResult(drugRows, fmcgRows, query.page(), query.size(), total);
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  private List<FmcgSummary> fmcg(Search query) {
    return fmcg
        .list(
            true,
            query.exact(),
            query.contains(),
            query.prefix(),
            "any",
            null,
            null,
            null,
            PageRequest.of(0, query.limit(), FMCG_SORT))
        .getContent()
        .stream()
        .map(CatalogViews::fmcgSummary)
        .toList();
  }
}
