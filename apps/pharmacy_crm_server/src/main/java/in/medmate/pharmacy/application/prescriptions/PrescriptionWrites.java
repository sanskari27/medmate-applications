package in.medmate.pharmacy.application.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionWrites {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionUploadPageRepository pages;

  public PrescriptionWrites(
      PrescriptionUploadRepository uploads, PrescriptionUploadPageRepository pages) {
    this.uploads = uploads;
    this.pages = pages;
  }

  @Transactional
  public void insert(PrescriptionUpload row, List<PrescriptionUploadPage> stored) {
    uploads.saveAndFlush(row);
    pages.saveAll(stored);
    pages.flush();
  }
}
