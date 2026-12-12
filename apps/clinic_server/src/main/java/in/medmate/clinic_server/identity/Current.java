package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ApiProblem;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

public final class Current {

    private Current() {}

    public static AccountPrincipal require(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            return principal;
        }
        throw new ApiProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", "unauthorized", "Sign in is required.");
    }
}
