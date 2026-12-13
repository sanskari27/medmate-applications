package in.medmate.pharmacy.infrastructure.prescriptions;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class UploadPrescriptionStatus implements PrescriptionStatus {

  private final PrescriptionUploadRepository uploads;
  private final AppClock clock;

  public UploadPrescriptionStatus(PrescriptionUploadRepository uploads, AppClock clock) {
    this.uploads = uploads;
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
}
