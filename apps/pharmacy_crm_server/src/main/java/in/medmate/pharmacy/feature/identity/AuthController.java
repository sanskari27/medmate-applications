package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.AccountViews.AccountView;
import in.medmate.pharmacy.application.identity.AuthService;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

  public record OtpSend(String phone, String accountType, String purpose) {}

  public record OtpVerify(String phone, String accountType, String purpose, String code) {}

  public record PinLogin(String phone, String accountType, String pin) {}

  public record PinSet(String pin, String refreshToken) {}

  public record Refresh(String refreshToken) {}

  public record Bootstrap(String phone) {}

  private final AuthService auth;

  public AuthController(AuthService auth) {
    this.auth = auth;
  }

  @PostMapping("/auth/otp/send")
  public ResponseEntity<ApiResponse<AuthService.OtpMode>> send(
      @RequestBody OtpSend body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.send(body.phone(), body.accountType(), body.purpose(), request.getRemoteAddr())));
  }

  @PostMapping("/auth/otp/verify")
  public ResponseEntity<ApiResponse<AuthService.Session>> verify(@RequestBody OtpVerify body) {
    return ResponseEntity.ok(
        ApiResponse.ok(auth.verify(body.phone(), body.accountType(), body.purpose(), body.code())));
  }

  @PostMapping("/auth/pin")
  public ResponseEntity<ApiResponse<AuthService.Session>> pin(
      @RequestBody PinLogin body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.pin(body.phone(), body.accountType(), body.pin(), request.getRemoteAddr())));
  }

  @PostMapping("/auth/pin/set")
  public ResponseEntity<ApiResponse<AccountView>> setPin(@RequestBody PinSet body) {
    return ResponseEntity.ok(
        ApiResponse.ok(auth.setPin(CurrentPrincipal.require(), body.pin(), body.refreshToken())));
  }

  @PostMapping("/auth/refresh")
  public ResponseEntity<ApiResponse<AuthService.Session>> refresh(@RequestBody Refresh body) {
    return ResponseEntity.ok(ApiResponse.ok(auth.refresh(body.refreshToken())));
  }

  @PostMapping("/auth/sign-out")
  public ResponseEntity<ApiResponse<Void>> signOut(@RequestBody Refresh body) {
    auth.signOut(body.refreshToken());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/auth/admin-bootstrap")
  public ResponseEntity<ApiResponse<AuthService.BootstrapResult>> bootstrap(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
      @RequestBody Bootstrap body) {
    return ResponseEntity.ok(ApiResponse.ok(auth.bootstrap(authorization, body.phone())));
  }
}
