package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.AccountViews.AccountView;
import in.medmate.pharmacy.application.identity.AuthService;
import in.medmate.pharmacy.application.identity.Bootstrap;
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

  public record BootstrapBody(String phone, String action) {}

  public record Recovery(String phone, String code) {}

  private final AuthService auth;
  private final Bootstrap bootstrap;

  public AuthController(AuthService auth, Bootstrap bootstrap) {
    this.auth = auth;
    this.bootstrap = bootstrap;
  }

  @PostMapping("/auth/otp/send")
  public ResponseEntity<ApiResponse<AuthService.OtpMode>> send(
      @RequestBody OtpSend body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.send(body.phone(), body.accountType(), body.purpose(), request.getRemoteAddr())));
  }

  @PostMapping("/auth/otp/verify")
  public ResponseEntity<ApiResponse<AuthService.Session>> verify(
      @RequestBody OtpVerify body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.verify(
                body.phone(), body.accountType(), body.purpose(), body.code(), agent(request))));
  }

  @PostMapping("/auth/pin")
  public ResponseEntity<ApiResponse<AuthService.Session>> pin(
      @RequestBody PinLogin body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.pin(
                body.phone(),
                body.accountType(),
                body.pin(),
                request.getRemoteAddr(),
                agent(request))));
  }

  /** An admin signs in with a recovery code while no SMS arrives. */
  @PostMapping("/auth/recovery")
  public ResponseEntity<ApiResponse<AuthService.Session>> recovery(
      @RequestBody Recovery body, HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            auth.recover(body.phone(), body.code(), request.getRemoteAddr(), agent(request))));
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
  public ResponseEntity<ApiResponse<Bootstrap.Result>> bootstrap(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
      @RequestBody BootstrapBody body,
      HttpServletRequest request) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            bootstrap.run(authorization, body.phone(), body.action(), request.getRemoteAddr())));
  }

  private static String agent(HttpServletRequest request) {
    return request.getHeader(HttpHeaders.USER_AGENT);
  }
}
