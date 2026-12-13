package in.medmate.pharmacy.feature.notifications;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.notifications.PushTokenService;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PushTokenController {

  private final PushTokenService tokens;

  public PushTokenController(PushTokenService tokens) {
    this.tokens = tokens;
  }

  @PutMapping("/api/v1/customer/push-token")
  public ResponseEntity<ApiResponse<Void>> saveCustomer(
      @RequestBody(required = false) JsonNode body) {
    tokens.save(AccountKind.CUSTOMER, body);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @DeleteMapping("/api/v1/customer/push-token")
  public ResponseEntity<ApiResponse<Void>> deleteCustomer(
      @RequestBody(required = false) JsonNode body) {
    tokens.delete(AccountKind.CUSTOMER, body);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PutMapping("/api/v1/rider/push-token")
  public ResponseEntity<ApiResponse<Void>> saveRider(@RequestBody(required = false) JsonNode body) {
    tokens.save(AccountKind.RIDER, body);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @DeleteMapping("/api/v1/rider/push-token")
  public ResponseEntity<ApiResponse<Void>> deleteRider(
      @RequestBody(required = false) JsonNode body) {
    tokens.delete(AccountKind.RIDER, body);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }
}
