package in.medmate.pharmacy_server.orders;

import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;

/** Filters for the platform admin orders list. */
public final class AdminOrderRules {

    public static final String PRESCRIPTION_ANY = "any";
    public static final String PRESCRIPTION_REQUIRED = "required";
    public static final String PRESCRIPTION_NONE = "none";

    public static final String SORT_NEWEST = "newest";
    public static final String SORT_OLDEST = "oldest";
    public static final String SORT_PAYABLE = "payable";

    private static final Set<String> STATUSES = Set.of(
            OrderRules.PAYMENT_PENDING,
            OrderRules.PRESCRIPTION_PENDING,
            OrderRules.CONFIRMATION_PENDING,
            OrderRules.ASSIGNING_RIDER,
            OrderRules.RIDER_ASSIGNED,
            OrderRules.RIDER_ARRIVED_PHARMACY,
            OrderRules.RIDER_ON_THE_WAY,
            OrderRules.RIDER_ARRIVED_CUSTOMER,
            OrderRules.DELIVERED,
            OrderRules.CANCELLED);

    private static final Set<String> PAYMENT_STATUSES = Set.of("NOT_REQUIRED", "PENDING", "PAID", "FAILED", "REFUNDED");

    private static final Set<String> PAYMENT_METHODS = Set.of("COD", "CARD", "UPI");

    private static final Set<String> DELIVERY_TYPES = Set.of("INSTANT", "STANDARD");

    private static final Set<String> PRESCRIPTIONS = Set.of(PRESCRIPTION_ANY, PRESCRIPTION_REQUIRED, PRESCRIPTION_NONE);

    private static final Set<String> SORTS = Set.of(SORT_NEWEST, SORT_OLDEST, SORT_PAYABLE);

    private AdminOrderRules() {}

    public record Filter(
            String pattern,
            String status,
            String paymentStatus,
            String paymentMethod,
            String deliveryType,
            String prescription,
            Instant from,
            Instant to,
            String sort) {}

    public record Parsed(Filter filter, String problem) {
        public static Parsed ok(Filter filter) {
            return new Parsed(filter, null);
        }

        public static Parsed problem(String detail) {
            return new Parsed(null, detail);
        }
    }

    public static Parsed parse(
            String q,
            String status,
            String paymentStatus,
            String paymentMethod,
            String deliveryType,
            String prescription,
            String from,
            String to,
            String sort) {
        String pattern = PageQuery.like(q);
        String statusValue = optional(status, STATUSES, "Status filter is not recognised");
        if (statusValue == null && status != null && !status.isBlank()) {
            return Parsed.problem("Status filter is not recognised");
        }
        String paymentStatusValue =
                optional(paymentStatus, PAYMENT_STATUSES, "Payment status filter is not recognised");
        if (paymentStatusValue == null && paymentStatus != null && !paymentStatus.isBlank()) {
            return Parsed.problem("Payment status filter is not recognised");
        }
        String paymentMethodValue = optional(paymentMethod, PAYMENT_METHODS, "Payment method filter is not recognised");
        if (paymentMethodValue == null && paymentMethod != null && !paymentMethod.isBlank()) {
            return Parsed.problem("Payment method filter is not recognised");
        }
        String deliveryTypeValue = optional(deliveryType, DELIVERY_TYPES, "Delivery type filter is not recognised");
        if (deliveryTypeValue == null && deliveryType != null && !deliveryType.isBlank()) {
            return Parsed.problem("Delivery type filter is not recognised");
        }
        String prescriptionValue = prescription == null || prescription.isBlank()
                ? PRESCRIPTION_ANY
                : prescription.trim().toLowerCase(Locale.ROOT);
        if (!PRESCRIPTIONS.contains(prescriptionValue)) {
            return Parsed.problem("Prescription filter is not recognised");
        }
        String sortValue =
                sort == null || sort.isBlank() ? SORT_NEWEST : sort.trim().toLowerCase(Locale.ROOT);
        if (!SORTS.contains(sortValue)) {
            return Parsed.problem("Sort is not recognised");
        }
        Instant fromInstant;
        Instant toInstant;
        try {
            fromInstant = instant(from);
            toInstant = instant(to);
        } catch (IllegalArgumentException exception) {
            return Parsed.problem(exception.getMessage());
        }
        if (fromInstant != null && toInstant != null && fromInstant.isAfter(toInstant)) {
            return Parsed.problem("From must be before to");
        }
        return Parsed.ok(new Filter(
                pattern,
                statusValue == null ? "" : statusValue,
                paymentStatusValue == null ? "" : paymentStatusValue,
                paymentMethodValue == null ? "" : paymentMethodValue,
                deliveryTypeValue == null ? "" : deliveryTypeValue,
                prescriptionValue,
                fromInstant,
                toInstant,
                sortValue));
    }

    private static String optional(String raw, Set<String> allowed, String problem) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(value)) {
            return null;
        }
        return value;
    }

    private static Instant instant(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (Exception exception) {
            throw new IllegalArgumentException("Date filter is not valid");
        }
    }
}
