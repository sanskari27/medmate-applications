package in.medmate.pharmacy.feature.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProduct;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogProductController {

  private final CatalogProductService products;

  public CatalogProductController(CatalogProductService products) {
    this.products = products;
  }

  @GetMapping("/api/products")
  public ResponseEntity<ApiResponse<PublicProducts>> many(
      @RequestParam(name = "ids", required = false) String ids) {
    return ResponseEntity.ok(ApiResponse.ok(products.many(ids)));
  }

  @GetMapping("/api/products/{productId}")
  public ResponseEntity<ApiResponse<PublicProduct>> one(@PathVariable String productId) {
    return ResponseEntity.ok(ApiResponse.ok(products.one(productId)));
  }
}
