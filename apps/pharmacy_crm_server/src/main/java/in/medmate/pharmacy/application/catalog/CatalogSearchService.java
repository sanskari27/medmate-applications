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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogSearchService {

  private static final Sort DRUG_SORT =
      Sort.by(
          Sort.Order.desc("pictured"), Sort.Order.asc("productName"), Sort.Order.asc("productId"));
  private static final Sort FMCG_SORT =
      Sort.by(
          Sort.Order.desc("pictured"),
          Sort.Order.asc("productName").nullsLast(),
          Sort.Order.asc("productId"));

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;

  public CatalogSearchService(DrugRepository drugs, FmcgRepository fmcg) {
    this.drugs = drugs;
    this.fmcg = fmcg;
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public SearchResult search(String q, String limit) {
    return search(q, limit, null);
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public SearchResult search(String q, String limit, Collection<String> only) {
    Search query = CatalogIo.parse(() -> CatalogRules.search(q, limit));
    if (only != null && only.isEmpty()) {
      return new SearchResult(List.of(), List.of());
    }
    try {
      return new SearchResult(drugHits(query, only), fmcg(query, only));
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public CategoryResult browse(String category, String page, String size) {
    return browse(category, page, size, null);
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public CategoryResult browse(String category, String page, String size, Collection<String> only) {
    Browse query = CatalogIo.parse(() -> CatalogRules.browse(category, page, size));
    if (only != null && only.isEmpty()) {
      return new CategoryResult(List.of(), List.of(), query.page(), query.size(), 0);
    }
    try {
      long drugTotal = drugCount(query.category(), only);
      long fmcgTotal = fmcgCount(query.category(), only);
      long total = drugTotal + fmcgTotal;
      if (total == 0) {
        SearchResult text =
            search(query.category(), String.valueOf(Math.min(query.size(), 50)), only);
        return new CategoryResult(
            text.drug(), text.fmcg(), 1, query.size(), text.drug().size() + text.fmcg().size());
      }
      long picturedDrugs = picturedDrugCount(query.category(), only);
      long picturedFmcg = picturedFmcgCount(query.category(), only);
      int skip = (query.page() - 1) * query.size();
      int remain = query.size();
      List<DrugSummary> drugRows = new ArrayList<>();
      List<FmcgSummary> fmcgRows = new ArrayList<>();
      Window window = takeDrugs(query.category(), skip, remain, 0, picturedDrugs, drugRows, only);
      window =
          takeFmcg(
              query.category(), window.skip(), window.remain(), 0, picturedFmcg, fmcgRows, only);
      window =
          takeDrugs(
              query.category(),
              window.skip(),
              window.remain(),
              (int) picturedDrugs,
              drugTotal - picturedDrugs,
              drugRows,
              only);
      takeFmcg(
          query.category(),
          window.skip(),
          window.remain(),
          (int) picturedFmcg,
          fmcgTotal - picturedFmcg,
          fmcgRows,
          only);
      return new CategoryResult(drugRows, fmcgRows, query.page(), query.size(), total);
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  private List<DrugSummary> drugHits(Search query, Collection<String> only) {
    var page = PageRequest.of(0, query.limit(), DRUG_SORT);
    var rows =
        only == null
            ? drugs.list(
                true,
                query.exact(),
                query.contains(),
                query.prefix(),
                "any",
                "any",
                null,
                null,
                null,
                page)
            : drugs.listAmong(
                true,
                query.exact(),
                query.contains(),
                query.prefix(),
                "any",
                "any",
                null,
                null,
                null,
                only,
                page);
    return rows.getContent().stream().map(CatalogViews::drugSummary).toList();
  }

  private List<FmcgSummary> fmcg(Search query, Collection<String> only) {
    var page = PageRequest.of(0, query.limit(), FMCG_SORT);
    var rows =
        only == null
            ? fmcg.list(
                true,
                query.exact(),
                query.contains(),
                query.prefix(),
                "any",
                null,
                null,
                null,
                page)
            : fmcg.listAmong(
                true,
                query.exact(),
                query.contains(),
                query.prefix(),
                "any",
                null,
                null,
                null,
                only,
                page);
    return rows.getContent().stream().map(CatalogViews::fmcgSummary).toList();
  }

  private long drugCount(String category, Collection<String> only) {
    return only == null
        ? drugs.countByCategory(category)
        : drugs.countByCategoryAmong(category, only);
  }

  private long fmcgCount(String category, Collection<String> only) {
    return only == null
        ? fmcg.countByCategory(category)
        : fmcg.countByCategoryAmong(category, only);
  }

  private long picturedDrugCount(String category, Collection<String> only) {
    return only == null
        ? drugs.countPicturedByCategory(category)
        : drugs.countPicturedByCategoryAmong(category, only);
  }

  private long picturedFmcgCount(String category, Collection<String> only) {
    return only == null
        ? fmcg.countPicturedByCategory(category)
        : fmcg.countPicturedByCategoryAmong(category, only);
  }

  private Window takeDrugs(
      String category,
      int skip,
      int remain,
      int offset,
      long count,
      List<DrugSummary> rows,
      Collection<String> only) {
    if (remain <= 0 || count <= 0) {
      return new Window(skip, remain);
    }
    if (skip >= count) {
      return new Window(skip - (int) count, remain);
    }
    int n = (int) Math.min(remain, count - skip);
    var page = new OffsetPages(offset + skip, n, DRUG_SORT);
    List<DrugSummary> found =
        (only == null
                ? drugs.byCategory(category, page)
                : drugs.byCategoryAmong(category, only, page))
            .stream().map(CatalogViews::drugSummary).toList();
    rows.addAll(found);
    return new Window(0, remain - found.size());
  }

  private Window takeFmcg(
      String category,
      int skip,
      int remain,
      int offset,
      long count,
      List<FmcgSummary> rows,
      Collection<String> only) {
    if (remain <= 0 || count <= 0) {
      return new Window(skip, remain);
    }
    if (skip >= count) {
      return new Window(skip - (int) count, remain);
    }
    int n = (int) Math.min(remain, count - skip);
    var page = new OffsetPages(offset + skip, n, FMCG_SORT);
    List<FmcgSummary> found =
        (only == null
                ? fmcg.byCategory(category, page)
                : fmcg.byCategoryAmong(category, only, page))
            .stream().map(CatalogViews::fmcgSummary).toList();
    rows.addAll(found);
    return new Window(0, remain - found.size());
  }

  private record Window(int skip, int remain) {}
}
