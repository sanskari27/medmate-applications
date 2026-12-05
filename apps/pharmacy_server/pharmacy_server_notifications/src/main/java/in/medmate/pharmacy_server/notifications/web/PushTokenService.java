package in.medmate.pharmacy_server.notifications.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.notifications.PushTokenRules;
import in.medmate.pharmacy_server.notifications.store.PushTokenStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod", "identity-it"})
public class PushTokenService {

    private final PushTokenStore tokens;
    private final Clock clock;

    public PushTokenService(PushTokenStore tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    public void save(AccountPrincipal actor, AccountType audience, JsonNode body) {
        require(actor, audience);
        PushTokenRules.Prepared prepared = PushTokenRules.prepare(body);
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        tokens.save(actor.id(), audience.name(), prepared.platform(), prepared.token(), clock.instant());
    }

    public void delete(AccountPrincipal actor, AccountType audience, JsonNode body) {
        require(actor, audience);
        PushTokenRules.Prepared prepared = PushTokenRules.prepare(body);
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        tokens.delete(actor.id(), audience.name(), prepared.token());
    }

    private static void require(AccountPrincipal actor, AccountType audience) {
        if (actor == null || actor.disabled() || actor.accountType() != audience) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
        }
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }
}
