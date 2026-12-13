package in.medmate.pharmacy.application.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionWrites {

  private final PrescriptionUploadRepository uploads;

  public PrescriptionWrites(PrescriptionUploadRepository uploads) {
    this.uploads = uploads;
  }

  @Transactional
  public void insert(PrescriptionUpload row) {
    uploads.saveAndFlush(row);
  }
}
