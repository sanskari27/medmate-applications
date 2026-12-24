package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.CatalogList;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Categories;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPage;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPage;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Listing;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.shared.security.Principal;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogListService {

  private static final Sort DRUG_SORT =
      Sort.by(Sort.Order.asc("productName"), Sort.Order.asc("productId"));
  private static final Sort FMCG_SORT =
      Sort.by(Sort.Order.asc("productName").nullsLast(), Sort.Order.asc("productId"));

  private final DrugRepository drugs;
  private final FmcgRepository fmcg;

  public CatalogListService(DrugRepository drugs, FmcgRepository fmcg) {
    this.drugs = drugs;
    this.fmcg = fmcg;
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public CatalogList list(
      Principal principal,
      String kind,
      String q,
      String displayName,
      String prescription,
      String form,
      String medicineType,
      String fmcgType,
      String marketer,
      String page,
      String size) {
    CatalogIo.require(StaffRight.CATALOG_READ, principal);
    Listing listing =
        CatalogIo.parse(
            () ->
                CatalogRules.listing(
                    kind,
                    q,
                    displayName,
                    prescription,
                    form,
                    medicineType,
                    fmcgType,
                    marketer,
                    page,
                    size));
    try {
      return new CatalogList(drugs(listing), fmcg(listing));
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  @Transactional(transactionManager = "catalogTransactionManager", readOnly = true)
  public Categories categories(Principal principal, String q, String limit) {
    CatalogIo.require(StaffRight.CATALOG_READ, principal);
    CatalogRules.CategoryQuery query = CatalogIo.parse(() -> CatalogRules.categoryQuery(q, limit));
    try {
      return new Categories(drugs.categoryLabels(query.from(), query.limit()));
    } catch (DataAccessException ex) {
      throw CatalogIo.fail(ex);
    }
  }

  private DrugPage drugs(Listing listing) {
    if (!listing.drugs()) {
      return new DrugPage(java.util.List.of(), listing.page(), listing.size(), 0, 0);
    }
    var pageable =
        listing.hasText()
            ? PageRequest.of(listing.page() - 1, listing.size())
            : PageRequest.of(listing.page() - 1, listing.size(), DRUG_SORT);
    var page =
        listing.hasText()
            ? drugs.listSearch(
                listing.exact(),
                listing.contains(),
                listing.prefix(),
                listing.displayToken(),
                listing.prescriptionToken(),
                listing.formLike(),
                listing.medicineTypeLike(),
                listing.marketerLike(),
                pageable)
            : drugs.list(
                false,
                listing.exact(),
                listing.contains(),
                listing.prefix(),
                listing.displayToken(),
                listing.prescriptionToken(),
                listing.formLike(),
                listing.medicineTypeLike(),
                listing.marketerLike(),
                pageable);
    return new DrugPage(
        page.getContent().stream().map(CatalogViews::drugSummary).toList(),
        listing.page(),
        listing.size(),
        page.getTotalElements(),
        missingDrugs(listing, page.getTotalElements()));
  }

  private FmcgPage fmcg(Listing listing) {
    if (!listing.fmcg()) {
      return new FmcgPage(java.util.List.of(), listing.page(), listing.size(), 0, 0);
    }
    var pageable =
        listing.hasText()
            ? PageRequest.of(listing.page() - 1, listing.size())
            : PageRequest.of(listing.page() - 1, listing.size(), FMCG_SORT);
    var page =
        listing.hasText()
            ? fmcg.listSearch(
                listing.exact(),
                listing.contains(),
                listing.prefix(),
                listing.displayToken(),
                listing.formLike(),
                listing.fmcgTypeLike(),
                listing.marketerLike(),
                pageable)
            : fmcg.list(
                false,
                listing.exact(),
                listing.contains(),
                listing.prefix(),
                listing.displayToken(),
                listing.formLike(),
                listing.fmcgTypeLike(),
                listing.marketerLike(),
                pageable);
    return new FmcgPage(
        page.getContent().stream().map(CatalogViews::fmcgSummary).toList(),
        listing.page(),
        listing.size(),
        page.getTotalElements(),
        missingFmcg(listing, page.getTotalElements()));
  }

  private long missingDrugs(Listing listing, long total) {
    if ("missing".equals(listing.displayToken())) {
      return total;
    }
    var pageable = listing.hasText() ? PageRequest.of(0, 1) : PageRequest.of(0, 1, DRUG_SORT);
    if (listing.hasText()) {
      return drugs
          .listSearch(
              listing.exact(),
              listing.contains(),
              listing.prefix(),
              "missing",
              listing.prescriptionToken(),
              listing.formLike(),
              listing.medicineTypeLike(),
              listing.marketerLike(),
              pageable)
          .getTotalElements();
    }
    return drugs
        .list(
            false,
            listing.exact(),
            listing.contains(),
            listing.prefix(),
            "missing",
            listing.prescriptionToken(),
            listing.formLike(),
            listing.medicineTypeLike(),
            listing.marketerLike(),
            pageable)
        .getTotalElements();
  }

  private long missingFmcg(Listing listing, long total) {
    if ("missing".equals(listing.displayToken())) {
      return total;
    }
    var pageable = listing.hasText() ? PageRequest.of(0, 1) : PageRequest.of(0, 1, FMCG_SORT);
    if (listing.hasText()) {
      return fmcg.listSearch(
              listing.exact(),
              listing.contains(),
              listing.prefix(),
              "missing",
              listing.formLike(),
              listing.fmcgTypeLike(),
              listing.marketerLike(),
              pageable)
          .getTotalElements();
    }
    return fmcg.list(
            false,
            listing.exact(),
            listing.contains(),
            listing.prefix(),
            "missing",
            listing.formLike(),
            listing.fmcgTypeLike(),
            listing.marketerLike(),
            pageable)
        .getTotalElements();
  }
}
