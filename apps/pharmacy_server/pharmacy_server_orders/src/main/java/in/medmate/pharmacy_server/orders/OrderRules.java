package in.medmate.pharmacy_server.orders;

import java.util.List;
import java.util.Set;

/**
 * Order status machine. An order starts in CONFIRMATION_PENDING when placed, then moves
 * forward only: ORDER_CONFIRMED, RIDER_ASSIGNED, RIDER_ON_THE_WAY, DELIVERED.
 */
public final class OrderRules {

    public static final String CONFIRMATION_PENDING = "CONFIRMATION_PENDING";
    public static final String ORDER_CONFIRMED = "ORDER_CONFIRMED";
    public static final String RIDER_ASSIGNED = "RIDER_ASSIGNED";
    public static final String RIDER_ON_THE_WAY = "RIDER_ON_THE_WAY";
    public static final String DELIVERED = "DELIVERED";
    public static final String CANCELLED = "CANCELLED";

    private static final List<String> FLOW =
            List.of(CONFIRMATION_PENDING, ORDER_CONFIRMED, RIDER_ASSIGNED, RIDER_ON_THE_WAY, DELIVERED);

    private static final Set<String> ADVANCE_ACTIONS = Set.of("confirm", "assign-rider", "rider-on-the-way", "deliver");

    private OrderRules() {}

    public record StatusChange(String status, String problem) {}

    /** Resolves the next status for a customer-visible advance action. */
    public static StatusChange advance(String action) {
        if (action == null || !ADVANCE_ACTIONS.contains(action)) {
            return new StatusChange(null, "Action is not recognised");
        }
        return switch (action) {
            case "confirm" -> new StatusChange(ORDER_CONFIRMED, null);
            case "assign-rider" -> new StatusChange(RIDER_ASSIGNED, null);
            case "rider-on-the-way" -> new StatusChange(RIDER_ON_THE_WAY, null);
            default -> new StatusChange(DELIVERED, null);
        };
    }

    /** True when moving from the current status to the target status follows the flow. */
    public static boolean canReach(String current, String target) {
        if (current == null || target == null) {
            return false;
        }
        int from = FLOW.indexOf(current);
        int to = FLOW.indexOf(target);
        return from >= 0 && to >= 0 && to == from + 1;
    }

    public static boolean finalStatus(String status) {
        return DELIVERED.equals(status) || CANCELLED.equals(status);
    }

    /** Cancellation is allowed while the order has not been confirmed yet. */
    public static boolean cancellable(String status) {
        return CONFIRMATION_PENDING.equals(status);
    }

    /**
     * Same formula as the pharmacycustomer app: 15 minutes for the first kilometre, then 5 minutes
     * for each further kilometre.
     */
    public static int deliveryMinutes(double distanceKm) {
        int kilometres = Math.max(1, (int) Math.ceil(distanceKm));
        return 15 + (kilometres - 1) * 5;
    }

    public static int deliveryMinutesHigh(int minutesLow) {
        return minutesLow + 15;
    }
}
