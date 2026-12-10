package in.medmate.clinic_server.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod"})
public class SessionIssuer {

    private final IdentityStore accounts;
    private final AccessTokens tokens;
    private final long accessSeconds;
    private final long refreshSeconds;

    public SessionIssuer(
            IdentityStore accounts,
            AccessTokens tokens,
            @Value("${medmate.jwt.access-seconds:900}") long accessSeconds,
            @Value("${medmate.jwt.refresh-seconds:2592000}") long refreshSeconds) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.accessSeconds = accessSeconds;
        this.refreshSeconds = refreshSeconds;
    }

    @Transactional
    public SessionResponse issue(AccountPrincipal principal, Instant now) {
        String refresh = Secrets.randomToken();
        accounts.insertRefresh(Secrets.sha256(refresh), principal.id(), now.plusSeconds(refreshSeconds));
        return new SessionResponse(
                tokens.issue(principal.id(), now), refresh, accessSeconds, AccountResponse.from(principal));
    }

    public record SessionResponse(String accessToken, String refreshToken, long expiresIn, AccountResponse account) {}

    public record AccountResponse(
            UUID id,
            String accountType,
            String phone,
            String displayName,
            UUID clinicId,
            String clinicRole,
            String verificationStatus,
            boolean pinSetupRequired,
            boolean disabled) {

        static AccountResponse from(AccountPrincipal principal) {
            boolean pinSetup = ClinicAccess.canSetPin(
                            principal.accountType(),
                            principal.clinicRole(),
                            principal.verificationStatus(),
                            principal.disabled())
                    && !principal.pinSet();
            return new AccountResponse(
                    principal.id(),
                    principal.accountType().wire(),
                    principal.phone(),
                    principal.displayName(),
                    principal.clinicId(),
                    principal.clinicRole() == null
                            ? null
                            : principal.clinicRole().wire(),
                    principal.verificationStatus() == null
                            ? null
                            : principal.verificationStatus().wire(),
                    pinSetup,
                    principal.disabled());
        }
    }
}
