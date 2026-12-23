package in.medmate.pharmacy.feature.stock;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.stock.StockAdjustmentService;
import in.medmate.pharmacy.application.stock.StockAdjustmentService.AdjustmentBody;
import in.medmate.pharmacy.application.stock.StockAdjustmentService.AdjustmentPage;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StockAdjustmentController {

  private final StockAdjustmentService adjustments;

  public StockAdjustmentController(StockAdjustmentService adjustments) {
    this.adjustments = adjustments;
  }

  @GetMapping("/pharmacy/stock-adjustments")
  public ResponseEntity<ApiResponse<AdjustmentPage>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String productId) {
    return ResponseEntity.ok(ApiResponse.ok(adjustments.list(page, size, productId)));
  }

  @PostMapping("/pharmacy/stock-adjustments")
  public ResponseEntity<ApiResponse<AdjustmentBody>> adjust(
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(adjustments.adjust(idempotencyKey, body)));
  }
}
