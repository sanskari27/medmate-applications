package in.medmate.pharmacy.infrastructure.prescriptions;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionLine;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class UploadPrescriptionStatus implements PrescriptionStatus {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionLineRepository lines;
  private final CustomerOrderLineRepository sold;
  private final AppClock clock;

  public UploadPrescriptionStatus(
      PrescriptionUploadRepository uploads,
      PrescriptionLineRepository lines,
      CustomerOrderLineRepository sold,
      AppClock clock) {
    this.uploads = uploads;
    this.lines = lines;
    this.sold = sold;
    this.clock = clock;
  }

  @Override
  public String of(UUID accountId, UUID uploadId) {
    if (uploadId == null) {
      return NONE;
    }
    PrescriptionUpload row = uploads.findById(uploadId).orElse(null);
    if (row == null || !accountId.equals(row.getAccountId())) {
      return NONE;
    }
    if (PrescriptionRules.current("approved", row.getStatus(), row.getExpiresOn(), clock.today())) {
      return "approved";
    }
    if ("pending".equals(row.getStatus())) {
      return "pending";
    }
    if ("rejected".equals(row.getStatus())) {
      return "rejected";
    }
    return NONE;
  }

  @Override
  public boolean covers(UUID accountId, UUID uploadId, UUID orderId, Map<String, Integer> packs) {
    if (packs.isEmpty()) {
      return true;
    }
    if (!"approved".equals(of(accountId, uploadId))) {
      return false;
    }
    // Two orders at the same moment must not both use the last packs.
    uploads.lock(uploadId);
    Map<String, Integer> allowed = new HashMap<>();
    for (PrescriptionLine line : lines.findByUploadIdOrderByNameAscIdAsc(uploadId)) {
      allowed.put(line.getProductId(), line.getQty());
    }
    for (Map.Entry<String, Integer> wanted : packs.entrySet()) {
      long used = sold.prescribed(uploadId, orderId, wanted.getKey(), OrderRules.undispensed());
      if (used + wanted.getValue() > allowed.getOrDefault(wanted.getKey(), 0)) {
        return false;
      }
    }
    return true;
  }
}
