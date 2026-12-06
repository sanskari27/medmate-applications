package in.medmate.pharmacy_server.shared.push;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/** Customer and rider notification copy. Status names match {@code OrderRules}. */
public final class PushCopy {

    private PushCopy() {}

    public static PushNotice prescriptionVerified(UUID accountId, UUID prescriptionId) {
        return customer(
                accountId, "Prescription verified", "You can continue your order.", "prescription", prescriptionId);
    }

    public static PushNotice prescriptionRejected(UUID accountId, UUID prescriptionId, String reason) {
        return customer(
                accountId,
                "Prescription not verified",
                text(reason, "Your prescription needs attention."),
                "prescription",
                prescriptionId);
    }

    public static PushNotice medicineAvailable(UUID accountId, UUID requestId, String productName) {
        String name = text(productName, "The medicine");
        return customer(
                accountId,
                "Medicine is available",
                name + " can be added to your cart.",
                "medicine_request",
                requestId);
    }

    public static PushNotice medicineRejected(UUID accountId, UUID requestId, String reason) {
        return customer(
                accountId,
                "Medicine request update",
                text(reason, "Your medicine request was not accepted."),
                "medicine_request",
                requestId);
    }

    public static PushNotice riderApproved(UUID accountId) {
        return new PushNotice(
                accountId,
                PushAudience.RIDER,
                "You're approved",
                "You can go on duty.",
                "rider_verification",
                accountId.toString());
    }

    public static PushNotice paymentCollected(UUID riderAccountId, UUID orderId, BigDecimal amount) {
        String rupees = amount == null
                ? ""
                : "₹" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString() + " ";
        return new PushNotice(
                riderAccountId,
                PushAudience.RIDER,
                "Payment received",
                rupees + "collected for this order.",
                "payment_collected",
                orderId.toString());
    }

    public static PushNotice riderRejected(UUID accountId, String comment) {
        return new PushNotice(
                accountId,
                PushAudience.RIDER,
                "Rider profile needs changes",
                text(comment, "Update your profile and submit it again."),
                "rider_verification",
                accountId.toString());
    }

    /**
     * One customer notice for a status change. Nearby riders are offered separately, not by this
     * blast. {@code PRESCRIPTION_PENDING} to {@code CONFIRMATION_PENDING} is the prescription
     * notice only, so a placed-order notice is not sent as well.
     */
    public static List<PushNotice> orderStatus(
            String previous, String next, UUID customerId, UUID orderId, String note) {
        if (next == null || "PAYMENT_PENDING".equals(next) || "PRESCRIPTION_PENDING".equals(next)) {
            return List.of();
        }
        if ("CONFIRMATION_PENDING".equals(next)) {
            if ("PRESCRIPTION_PENDING".equals(previous)) {
                return List.of(customer(
                        customerId, "Prescription verified", "You can continue your order.", "order", orderId));
            }
            if (previous == null || "PAYMENT_PENDING".equals(previous)) {
                return List.of(customer(customerId, "Order placed", "We're confirming your order.", "order", orderId));
            }
            return List.of();
        }
        if ("ASSIGNING_RIDER".equals(next)) {
            return List.of(customer(customerId, "Pharmacy accepted", "We're finding a rider.", "order", orderId));
        }
        if ("RIDER_ASSIGNED".equals(next)) {
            return List.of(customer(customerId, "Rider assigned", "Your order is being picked up.", "order", orderId));
        }
        if ("RIDER_ARRIVED_PHARMACY".equals(next)) {
            return List.of(customer(
                    customerId, "Rider at the pharmacy", "Your rider has reached the pharmacy.", "order", orderId));
        }
        if ("RIDER_ON_THE_WAY".equals(next)) {
            return List.of(customer(customerId, "On the way", "Your order is out for delivery.", "order", orderId));
        }
        if ("RIDER_ARRIVED_CUSTOMER".equals(next)) {
            return List.of(customer(customerId, "Rider has arrived", "Your rider is at your door.", "order", orderId));
        }
        if ("DELIVERED".equals(next)) {
            return List.of(customer(customerId, "Delivered", "Your order has been delivered.", "order", orderId));
        }
        if ("CANCELLED".equals(next) && "PRESCRIPTION_PENDING".equals(previous)) {
            return List.of(customer(
                    customerId,
                    "Prescription not verified",
                    text(note, "Your prescription needs attention."),
                    "order",
                    orderId));
        }
        if ("CANCELLED".equals(next)) {
            return List.of(
                    customer(customerId, "Order cancelled", text(note, "Your order was cancelled."), "order", orderId));
        }
        return List.of();
    }

    private static PushNotice customer(UUID accountId, String title, String body, String type, UUID subjectId) {
        return new PushNotice(accountId, PushAudience.CUSTOMER, title, body, type, subjectId.toString());
    }

    private static String text(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
