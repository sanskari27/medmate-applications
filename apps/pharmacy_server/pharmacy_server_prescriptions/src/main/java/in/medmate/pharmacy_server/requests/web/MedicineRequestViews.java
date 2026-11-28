package in.medmate.pharmacy_server.requests.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class MedicineRequestViews {

    private MedicineRequestViews() {}

    public record Summary(
            UUID id,
            String customerPhone,
            String name,
            int qty,
            String prescription,
            String timing,
            Instant neededAt,
            String status,
            Instant createdAt,
            Instant reviewedAt) {}

    public record RequestList(List<Summary> requests) {}

    public record Detail(
            UUID id,
            UUID accountId,
            String customerPhone,
            String name,
            String details,
            int qty,
            String prescription,
            UUID prescriptionUploadId,
            String timing,
            Instant neededAt,
            UUID addressId,
            String addressLine,
            String phone,
            String note,
            String status,
            String rejectionReason,
            String productId,
            String productName,
            Instant createdAt,
            Instant reviewedAt) {}

    public record Medicine(String productId, String name) {}

    public record MedicineList(List<Medicine> medicines) {}
}
