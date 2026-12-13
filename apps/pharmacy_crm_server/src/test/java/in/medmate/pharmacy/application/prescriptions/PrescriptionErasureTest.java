package in.medmate.pharmacy.application.prescriptions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionErasureTest {

  @Test
  void eraseWithNoUploadsStillDeletesRequests() {
    Harness harness = new Harness();
    when(harness.uploads.findByAccountId(harness.accountId)).thenReturn(List.of());
    harness.erasure.erase(harness.accountId);
    verify(harness.lines, never()).deleteByUploadIdIn(any());
    verify(harness.requests).deleteByAccountId(harness.accountId);
    verify(harness.swap).deletePrevious(List.of());
  }

  @Test
  void eraseDeletesLinesFilesAndRequestsInOneTransaction() {
    Harness harness = new Harness();
    UUID uploadId = UUID.randomUUID();
    PrescriptionUpload row =
        PrescriptionUpload.pending(
            uploadId, harness.accountId, "rx.pdf", "application/pdf", "key", Instant.EPOCH);
    when(harness.uploads.findByAccountId(harness.accountId)).thenReturn(List.of(row));
    harness.erasure.erase(harness.accountId);
    var order = inOrder(harness.requests, harness.lines, harness.uploads, harness.swap);
    order.verify(harness.requests).deleteByAccountId(harness.accountId);
    order.verify(harness.lines).deleteByUploadIdIn(List.of(uploadId));
    order.verify(harness.uploads).deleteByAccountId(harness.accountId);
    order.verify(harness.uploads).flush();
    order.verify(harness.swap).deletePrevious(List.of("key"));
  }

  private static final class Harness {
    private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    private final PrescriptionLineRepository lines = mock(PrescriptionLineRepository.class);
    private final MedicineRequestRepository requests = mock(MedicineRequestRepository.class);
    private final UploadSwap swap = mock(UploadSwap.class);
    private final PrescriptionErasure erasure =
        new PrescriptionErasure(uploads, lines, requests, swap);
    private final UUID accountId = UUID.randomUUID();
  }
}
