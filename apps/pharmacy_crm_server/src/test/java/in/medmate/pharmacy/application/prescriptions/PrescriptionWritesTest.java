package in.medmate.pharmacy.application.prescriptions;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionWritesTest {

  @Test
  void insertFlushesThePendingRow() {
    PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    PrescriptionUploadPageRepository pages = mock(PrescriptionUploadPageRepository.class);
    PrescriptionWrites writes = new PrescriptionWrites(uploads, pages);
    UUID id = UUID.randomUUID();
    PrescriptionUpload row =
        PrescriptionUpload.pending(
            id, UUID.randomUUID(), "rx.pdf", "application/pdf", "key", Instant.EPOCH);
    List<PrescriptionUploadPage> stored =
        List.of(PrescriptionUploadPage.of(id, 0, "rx.pdf", "application/pdf", "key"));
    writes.insert(row, stored);
    verify(uploads).saveAndFlush(row);
    verify(pages).saveAll(stored);
    verify(pages).flush();
  }
}
