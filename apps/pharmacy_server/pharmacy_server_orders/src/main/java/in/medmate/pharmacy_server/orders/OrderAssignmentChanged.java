package in.medmate.pharmacy_server.orders;

import java.util.UUID;

/** Published inside the transaction that changed an order. Applied after commit. */
public record OrderAssignmentChanged(UUID orderId) {}
