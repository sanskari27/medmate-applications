package in.medmate.pharmacy_server.riders.web;

import in.medmate.pharmacy_server.identity.web.Current;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
public class RiderWorkRatesController {

    private final RiderWorkRatesService rates;

    public RiderWorkRatesController(RiderWorkRatesService rates) {
        this.rates = rates;
    }

    @GetMapping("/api/v1/rider/work-rates")
    public RiderViews.WorkRates readForRider(Authentication authentication) {
        return rates.readForRider(Current.require(authentication));
    }

    @GetMapping("/api/v1/admin/rider-work-rates")
    public RiderViews.WorkRates readForAdmin(Authentication authentication) {
        return rates.readForAdmin(Current.require(authentication));
    }

    @PutMapping("/api/v1/admin/rider-work-rates")
    public RiderViews.WorkRates save(Authentication authentication, @RequestBody RiderViews.WorkRates request) {
        return rates.save(Current.require(authentication), request);
    }
}
