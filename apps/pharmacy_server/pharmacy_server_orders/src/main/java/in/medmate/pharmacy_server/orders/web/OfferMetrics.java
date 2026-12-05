package in.medmate.pharmacy_server.orders.web;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "identity-it"})
public class OfferMetrics {

    private final MeterRegistry registry;

    public OfferMetrics(ObjectProvider<MeterRegistry> registries) {
        this.registry = registries.getIfAvailable(SimpleMeterRegistry::new);
    }

    public void zero(String wave) {
        registry.counter("rider.offer.zero", "wave", wave).increment();
    }
}
