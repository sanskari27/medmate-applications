package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.riders.live.LocationBus;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod", "identity-it"})
public class RiderLocationService {

    private final RiderLive live;
    private final RiderLocationIndex locations;
    private final LocationBus bus;
    private final Clock clock;

    public RiderLocationService(RiderLive live, RiderLocationIndex locations, LocationBus bus, Clock clock) {
        this.live = live;
        this.locations = locations;
        this.bus = bus;
        this.clock = clock;
    }

    public RiderViews.LocationResponse ping(AccountPrincipal actor, JsonNode body) {
        if (actor == null || actor.disabled() || actor.accountType() != AccountType.RIDER) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "Rider access is required");
        }
        if (!live.online(actor.id())) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Conflict", "Go online before sending a location");
        }
        Double latitude = number(body, "latitude");
        Double longitude = number(body, "longitude");
        Double accuracy = number(body, "accuracy");
        Double speed = number(body, "speed");
        Double heading = number(body, "heading");
        String problem = RiderLocationRules.problem(latitude, longitude, accuracy, speed, heading);
        if (problem != null) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", problem);
        }
        Instant now = clock.instant();
        RiderFix fix = new RiderFix(actor.id(), latitude, longitude, accuracy, speed, heading, now);
        if (locations.put(fix) == RiderLocationIndex.Put.TOO_SOON) {
            throw new ApiProblem(HttpStatus.TOO_MANY_REQUESTS, "Too many requests", "Location was sent too recently");
        }
        UUID orderId = live.activeOrder(actor.id());
        if (orderId != null && bus.watching(actor.id(), orderId)) {
            bus.publish(fix, orderId);
        }
        return new RiderViews.LocationResponse(RiderLocationRules.NEXT_PING_SECONDS);
    }

    private static Double number(JsonNode body, String field) {
        if (body == null || !body.has(field) || body.get(field).isNull()) {
            return null;
        }
        JsonNode node = body.get(field);
        if (!node.isNumber()) {
            return Double.NaN;
        }
        return node.doubleValue();
    }
}
