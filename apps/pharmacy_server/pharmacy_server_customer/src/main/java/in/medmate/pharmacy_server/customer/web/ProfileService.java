package in.medmate.pharmacy_server.customer.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.PartnerRules;
import in.medmate.pharmacy_server.customer.PrivacyRules;
import in.medmate.pharmacy_server.customer.ProfileRules;
import in.medmate.pharmacy_server.customer.store.ProfileStore;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.store.IdentityStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class ProfileService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final ProfileStore profiles;
    private final IdentityStore accounts;
    private final Clock clock;

    public ProfileService(ProfileStore profiles, IdentityStore accounts, Clock clock) {
        this.profiles = profiles;
        this.accounts = accounts;
        this.clock = clock;
    }

    public ProfileViews.ProfileResponse read(AccountPrincipal actor) {
        requireCustomer(actor);
        IdentityStore.AccountRow account = accounts.findAccount(actor.id()).orElseThrow(ProfileService::missing);
        return view(account.displayName(), profiles.find(actor.id()).orElse(null));
    }

    @Transactional
    public ProfileViews.ProfileResponse save(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        accounts.findAccount(actor.id()).orElseThrow(ProfileService::missing);
        ProfileRules.Prepared prepared = ProfileRules.prepare(body, today());
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        accounts.updateDisplayName(actor.id(), prepared.values().displayName());
        profiles.save(actor.id(), prepared.values(), clock.instant());
        return view(prepared.values().displayName(), profiles.find(actor.id()).orElseThrow(ProfileService::missing));
    }

    @Transactional
    public void delete(AccountPrincipal actor) {
        requireCustomer(actor);
        accounts.findAccount(actor.id()).orElseThrow(ProfileService::missing);
        profiles.delete(actor.id());
        accounts.setDisabled(actor.id(), true);
    }

    @Transactional
    public ProfileViews.InterestResponse interest(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        PartnerRules.Prepared prepared = PartnerRules.prepare(body);
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        UUID id = UUID.randomUUID();
        profiles.insertInterest(
                id,
                actor.id(),
                prepared.values().pharmacyName(),
                prepared.values().area(),
                prepared.values().phone(),
                clock.instant());
        return new ProfileViews.InterestResponse(id.toString());
    }

    public ProfileViews.PrivacyResponse readPrivacy(AccountPrincipal actor) {
        requireCustomer(actor);
        accounts.findAccount(actor.id()).orElseThrow(ProfileService::missing);
        return privacy(profiles.findPrivacy(actor.id()).orElse(null));
    }

    @Transactional
    public ProfileViews.PrivacyResponse savePrivacy(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        accounts.findAccount(actor.id()).orElseThrow(ProfileService::missing);
        PrivacyRules.Prepared prepared = PrivacyRules.prepare(body);
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        profiles.savePrivacy(actor.id(), prepared.values(), clock.instant());
        return privacy(profiles.findPrivacy(actor.id()).orElseThrow(ProfileService::missing));
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), INDIA);
    }

    private static ProfileViews.ProfileResponse view(String displayName, ProfileStore.ProfileRow row) {
        if (row == null) {
            return new ProfileViews.ProfileResponse(displayName, null, null, null, null, List.of(), null, null, null);
        }
        return new ProfileViews.ProfileResponse(
                displayName,
                row.email(),
                row.birthday() == null ? null : row.birthday().toString(),
                row.gender(),
                row.bloodGroup(),
                ProfileRules.split(row.allergies()),
                row.allergyNote(),
                row.emergencyName(),
                row.emergencyPhone());
    }

    private static ProfileViews.PrivacyResponse privacy(ProfileStore.PrivacyRow row) {
        if (row == null) {
            return new ProfileViews.PrivacyResponse(
                    new ProfileViews.PermissionFlags(false, false, false),
                    new ProfileViews.ConsentFlags(false, false, false, false));
        }
        return new ProfileViews.PrivacyResponse(
                new ProfileViews.PermissionFlags(row.location(), row.notifications(), row.camera()),
                new ProfileViews.ConsentFlags(row.health(), row.usage(), row.offers(), row.payments()));
    }

    private void requireCustomer(AccountPrincipal actor) {
        if (actor == null) {
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Sign in is required");
        }
        if (!CustomerAccess.allowed(actor)) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
        }
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Account was not found");
    }
}
