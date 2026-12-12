package in.medmate.clinic_server.identity;

import java.time.Clock;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "it"})
public class SessionIssuer {

    private final IdentityStore accounts;
    private final AccessTokens tokens;
    private final MedmateIdentityProperties properties;
    private final Clock clock;

    public SessionIssuer(
            IdentityStore accounts, AccessTokens tokens, MedmateIdentityProperties properties, Clock clock) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public IdentityResponses.Session issue(AccountPrincipal principal) {
        Instant now = clock.instant();
        String refresh = Secrets.randomToken();
        accounts.insertRefresh(
                Secrets.sha256(refresh),
                principal.id(),
                now.plusSeconds(properties.jwt().refreshSeconds()));
        return new IdentityResponses.Session(
                tokens.issue(principal.id(), now),
                "Bearer",
                properties.jwt().accessSeconds(),
                refresh,
                properties.jwt().refreshSeconds(),
                IdentityResponses.Account.from(principal));
    }
}
