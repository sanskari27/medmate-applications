package in.medmate.pharmacy.application.prescriptions;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionFilesTest {

  @Test
  void anOrderWithoutAPrescriptionHasNoPages() {
    PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    when(uploads.findById(any())).thenReturn(Optional.empty());
    PrescriptionFiles files = new PrescriptionFiles(uploads, null, null, null);
    assertThatThrownBy(() -> files.page(null, 0)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> files.page(UUID.randomUUID(), 0)).isInstanceOf(ApiException.class);
  }
}
