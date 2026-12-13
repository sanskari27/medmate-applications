package in.medmate.pharmacy.feature.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.catalog.CatalogSearchService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogSearchController {

  private final CatalogSearchService search;

  public CatalogSearchController(CatalogSearchService search) {
    this.search = search;
  }

  @GetMapping("/api/search")
  public ResponseEntity<ApiResponse<SearchResult>> search(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "limit", required = false) String limit) {
    return ResponseEntity.ok(ApiResponse.ok(search.search(q, limit)));
  }
}
