package in.medmate.pharmacy.application.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Input;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Named;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionTemplate;

class RiderProfileWritesTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};

  private final UUID id = UUID.randomUUID();
  private final RiderProfileRepository profiles = mock(RiderProfileRepository.class);
  private final RiderDocumentRepository documents = mock(RiderDocumentRepository.class);
  private final RiderPhotoRepository photos = mock(RiderPhotoRepository.class);
  private final DocumentStore store = mock(DocumentStore.class);
  private final UploadSwap swap = mock(UploadSwap.class);
  private final PlatformTransactionManager database = mock(PlatformTransactionManager.class);
  private final RiderProfileWrites writes =
      new RiderProfileWrites(
          profiles,
          documents,
          photos,
          store,
          swap,
          new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))),
          mock(RiderBankHold.class),
          new TransactionTemplate(database));

  @Test
  void writesANewDocumentAndReplacesAPhoto() {
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(profiles.lock(id)).thenReturn(Optional.of(profile));
    when(documents.findByAccountId(id)).thenReturn(List.of());
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id))
        .thenReturn(
            List.of(),
            List.of(),
            List.of(RiderPhoto.create(id, id, "old-photo", "image/jpeg", 1, 2, NOW)));
    when(documents.findByAccountIdAndSlot(id, "pan")).thenReturn(Optional.empty());
    when(store.put(any(), any(), any(), any())).thenReturn("new-doc", "new-photo");
    Input input =
        new Input(
            Map.of("name", "Asha"),
            Map.of("pan", new Named("pan.jpg", JPEG)),
            List.of(new Named("pic.jpg", JPEG)),
            List.of("12"),
            List.of("77"));
    assertThat(writes.apply(id, input)).containsExactly("old-photo");
    assertThat(profile.getName()).isEqualTo("Asha");
    RiderDocument existing = RiderDocument.create(id, "pan", "old-doc", "image/jpeg", "old.jpg");
    when(documents.findByAccountIdAndSlot(id, "pan")).thenReturn(Optional.of(existing));
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(store.put(any(), any(), any(), any())).thenReturn("replaced");
    assertThat(writes.apply(id, input)).contains("old-doc");
    assertThat(existing.getObjectKey()).isEqualTo("replaced");
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(documents.findByAccountIdAndSlot(id, "pan")).thenReturn(Optional.empty());
    assertThat(
            writes.apply(
                id, new Input(Map.of("name", "Ada"), Map.of(), List.of(), List.of(), List.of())))
        .isEmpty();
  }

  @Test
  void aFailedPutDeletesTheNewObjectAndAMissingProfileIsNotFound() {
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(documents.findByAccountId(id))
        .thenReturn(List.of(RiderDocument.create(id, "aadhaar", "a", "image/jpeg", "a.jpg")));
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(store.put(any(), any(), any(), any())).thenThrow(new IllegalStateException("disk"));
    Input input =
        new Input(
            Map.of(), Map.of("pan", new Named("pan.jpg", JPEG)), List.of(), List.of(), List.of());
    assertThatThrownBy(() -> writes.apply(id, input)).isInstanceOf(IllegalStateException.class);
    verify(swap).deletePrevious(List.of());
    verify(profiles, never()).lock(id);
    doReturn("new-doc").when(store).put(any(), any(), any(), any());
    assertThatThrownBy(() -> writes.apply(id, input))
        .isInstanceOf(ApiException.class)
        .hasMessage(RiderRules.NOT_FOUND);
    verify(swap).deletePrevious(List.of("new-doc"));
  }

  /** Then nothing was saved for sure, so the new files go away. */
  @Test
  void aRowThatTheDatabaseRefusesTakesItsFilesAway() { // fix round 2, N3
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(profiles.lock(id)).thenReturn(Optional.of(profile));
    when(store.put(any(), any(), any(), any())).thenReturn("new-doc");
    doThrow(new DataIntegrityViolationException("refused")).when(profiles).flush();
    Input input =
        new Input(
            Map.of(), Map.of("pan", new Named("pan.jpg", JPEG)), List.of(), List.of(), List.of());
    assertThatThrownBy(() -> writes.apply(id, input))
        .isInstanceOf(DataIntegrityViolationException.class);
    verify(swap).deletePrevious(List.of("new-doc"));
  }

  /** The answer of the commit can be lost after the rows were saved. */
  @Test
  void aFailedCommitLeavesTheFiles() { // fix round 2, N3
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(profiles.lock(id)).thenReturn(Optional.of(profile));
    when(store.put(any(), any(), any(), any())).thenReturn("new-doc");
    doNothing().doThrow(new TransactionSystemException("lost")).when(database).commit(any());
    Input input =
        new Input(
            Map.of(), Map.of("pan", new Named("pan.jpg", JPEG)), List.of(), List.of(), List.of());
    assertThatThrownBy(() -> writes.apply(id, input))
        .isInstanceOf(TransactionSystemException.class);
    verify(swap, never()).deletePrevious(any());
  }
}
