package in.medmate.pharmacy_server.prescriptions.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PrescriptionViews {

    private PrescriptionViews() {}

    public record Line(String productId, String name, int qty) {}

    public record Summary(
            UUID id,
            String customerPhone,
            String fileName,
            String contentType,
            String status,
            Instant createdAt,
            Instant reviewedAt) {}

    public record UploadList(List<Summary> uploads) {}

    public record Detail(
            UUID id,
            UUID accountId,
            String customerPhone,
            String fileName,
            String contentType,
            String status,
            String rejectionReason,
            Instant createdAt,
            Instant reviewedAt,
            List<Line> lines) {}

    public record Medicine(String productId, String name) {}

    public record MedicineList(List<Medicine> medicines) {}
}
