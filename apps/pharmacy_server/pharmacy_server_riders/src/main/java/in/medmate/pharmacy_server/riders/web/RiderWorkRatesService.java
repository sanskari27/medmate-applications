package in.medmate.pharmacy_server.riders.web;

import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.riders.RiderAccess;
import in.medmate.pharmacy_server.riders.RiderWorkRates;
import in.medmate.pharmacy_server.riders.store.RiderWorkRatesStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class RiderWorkRatesService {

    private final RiderWorkRatesStore rates;
    private final Clock clock;

    public RiderWorkRatesService(RiderWorkRatesStore rates, Clock clock) {
        this.rates = rates;
        this.clock = clock;
    }

    public RiderViews.WorkRates readForRider(AccountPrincipal actor) {
        if (!RiderAccess.allowed(actor)) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "A rider account is required");
        }
        return view(rates.read());
    }

    public RiderViews.WorkRates readForAdmin(AccountPrincipal actor) {
        requireCompliance(actor);
        return view(rates.read());
    }

    @Transactional
    public RiderViews.WorkRates save(AccountPrincipal actor, RiderViews.WorkRates request) {
        requireCompliance(actor);
        if (request == null) {
            throw bad("Rates are required");
        }
        RiderWorkRates.Amounts amounts =
                new RiderWorkRates.Amounts(request.perOrderRupees(), request.perKmRupees(), request.dailyBonusRupees());
        String problem = RiderWorkRates.problem(amounts);
        if (problem != null) {
            throw bad(problem);
        }
        rates.save(amounts, clock.instant());
        return view(amounts);
    }

    private static RiderViews.WorkRates view(RiderWorkRates.Amounts amounts) {
        return new RiderViews.WorkRates(amounts.perOrderRupees(), amounts.perKmRupees(), amounts.dailyBonusRupees());
    }

    private static void requireCompliance(AccountPrincipal actor) {
        if (!Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "compliance")) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "Compliance review is not allowed");
        }
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }
}
