package in.medmate.pharmacy.application.prescriptions;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionWritesTest {

  @Test
  void insertFlushesThePendingRow() {
    PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    PrescriptionWrites writes = new PrescriptionWrites(uploads);
    PrescriptionUpload row =
        PrescriptionUpload.pending(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "rx.pdf",
            "application/pdf",
            "key",
            Instant.EPOCH);
    writes.insert(row);
    verify(uploads).saveAndFlush(row);
  }
}
