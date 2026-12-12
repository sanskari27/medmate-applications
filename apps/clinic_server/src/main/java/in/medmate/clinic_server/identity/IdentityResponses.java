package in.medmate.clinic_server.identity;

import java.util.UUID;

public final class IdentityResponses {

    private IdentityResponses() {}

    public record Account(
            UUID id,
            String accountType,
            String role,
            String phone,
            String email,
            String displayName,
            UUID masterId,
            boolean pinConfigured) {

        static Account from(AccountPrincipal principal) {
            return new Account(
                    principal.id(),
                    principal.accountType().wire(),
                    principal.role() == null ? null : principal.role().wire(),
                    principal.phone(),
                    principal.email(),
                    principal.displayName(),
                    principal.masterId(),
                    principal.pinConfigured());
        }
    }

    public record Session(
            String accessToken,
            String tokenType,
            long expiresIn,
            String refreshToken,
            long refreshExpiresIn,
            Account account) {}

    public record Otp(String phone, String purpose, long expiresIn, boolean pinConfigured) {}

    public record SignOut(UUID accountId, boolean revoked) {}
}
