package in.medmate.pharmacy_server.orders.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderViews {

    private OrderViews() {}

    public record Line(
            UUID pharmacyId,
            String productId,
            String name,
            int qty,
            String unitPrice,
            String lineTotal,
            boolean requiresPrescription) {}

    public record Pharmacy(UUID pharmacyId, String merchandise, String delivery, String discount, String payable) {}

    public record Event(String status, Instant occurredAt) {}

    public record Order(
            UUID id,
            String status,
            String paymentMethod,
            String deliveryType,
            String couponCode,
            UUID prescriptionUploadId,
            List<Line> lines,
            List<Pharmacy> pharmacies,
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
            List<Event> events) {}

    public record OrderList(List<Order> orders) {}
}
