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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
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
    List<String> ids = drugHitIds(query, only);
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<String, DrugSummary> found = new LinkedHashMap<>();
    for (var drug : drugs.findByProductIdIn(ids)) {
      found.put(drug.getProductId(), CatalogViews.drugSummary(drug));
    }
    List<DrugSummary> rows = new ArrayList<>();
    for (String id : ids) {
      rows.add(found.get(id));
    }
    return rows;
  }

  private List<FmcgSummary> fmcg(Search query, Collection<String> only) {
    List<String> ids = fmcgHitIds(query, only);
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<String, FmcgSummary> found = new LinkedHashMap<>();
    for (var row : fmcg.findByProductIdIn(ids)) {
      found.put(row.getProductId(), CatalogViews.fmcgSummary(row));
    }
    List<FmcgSummary> rows = new ArrayList<>();
    for (String id : ids) {
      rows.add(found.get(id));
    }
    return rows;
  }

  private List<String> drugHitIds(Search query, Collection<String> only) {
    if (only == null) {
      return drugs.hitIds(
          query.exact(), query.contains(), query.prefix(), PageRequest.of(0, query.limit()));
    }
    return listedHits(
        only,
        query.limit(),
        page -> drugs.hitIds(query.exact(), query.contains(), query.prefix(), page));
  }

  private List<String> fmcgHitIds(Search query, Collection<String> only) {
    if (only == null) {
      return fmcg.hitIds(
          query.exact(), query.contains(), query.prefix(), PageRequest.of(0, query.limit()));
    }
    return listedHits(
        only,
        query.limit(),
        page -> fmcg.hitIds(query.exact(), query.contains(), query.prefix(), page));
  }

  private static List<String> listedHits(
      Collection<String> only, int limit, Function<PageRequest, List<String>> fetch) {
    Set<String> shown = only instanceof Set<?> ? cast(only) : new HashSet<>(only);
    List<String> kept = new ArrayList<>();
    int batch = Math.max(limit * 4, 40);
    for (int page = 0; kept.size() < limit; page++) {
      List<String> ids = fetch.apply(PageRequest.of(page, batch));
      if (ids.isEmpty()) {
        break;
      }
      for (String id : ids) {
        if (shown.contains(id)) {
          kept.add(id);
          if (kept.size() == limit) {
            break;
          }
        }
      }
      if (ids.size() < batch) {
        break;
      }
    }
    return kept;
  }

  @SuppressWarnings("unchecked")
  private static Set<String> cast(Collection<String> only) {
    return (Set<String>) only;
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
