package in.medmate.clinic_server.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "it"})
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/signup/otp")
    public IdentityResponses.Otp signupOtp(@Valid @RequestBody SignupOtpRequest request) {
        return auth.sendSignup(request.displayName(), request.email(), request.phone());
    }

    @PostMapping("/auth/signup/verify")
    public IdentityResponses.Session signupVerify(@Valid @RequestBody CodeRequest request) {
        return auth.verifySignup(request.phone(), request.code());
    }

    @PostMapping("/auth/login/otp")
    public IdentityResponses.Otp loginOtp(@Valid @RequestBody PhoneRequest request) {
        return auth.sendLogin(request.phone());
    }

    @PostMapping("/auth/login/verify")
    public IdentityResponses.Session loginVerify(@Valid @RequestBody CodeRequest request) {
        return auth.verifyLogin(request.phone(), request.code());
    }

    @PostMapping("/auth/login/pin")
    public IdentityResponses.Session loginPin(@Valid @RequestBody PinLoginRequest request) {
        return auth.loginPin(request.phone(), request.pin());
    }

    @PostMapping("/auth/pin")
    public IdentityResponses.Account setPin(Authentication authentication, @Valid @RequestBody PinRequest request) {
        return auth.setPin(Current.require(authentication), request.pin());
    }

    @PostMapping("/auth/refresh")
    public IdentityResponses.Session refresh(@Valid @RequestBody RefreshRequest request) {
        return auth.refresh(request.refreshToken());
    }

    @PostMapping("/auth/sign-out")
    public IdentityResponses.SignOut signOut(@Valid @RequestBody RefreshRequest request) {
        return auth.signOut(request.refreshToken());
    }

    public record SignupOtpRequest(@NotBlank String displayName, @NotBlank String email, @NotBlank String phone) {}

    public record PhoneRequest(@NotBlank String phone) {}

    public record CodeRequest(@NotBlank String phone, @NotBlank String code) {}

    public record PinLoginRequest(@NotBlank String phone, @NotBlank String pin) {}

    public record PinRequest(@NotBlank String pin) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}
}
