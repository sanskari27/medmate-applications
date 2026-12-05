package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.web.Current;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
public class RiderLocationController {

    private final RiderLocationService locations;

    public RiderLocationController(RiderLocationService locations) {
        this.locations = locations;
    }

    @PostMapping("/api/v1/rider/location")
    public RiderViews.LocationResponse ping(Authentication authentication, @RequestBody JsonNode body) {
        return locations.ping(Current.require(authentication), body);
    }
}
