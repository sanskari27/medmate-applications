package in.medmate.pharmacy_server.riders.web;

import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.riders.RiderAccess;
import in.medmate.pharmacy_server.riders.RiderWorkRates;
import in.medmate.pharmacy_server.riders.store.RiderWorkRatesStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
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
        List<RiderWorkRates.StageDraft> drafts = drafts(request.dailyBonuses());
        String problem = RiderWorkRates.problem(request.perOrderRupees(), request.perKmRupees(), drafts);
        if (problem != null) {
            throw bad(problem);
        }
        RiderWorkRates.Amounts amounts = new RiderWorkRates.Amounts(
                request.perOrderRupees(), request.perKmRupees(), RiderWorkRates.stages(drafts));
        rates.save(amounts, clock.instant());
        return view(amounts);
    }

    private static List<RiderWorkRates.StageDraft> drafts(List<RiderViews.DailyBonus> bonuses) {
        if (bonuses == null) return List.of();
        List<RiderWorkRates.StageDraft> drafts = new ArrayList<>();
        for (RiderViews.DailyBonus bonus : bonuses) {
            if (bonus == null) {
                drafts.add(null);
            } else {
                drafts.add(new RiderWorkRates.StageDraft(bonus.orderCount(), bonus.bonusRupees()));
            }
        }
        return drafts;
    }

    private static RiderViews.WorkRates view(RiderWorkRates.Amounts amounts) {
        List<RiderViews.DailyBonus> bonuses = new ArrayList<>();
        if (amounts.dailyBonuses() != null) {
            for (RiderWorkRates.Stage stage : amounts.dailyBonuses()) {
                bonuses.add(new RiderViews.DailyBonus(stage.orderCount(), stage.bonusRupees()));
            }
        }
        return new RiderViews.WorkRates(amounts.perOrderRupees(), amounts.perKmRupees(), List.copyOf(bonuses));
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
