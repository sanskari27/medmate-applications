package in.medmate.pharmacy.application.prescriptions;

import in.medmate.pharmacy.application.identity.AfterCommit;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionErasure {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionUploadPageRepository pages;
  private final PrescriptionLineRepository lines;
  private final MedicineRequestRepository requests;
  private final UploadSwap swap;

  public PrescriptionErasure(
      PrescriptionUploadRepository uploads,
      PrescriptionUploadPageRepository pages,
      PrescriptionLineRepository lines,
      MedicineRequestRepository requests,
      UploadSwap swap) {
    this.uploads = uploads;
    this.pages = pages;
    this.lines = lines;
    this.requests = requests;
    this.swap = swap;
  }

  /** The pharmacy must be able to show a prescription that it dispensed, so those stay. */
  @Transactional
  public void erase(UUID accountId) {
    List<PrescriptionUpload> rows = uploads.erasable(accountId, OrderRules.undispensed());
    List<UUID> ids = new ArrayList<>();
    List<String> keys = new ArrayList<>();
    for (PrescriptionUpload row : rows) {
      ids.add(row.getId());
      keys.add(row.getObjectKey());
    }
    if (!ids.isEmpty()) {
      for (PrescriptionUploadPage page : pages.findByUploadIdIn(ids)) {
        if (!keys.contains(page.getObjectKey())) {
          keys.add(page.getObjectKey());
        }
      }
    }
    requests.deleteByAccountId(accountId);
    if (!ids.isEmpty()) {
      lines.deleteByUploadIdIn(ids);
      pages.deleteByUploadIdIn(ids);
    }
    uploads.deleteAll(rows);
    uploads.flush();
    AfterCommit.run(() -> swap.deletePrevious(keys));
  }
}
