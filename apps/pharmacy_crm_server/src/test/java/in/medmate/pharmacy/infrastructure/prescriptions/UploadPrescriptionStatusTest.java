package in.medmate.pharmacy.infrastructure.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionLine;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UploadPrescriptionStatusTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-13");

  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final PrescriptionLineRepository lines = mock(PrescriptionLineRepository.class);
  private final CustomerOrderLineRepository sold = mock(CustomerOrderLineRepository.class);
  private final UploadPrescriptionStatus status =
      new UploadPrescriptionStatus(
          uploads, lines, sold, new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))));

  @Test
  void approvedOnlyForThatCustomerBeforeExpiry() {
    UUID accountId = UUID.randomUUID();
    UUID uploadId = UUID.randomUUID();
    assertThat(status.of(accountId, null)).isEqualTo(PrescriptionStatus.NONE);
    when(uploads.findById(uploadId)).thenReturn(Optional.empty());
    assertThat(status.of(accountId, uploadId)).isEqualTo(PrescriptionStatus.NONE);
    PrescriptionUpload other =
        PrescriptionUpload.pending(
            uploadId, UUID.randomUUID(), "rx.pdf", "application/pdf", "k", NOW);
    when(uploads.findById(uploadId)).thenReturn(Optional.of(other));
    assertThat(status.of(accountId, uploadId)).isEqualTo(PrescriptionStatus.NONE);
    PrescriptionUpload pending =
        PrescriptionUpload.pending(uploadId, accountId, "rx.pdf", "application/pdf", "k", NOW);
    when(uploads.findById(uploadId)).thenReturn(Optional.of(pending));
    assertThat(status.of(accountId, uploadId)).isEqualTo("pending");
    pending.reject(accountId, NOW, "blurry");
    assertThat(status.of(accountId, uploadId)).isEqualTo("rejected");
    pending.approve(accountId, NOW, TODAY.minusDays(1));
    assertThat(status.of(accountId, uploadId)).isEqualTo(PrescriptionStatus.NONE);
    pending.approve(accountId, NOW, TODAY);
    assertThat(status.of(accountId, uploadId)).isEqualTo("approved");
  }

  @Test
  void coversOnlyWhatIsLeftOnTheApprovedPrescription() {
    UUID accountId = UUID.randomUUID();
    UUID uploadId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    PrescriptionUpload upload =
        PrescriptionUpload.pending(uploadId, accountId, "rx.pdf", "application/pdf", "k", NOW);
    when(uploads.findById(uploadId)).thenReturn(Optional.of(upload));
    when(lines.findByUploadIdOrderByNameAscIdAsc(uploadId))
        .thenReturn(List.of(PrescriptionLine.create(uploadId, "A", "Medicine", 3)));
    assertThat(status.covers(accountId, null, orderId, Map.of())).isTrue();
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("A", 1))).isFalse();
    upload.approve(accountId, NOW, TODAY);
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("A", 3))).isTrue();
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("A", 4))).isFalse();
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("B", 1))).isFalse();
    when(sold.prescribed(uploadId, orderId, "A", OrderRules.undispensed())).thenReturn(2L);
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("A", 1))).isTrue();
    assertThat(status.covers(accountId, uploadId, orderId, Map.of("A", 2))).isFalse();
  }
}
