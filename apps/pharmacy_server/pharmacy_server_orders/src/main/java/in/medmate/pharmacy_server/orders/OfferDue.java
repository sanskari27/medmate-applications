package in.medmate.pharmacy_server.orders;

import java.util.UUID;

/** Published when an offer row is inserted, so dispatch runs after that transaction commits. */
public record OfferDue(UUID orderId) {}
