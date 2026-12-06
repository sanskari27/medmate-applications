package in.medmate.pharmacy_server.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import java.util.List;
import java.util.Set;

/**
 * Order status machine. Rx orders start in PRESCRIPTION_PENDING (admin). Admin approval and
 * non-Rx checkout both land in CONFIRMATION_PENDING (pharmacy Online Orders). Pharmacy accept
 * moves to ASSIGNING_RIDER; the rider claims through to DELIVERED. Reject at any gate cancels.
 */
public final class OrderRules {

    public static final String PAYMENT_PENDING = "PAYMENT_PENDING";
    public static final String PRESCRIPTION_PENDING = "PRESCRIPTION_PENDING";
    public static final String CONFIRMATION_PENDING = "CONFIRMATION_PENDING";
    public static final String ASSIGNING_RIDER = "ASSIGNING_RIDER";
    public static final String RIDER_ASSIGNED = "RIDER_ASSIGNED";
    public static final String RIDER_ARRIVED_PHARMACY = "RIDER_ARRIVED_PHARMACY";
    public static final String RIDER_ON_THE_WAY = "RIDER_ON_THE_WAY";
    public static final String RIDER_ARRIVED_CUSTOMER = "RIDER_ARRIVED_CUSTOMER";
    public static final String DELIVERED = "DELIVERED";
    public static final String CANCELLED = "CANCELLED";

    public static final String ONLINE_ORDERS_READ = "online-orders:read";
    public static final String ONLINE_ORDERS_DECIDE = "online-orders:decide";

    /** A rider may mark arrived only inside this distance of a pickup pharmacy or the customer. */
    public static final double ARRIVAL_RADIUS_KM = 0.1;

    private static final List<String> FLOW = List.of(
            PRESCRIPTION_PENDING,
            CONFIRMATION_PENDING,
            ASSIGNING_RIDER,
            RIDER_ASSIGNED,
            RIDER_ARRIVED_PHARMACY,
            RIDER_ON_THE_WAY,
            RIDER_ARRIVED_CUSTOMER,
            DELIVERED);

    private static final Set<String> CANCELABLE = Set.of(PAYMENT_PENDING, PRESCRIPTION_PENDING, CONFIRMATION_PENDING);

    private OrderRules() {}

    public record Decision(String kind, String reason, String problem) {
        public static Decision approve() {
            return new Decision("approve", null, null);
        }

        public static Decision reject(String reason) {
            return new Decision("reject", reason, null);
        }

        public static Decision problem(String detail) {
            return new Decision(null, null, detail);
        }
    }

    public static String initialStatus(boolean requiresPrescription) {
        return requiresPrescription ? PRESCRIPTION_PENDING : CONFIRMATION_PENDING;
    }

    /** True while this rider is still carrying the order, including the stop at the pharmacy. */
    public static boolean withRider(String status) {
        return RIDER_ASSIGNED.equals(status)
                || RIDER_ARRIVED_PHARMACY.equals(status)
                || RIDER_ON_THE_WAY.equals(status)
                || RIDER_ARRIVED_CUSTOMER.equals(status);
    }

    /** True when the rider fix is inside {@link #ARRIVAL_RADIUS_KM} of the pharmacy pin. */
    public static boolean atPharmacy(
            double riderLatitude, double riderLongitude, Double pharmacyLatitude, Double pharmacyLongitude) {
        return withinArrival(riderLatitude, riderLongitude, pharmacyLatitude, pharmacyLongitude);
    }

    /** True when the rider fix is inside {@link #ARRIVAL_RADIUS_KM} of the customer address. */
    public static boolean atCustomer(
            double riderLatitude, double riderLongitude, Double customerLatitude, Double customerLongitude) {
        return withinArrival(riderLatitude, riderLongitude, customerLatitude, customerLongitude);
    }

    private static boolean withinArrival(
            double riderLatitude, double riderLongitude, Double pinLatitude, Double pinLongitude) {
        if (pinLatitude == null || pinLongitude == null) {
            return false;
        }
        return RiderLocationRules.haversineKm(riderLatitude, riderLongitude, pinLatitude, pinLongitude)
                <= ARRIVAL_RADIUS_KM;
    }

    /** True when moving from the current status to the target status follows the flow by one step. */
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

    public static boolean cancellable(String status) {
        return CANCELABLE.contains(status);
    }

    public static Decision decision(JsonNode body) {
        if (body == null || !body.isObject() || !body.path("decision").isTextual()) {
            return Decision.problem("Decision is required");
        }
        String kind = body.get("decision").asText().trim().toLowerCase();
        if ("approve".equals(kind) || "verify".equals(kind) || "accept".equals(kind)) {
            return Decision.approve();
        }
        if (!"reject".equals(kind)) {
            return Decision.problem("Decision is not recognised");
        }
        if (!body.path("reason").isTextual()) {
            return Decision.problem("A rejection reason is required");
        }
        String reason = body.get("reason").asText().trim();
        if (reason.isEmpty() || reason.length() > 240) {
            return Decision.problem("A rejection reason is required");
        }
        return Decision.reject(reason);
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
