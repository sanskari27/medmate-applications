package in.medmate.pharmacy.application.prescriptions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionErasureTest {

  @Test
  void eraseWithNoUploadsStillDeletesRequests() {
    Harness harness = new Harness();
    when(harness.uploads.erasable(harness.accountId, OrderRules.undispensed()))
        .thenReturn(List.of());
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
    when(harness.uploads.erasable(harness.accountId, OrderRules.undispensed()))
        .thenReturn(List.of(row));
    when(harness.pages.findByUploadIdIn(List.of(uploadId)))
        .thenReturn(
            List.of(
                PrescriptionUploadPage.of(uploadId, 0, "rx.pdf", "application/pdf", "key"),
                PrescriptionUploadPage.of(uploadId, 1, "b.pdf", "application/pdf", "page-1")));
    harness.erasure.erase(harness.accountId);
    var order =
        inOrder(harness.requests, harness.lines, harness.pages, harness.uploads, harness.swap);
    order.verify(harness.requests).deleteByAccountId(harness.accountId);
    order.verify(harness.lines).deleteByUploadIdIn(List.of(uploadId));
    order.verify(harness.pages).deleteByUploadIdIn(List.of(uploadId));
    order.verify(harness.uploads).deleteAll(List.of(row));
    order.verify(harness.uploads).flush();
    order.verify(harness.swap).deletePrevious(List.of("key", "page-1"));
  }

  private static final class Harness {
    private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    private final PrescriptionUploadPageRepository pages =
        mock(PrescriptionUploadPageRepository.class);
    private final PrescriptionLineRepository lines = mock(PrescriptionLineRepository.class);
    private final MedicineRequestRepository requests = mock(MedicineRequestRepository.class);
    private final UploadSwap swap = mock(UploadSwap.class);
    private final PrescriptionErasure erasure =
        new PrescriptionErasure(uploads, pages, lines, requests, swap);
    private final UUID accountId = UUID.randomUUID();
  }
}
