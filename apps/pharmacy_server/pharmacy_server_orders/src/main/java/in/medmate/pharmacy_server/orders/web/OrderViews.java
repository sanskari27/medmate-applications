package in.medmate.pharmacy_server.orders.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderViews {

    private OrderViews() {}

    public record Line(
            UUID pharmacyId,
            String productId,
            String name,
            String image,
            int qty,
            String unitPrice,
            String lineTotal,
            boolean requiresPrescription) {}

    public record Pharmacy(
            UUID pharmacyId,
            String name,
            Double distanceKm,
            String drugLicenceNo,
            String pharmacistName,
            String merchandise,
            String delivery,
            String discount,
            String payable,
            String phone,
            String address,
            String city,
            Double latitude,
            Double longitude) {}

    public record Event(String status, Instant occurredAt) {}

    public record Address(
            String label,
            String line1,
            String line2,
            String landmark,
            String city,
            String pincode,
            Double latitude,
            Double longitude,
            String receiverName,
            String receiverPhone) {}

    public record Eta(Double distanceKm, Integer minutesLow, Integer minutesHigh) {}

    public record Reward(int earned, int walletBalance) {}

    public record Customer(UUID accountId, String phone, String displayName) {}

    public record Order(
            UUID id,
            String status,
            String statusNote,
            UUID riderAccountId,
            String paymentMethod,
            String deliveryType,
            String couponCode,
            UUID prescriptionUploadId,
            String prescriptionFileName,
            String prescriptionContentType,
            List<Line> lines,
            List<Pharmacy> pharmacies,
            Address address,
            String deliveryInstructions,
            Eta eta,
            Reward reward,
            Customer customer,
            String currency,
            String merchandise,
            String delivery,
            String discount,
            String taxTotal,
            String platformFee,
            String handlingFee,
            String codFee,
            String instantFee,
            String payable,
            Instant createdAt,
            Instant updatedAt,
            List<Event> events,
            Payment payment,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<UUID> checkoutOrderIds,
            @JsonInclude(JsonInclude.Include.NON_NULL) String deliveryOtp,
            @JsonInclude(JsonInclude.Include.NON_NULL) String handedTo,
            @JsonInclude(JsonInclude.Include.NON_NULL) String handedToName,
            @JsonInclude(JsonInclude.Include.NON_NULL) Rider rider) {

        public Order withoutDeliveryOtp() {
            if (deliveryOtp == null) {
                return this;
            }
            return new Order(
                    id,
                    status,
                    statusNote,
                    riderAccountId,
                    paymentMethod,
                    deliveryType,
                    couponCode,
                    prescriptionUploadId,
                    prescriptionFileName,
                    prescriptionContentType,
                    lines,
                    pharmacies,
                    address,
                    deliveryInstructions,
                    eta,
                    reward,
                    customer,
                    currency,
                    merchandise,
                    delivery,
                    discount,
                    taxTotal,
                    platformFee,
                    handlingFee,
                    codFee,
                    instantFee,
                    payable,
                    createdAt,
                    updatedAt,
                    events,
                    payment,
                    checkoutOrderIds,
                    null,
                    handedTo,
                    handedToName,
                    rider);
        }
    }

    /** Delivery partner once a rider has claimed the order. Phone is what the customer calls. */
    public record Rider(String phone, String displayName) {}

    /** Doorstep UPI collection. {@code qrcode} is a PNG data URI while the customer still owes the order. */
    public record Collection(String status, String qrcode) {}

    /** Present for Cashfree checkouts. sessionId is set only while payment is still pending. */
    public record Payment(String provider, String status, String environment, String orderId, String sessionId) {}

    public record Stats(int orders, int active, String spentOnDelivered) {}

    public record OrderList(List<Order> orders, Stats stats) {
        public static OrderList of(List<Order> orders) {
            return new OrderList(orders, EMPTY_STATS);
        }
    }

    public static final Stats EMPTY_STATS = new Stats(0, 0, "0.00");
}
