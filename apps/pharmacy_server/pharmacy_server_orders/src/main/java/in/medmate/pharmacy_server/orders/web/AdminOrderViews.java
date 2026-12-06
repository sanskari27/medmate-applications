package in.medmate.pharmacy_server.orders.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AdminOrderViews {

    private AdminOrderViews() {}

    public record Summary(
            UUID id,
            String status,
            String statusNote,
            Instant createdAt,
            Instant updatedAt,
            String customerPhone,
            String customerName,
            String city,
            String pincode,
            List<String> pharmacyNames,
            int lineCount,
            boolean requiresPrescription,
            String deliveryType,
            String paymentMethod,
            String paymentStatus,
            String couponCode,
            boolean riderAssigned,
            String merchandise,
            String discount,
            String payable,
            String currency) {}

    public record ListResponse(List<Summary> orders, int page, int size, long total, Map<String, Long> counts) {}

    public record Rider(UUID accountId, String phone, String displayName) {}

    public record LinkedBill(UUID pharmacyId, String number, String payable, Instant soldAt) {}

    public record ParcelPhoto(String fileName, String contentType) {}

    public record Detail(OrderViews.Order order, Rider rider, List<LinkedBill> bills, ParcelPhoto parcelPhoto) {}
}
