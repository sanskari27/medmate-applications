package in.medmate.pharmacy_server.orders;

import in.medmate.pharmacy_server.shared.push.PushAudience;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.util.UUID;

public final class OfferCopy {

    public static final String LOOKING = "We're still looking for a nearby rider.";

    private OfferCopy() {}

    public static PushNotice stillLooking(UUID customerId, UUID orderId) {
        return new PushNotice(
                customerId, PushAudience.CUSTOMER, "Still finding a rider", LOOKING, "order", orderId.toString());
    }
}
