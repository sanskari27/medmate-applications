package in.medmate.pharmacy_server.orders.web;

import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "identity-it"})
public class DispatchSettings {

    private final double radiusKm;
    private final int offerLimit;
    private final int windowSeconds;
    private final double widenKm;

    public DispatchSettings(Environment environment) {
        this.radiusKm = environment.getProperty("medmate.dispatch.radius-km", Double.class, 8.0);
        this.offerLimit = environment.getProperty("medmate.dispatch.offer-limit", Integer.class, 8);
        this.windowSeconds = environment.getProperty("medmate.dispatch.offer-window-seconds", Integer.class, 45);
        this.widenKm = environment.getProperty("medmate.dispatch.widen-radius-km", Double.class, 15.0);
    }

    public double radiusKm() {
        return radiusKm;
    }

    public int offerLimit() {
        return offerLimit;
    }

    public int windowSeconds() {
        return windowSeconds;
    }

    public double widenKm() {
        return widenKm;
    }
}
