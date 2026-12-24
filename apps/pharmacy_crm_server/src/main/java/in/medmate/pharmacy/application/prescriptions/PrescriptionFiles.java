package in.medmate.pharmacy.application.prescriptions;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Reads one page of a prescription and records who read it. The caller checks access first, and
 * holds no transaction, because the file store can be slow.
 */
@Component
public class PrescriptionFiles {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionUploadPageRepository pages;
  private final DocumentStore documents;
  private final HealthAccessLog access;

  public PrescriptionFiles(
      PrescriptionUploadRepository uploads,
      PrescriptionUploadPageRepository pages,
      DocumentStore documents,
      HealthAccessLog access) {
    this.uploads = uploads;
    this.pages = pages;
    this.documents = documents;
    this.access = access;
  }

  public FileDownload page(UUID uploadId, int page) {
    PrescriptionUpload upload = uploadId == null ? null : uploads.findById(uploadId).orElse(null);
    if (upload == null) {
      throw missing();
    }
    PrescriptionUploadPage stored = pages.findByUploadIdAndPageIndex(uploadId, page).orElse(null);
    if (stored == null && page != 0) {
      throw missing();
    }
    String key = stored == null ? upload.getObjectKey() : stored.getObjectKey();
    String type = stored == null ? upload.getContentType() : stored.getContentType();
    byte[] body = documents.get(key).orElseThrow(PrescriptionFiles::missing);
    access.viewed(
        HealthAccess.PRESCRIPTION,
        upload.getAccountId(),
        uploadId.toString(),
        "page " + (page + 1),
        null);
    return new FileDownload(body, type);
  }

  private static ApiException missing() {
    return ApiException.notFound(PrescriptionRules.NOT_FOUND);
  }
}
