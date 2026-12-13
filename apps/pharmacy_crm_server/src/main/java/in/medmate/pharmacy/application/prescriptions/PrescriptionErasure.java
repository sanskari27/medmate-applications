package in.medmate.pharmacy.application.prescriptions;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionErasure {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionLineRepository lines;
  private final MedicineRequestRepository requests;
  private final UploadSwap swap;

  public PrescriptionErasure(
      PrescriptionUploadRepository uploads,
      PrescriptionLineRepository lines,
      MedicineRequestRepository requests,
      UploadSwap swap) {
    this.uploads = uploads;
    this.lines = lines;
    this.requests = requests;
    this.swap = swap;
  }

  @Transactional
  public void erase(UUID accountId) {
    List<PrescriptionUpload> rows = uploads.findByAccountId(accountId);
    List<UUID> ids = new ArrayList<>();
    List<String> keys = new ArrayList<>();
    for (PrescriptionUpload row : rows) {
      ids.add(row.getId());
      keys.add(row.getObjectKey());
    }
    requests.deleteByAccountId(accountId);
    if (!ids.isEmpty()) {
      lines.deleteByUploadIdIn(ids);
    }
    uploads.deleteByAccountId(accountId);
    uploads.flush();
    swap.deletePrevious(keys);
  }
}
