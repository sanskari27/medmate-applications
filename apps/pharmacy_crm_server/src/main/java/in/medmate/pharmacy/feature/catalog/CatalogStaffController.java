package in.medmate.pharmacy.feature.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.CatalogList;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Categories;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.StaffProducts;
import in.medmate.pharmacy.application.catalog.CatalogListService;
import in.medmate.pharmacy.application.catalog.CatalogWriteService;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogStaffController {

  private final CatalogListService lists;
  private final CatalogWriteService writes;

  public CatalogStaffController(CatalogListService lists, CatalogWriteService writes) {
    this.lists = lists;
    this.writes = writes;
  }

  @GetMapping("/api/v1/catalog")
  public ResponseEntity<ApiResponse<CatalogList>> list(
      @RequestParam(required = false) String kind,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String displayName,
      @RequestParam(required = false) String prescription,
      @RequestParam(required = false) String form,
      @RequestParam(required = false) String medicineType,
      @RequestParam(required = false) String fmcgType,
      @RequestParam(required = false) String marketer,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            lists.list(
                CurrentPrincipal.require(),
                kind,
                q,
                displayName,
                prescription,
                form,
                medicineType,
                fmcgType,
                marketer,
                page,
                size)));
  }

  @GetMapping("/api/v1/catalog/categories")
  public ResponseEntity<ApiResponse<Categories>> categories(
      @RequestParam(required = false) String q, @RequestParam(required = false) String limit) {
    return ResponseEntity.ok(
        ApiResponse.ok(lists.categories(CurrentPrincipal.require(), q, limit)));
  }

  @PostMapping("/api/v1/catalog/drugs")
  public ResponseEntity<ApiResponse<StaffProducts>> createDrug(@RequestBody JsonNode body) {
    StaffProducts created = writes.createDrug(CurrentPrincipal.require(), JsonBodies.object(body));
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
  }

  @PutMapping("/api/v1/catalog/drugs/{productId}")
  public ResponseEntity<ApiResponse<StaffProducts>> updateDrug(
      @PathVariable String productId, @RequestBody JsonNode body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            writes.updateDrug(CurrentPrincipal.require(), productId, JsonBodies.object(body))));
  }

  @PostMapping("/api/v1/catalog/fmcg")
  public ResponseEntity<ApiResponse<StaffProducts>> createFmcg(@RequestBody JsonNode body) {
    StaffProducts created = writes.createFmcg(CurrentPrincipal.require(), JsonBodies.object(body));
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
  }

  @PutMapping("/api/v1/catalog/fmcg/{productId}")
  public ResponseEntity<ApiResponse<StaffProducts>> updateFmcg(
      @PathVariable String productId, @RequestBody JsonNode body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            writes.updateFmcg(CurrentPrincipal.require(), productId, JsonBodies.object(body))));
  }
}
