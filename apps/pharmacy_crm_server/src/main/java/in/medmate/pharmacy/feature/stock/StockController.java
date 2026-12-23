package in.medmate.pharmacy.feature.stock;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.stock.StockService;
import in.medmate.pharmacy.application.stock.StockService.InventoryBody;
import in.medmate.pharmacy.application.stock.StockService.InventoryPage;
import in.medmate.pharmacy.application.stock.StockService.MedicineSearch;
import in.medmate.pharmacy.application.stock.StockService.PurchaseBody;
import in.medmate.pharmacy.application.stock.StockService.PurchasePage;
import in.medmate.pharmacy.application.stock.StockService.RackPage;
import in.medmate.pharmacy.application.stock.StockService.Validation;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StockController {

  private final StockService stock;

  public StockController(StockService stock) {
    this.stock = stock;
  }

  @GetMapping("/pharmacy/purchases")
  public ResponseEntity<ApiResponse<PurchasePage>> listPurchases(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String productId,
      @RequestParam(required = false) String distributorId) {
    return ResponseEntity.ok(
        ApiResponse.ok(stock.listPurchases(page, size, q, from, to, productId, distributorId)));
  }

  @GetMapping(value = "/pharmacy/purchases/export", produces = "text/csv")
  public ResponseEntity<String> exportPurchases(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String productId,
      @RequestParam(required = false) String distributorId) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(stock.exportPurchases(q, from, to, productId, distributorId));
  }

  @GetMapping("/pharmacy/purchases/{id}")
  public ResponseEntity<ApiResponse<PurchaseBody>> getPurchase(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(stock.getPurchase(id)));
  }

  @PostMapping("/pharmacy/purchases")
  public ResponseEntity<ApiResponse<PurchaseBody>> createPurchase(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(stock.createPurchase(body)));
  }

  @PostMapping("/pharmacy/purchases/{id}/returns")
  public ResponseEntity<ApiResponse<PurchaseBody>> returnPurchase(
      @PathVariable String id,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(stock.returnPurchase(id, idempotencyKey, body)));
  }

  @GetMapping("/pharmacy/inventory")
  public ResponseEntity<ApiResponse<InventoryPage>> listInventory(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String filter) {
    return ResponseEntity.ok(ApiResponse.ok(stock.listInventory(page, size, q, filter)));
  }

  @GetMapping(value = "/pharmacy/inventory/export", produces = "text/csv")
  public ResponseEntity<String> exportInventory(
      @RequestParam(required = false) String q, @RequestParam(required = false) String filter) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(stock.exportInventory(q, filter));
  }

  @GetMapping("/pharmacy/inventory/{productId}")
  public ResponseEntity<ApiResponse<InventoryBody>> getInventory(@PathVariable String productId) {
    return ResponseEntity.ok(ApiResponse.ok(stock.getInventory(productId)));
  }

  @PatchMapping("/pharmacy/inventory/{productId}")
  public ResponseEntity<ApiResponse<InventoryBody>> reorder(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.reorder(productId, body)));
  }

  @PutMapping("/pharmacy/inventory/{productId}/sell-loose")
  public ResponseEntity<ApiResponse<InventoryBody>> sellLoose(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.sellLoose(productId, body)));
  }

  @PutMapping("/pharmacy/inventory/{productId}/online-sellable")
  public ResponseEntity<ApiResponse<InventoryBody>> onlineSellable(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.onlineSellable(productId, body)));
  }

  @PutMapping("/pharmacy/inventory/{productId}/hsn")
  public ResponseEntity<ApiResponse<InventoryBody>> hsn(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.hsn(productId, body)));
  }

  @PutMapping("/pharmacy/inventory/{productId}/online-price")
  public ResponseEntity<ApiResponse<InventoryBody>> onlinePrice(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.onlinePrice(productId, body)));
  }

  @DeleteMapping("/pharmacy/inventory/{productId}/online-price")
  public ResponseEntity<ApiResponse<InventoryBody>> clearOnlinePrice(
      @PathVariable String productId) {
    return ResponseEntity.ok(ApiResponse.ok(stock.clearOnlinePrice(productId)));
  }

  @GetMapping("/pharmacy/racks")
  public ResponseEntity<ApiResponse<RackPage>> listRacks(
      @RequestParam(required = false) String page, @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(stock.listRacks(page, size)));
  }

  @GetMapping(value = "/pharmacy/racks/export", produces = "text/csv")
  public ResponseEntity<String> exportRacks(@RequestParam(required = false) String q) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(stock.exportRacks(q));
  }

  @PostMapping("/pharmacy/racks")
  public ResponseEntity<ApiResponse<RackPage>> createRack(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(stock.createRack(body)));
  }

  @PatchMapping("/pharmacy/inventory/{productId}/location")
  public ResponseEntity<ApiResponse<InventoryBody>> location(
      @PathVariable String productId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.location(productId, body)));
  }

  @PostMapping("/pharmacy/inventory/location/bulk")
  public ResponseEntity<ApiResponse<RackPage>> bulkLocation(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.bulkLocation(body)));
  }

  @GetMapping("/pharmacy/medicines/search")
  public ResponseEntity<ApiResponse<MedicineSearch>> search(
      @RequestParam(required = false) String q, @RequestParam(required = false) String limit) {
    return ResponseEntity.ok(ApiResponse.ok(stock.search(q, limit)));
  }

  @PostMapping("/pharmacy/medicines/validate")
  public ResponseEntity<ApiResponse<Validation>> validate(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(stock.validate(body)));
  }
}
