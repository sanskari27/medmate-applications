package in.medmate.pharmacy.feature.cart;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartService;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CartController {

  private final CartService carts;

  public CartController(CartService carts) {
    this.carts = carts;
  }

  @GetMapping("/api/v1/customer/cart")
  public ResponseEntity<ApiResponse<Cart>> get() {
    return ResponseEntity.ok(ApiResponse.ok(carts.get()));
  }

  @PutMapping("/api/v1/customer/cart/lines")
  public ResponseEntity<ApiResponse<Cart>> saveLine(@RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.saveLine(body)));
  }

  @DeleteMapping("/api/v1/customer/cart/lines/{productId}")
  public ResponseEntity<ApiResponse<Cart>> deleteLine(@PathVariable String productId) {
    return ResponseEntity.ok(ApiResponse.ok(carts.deleteLine(productId)));
  }

  @PutMapping("/api/v1/customer/cart/pharmacies")
  public ResponseEntity<ApiResponse<Cart>> savePharmacies(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.savePharmacies(body)));
  }

  @PutMapping("/api/v1/customer/cart/coupon")
  public ResponseEntity<ApiResponse<Cart>> saveCoupon(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.saveCoupon(body)));
  }

  @DeleteMapping("/api/v1/customer/cart/coupon")
  public ResponseEntity<ApiResponse<Cart>> deleteCoupon() {
    return ResponseEntity.ok(ApiResponse.ok(carts.deleteCoupon()));
  }

  @PutMapping("/api/v1/customer/cart/payment-method")
  public ResponseEntity<ApiResponse<Cart>> savePayment(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.savePayment(body)));
  }

  @PutMapping("/api/v1/customer/cart/delivery-type")
  public ResponseEntity<ApiResponse<Cart>> saveDelivery(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.saveDelivery(body)));
  }

  @PutMapping("/api/v1/customer/cart/prescription")
  public ResponseEntity<ApiResponse<Cart>> savePrescription(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(carts.savePrescription(body)));
  }
}
