package in.medmate.pharmacy.application.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Fix;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class RiderProfileServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final UUID id = UUID.randomUUID();
  private final RiderProfileRepository profiles = mock(RiderProfileRepository.class);
  private final RiderDocumentRepository documents = mock(RiderDocumentRepository.class);
  private final RiderPhotoRepository photos = mock(RiderPhotoRepository.class);
  private final RiderLocationRepository locations = mock(RiderLocationRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final DocumentStore store = mock(DocumentStore.class);
  private final UploadSwap swap = mock(UploadSwap.class);
  private final RiderProfileWrites writes = mock(RiderProfileWrites.class);
  private final RiderBusy busy = mock(RiderBusy.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final RiderProfileService service =
      new RiderProfileService(
          profiles, documents, photos, locations, accounts, store, swap, writes, busy, clock);

  @BeforeEach
  void signIn() {
    CurrentPrincipal.set(new Principal(id, AccountKind.RIDER, null));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void viewCreatesAndPresentsTheProfile() {
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.empty(), Optional.of(profile));
    when(profiles.saveAndFlush(any())).thenReturn(profile);
    when(accounts.findById(id))
        .thenReturn(Optional.of(new Account(id, "+919800000000", "rider", null, NOW)));
    when(documents.findByAccountId(id))
        .thenReturn(List.of(RiderDocument.create(id, "pan", "key", "image/jpeg", "pan.jpg")));
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id))
        .thenReturn(List.of(RiderPhoto.create(id, id, "photo", "image/jpeg", 1, 2, NOW)));
    RiderProfileService.Profile view = service.view();
    assertThat(view.phone()).isEqualTo("+919800000000");
    assertThat(view.documents().pan()).isTrue();
    assertThat(view.documents().aadhaar()).isFalse();
    assertThat(view.documents().drivingLicence()).isFalse();
    assertThat(view.documents().registrationCertificate()).isFalse();
    assertThat(view.documents().insurance()).isFalse();
    assertThat(view.photos()).hasSize(1);
    assertThat(view.verificationStatus()).isEqualTo("incomplete");
    assertThat(view.online()).isFalse();
    assertThat(view.accountId()).isEqualTo(id);
    assertThat(view.name()).isNull();
    assertThat(view.partnerType()).isNull();
    assertThat(view.whatsappNumber()).isNull();
    assertThat(view.email()).isNull();
    assertThat(view.aadhaarNumber()).isNull();
    assertThat(view.panNumber()).isNull();
    assertThat(view.drivingLicenceNumber()).isNull();
    assertThat(view.registrationCertificateNumber()).isNull();
    assertThat(view.submittedAt()).isNull();
    assertThat(view.reviewedAt()).isNull();
    assertThat(view.reviewComment()).isNull();
    assertThat(view.dateOfBirth()).isNull();
    assertThat(view.emergencyPhone()).isNull();
    assertThat(view.referralCode()).isNull();
    assertThat(view.policeConsent()).isFalse();
    assertThat(view.payoutKind()).isNull();
    assertThat(view.accountHolder()).isNull();
    assertThat(view.accountNumber()).isNull();
    assertThat(view.ifsc()).isNull();
    assertThat(view.upiId()).isNull();
    assertThat(view.payoutAccepted()).isFalse();
    when(accounts.findById(id)).thenReturn(Optional.empty());
    assertThat(service.view().phone()).isNull();
  }

  @Test
  void ensureSurvivesADuplicateInsertAndRethrowsWhenTheRowIsStillMissing() {
    when(profiles.findById(id))
        .thenReturn(Optional.empty(), Optional.of(RiderProfile.open(id, NOW)));
    when(profiles.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
    when(documents.findByAccountId(id)).thenReturn(List.of());
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(accounts.findById(id)).thenReturn(Optional.empty());
    assertThat(service.view().accountId()).isEqualTo(id);
    when(profiles.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.view()).isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void saveDeletesThePreviousObjectAfterCommit() {
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(writes.apply(eq(id), any())).thenReturn(List.of("old"));
    when(documents.findByAccountId(id)).thenReturn(List.of());
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(accounts.findById(id)).thenReturn(Optional.empty());
    service.save(new RiderForm(Map.of(), null, null, null, null));
    verify(swap).deletePrevious(List.of("old"));
  }

  @Test
  void presenceAndLocation() throws Exception {
    RiderProfile profile = RiderProfile.open(id, NOW);
    profile.review("approved", null, id, NOW, false);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    when(busy.busy(id)).thenReturn(false);
    assertThat(service.presence(JSON.readTree("{\"online\":true}")).online()).isTrue();
    when(busy.busy(id)).thenReturn(true);
    assertThatThrownBy(() -> service.presence(JSON.readTree("{\"online\":true}")))
        .isInstanceOf(ApiException.class)
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    when(busy.busy(id)).thenReturn(false);
    profile.setOnline(false);
    assertThat(service.presence(JSON.readTree("{\"online\":false}")).online()).isFalse();
    assertThatThrownBy(() -> service.presence(JSON.readTree("{}")))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    profile.review("pending", null, id, NOW, false);
    assertThatThrownBy(() -> service.locate(JSON.readTree("{\"latitude\":1,\"longitude\":2}")))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    when(profiles.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.locate(JSON.readTree("{\"latitude\":1,\"longitude\":2}")))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    profile.review("approved", null, id, NOW, true);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    assertThatThrownBy(() -> service.locate(JSON.readTree("{\"latitude\":1,\"longitude\":2}")))
        .hasMessage(RiderRules.GO_ONLINE);
    profile.setOnline(true);
    assertThatThrownBy(() -> service.locate(JSON.readTree("{}")))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    when(locations.findById(id)).thenReturn(Optional.empty());
    assertThat(service.locate(JSON.readTree("{\"latitude\":1,\"longitude\":2}")).nextPingSeconds())
        .isEqualTo(10);
    RiderLocation existing = RiderLocation.open(id, new Fix(1, 2, null, null, null), NOW);
    when(locations.findById(id)).thenReturn(Optional.of(existing));
    assertThatThrownBy(() -> service.locate(JSON.readTree("{\"latitude\":1,\"longitude\":2}")))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus())
                    .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    when(locations.findById(id))
        .thenReturn(
            Optional.of(
                RiderLocation.open(id, new Fix(1, 2, null, null, null), NOW.minusSeconds(5))));
    assertThat(service.locate(JSON.readTree("{\"latitude\":3,\"longitude\":4}")).nextPingSeconds())
        .isEqualTo(10);
  }

  @Test
  void files() {
    RiderDocument document = RiderDocument.create(id, "pan", "doc", "image/jpeg", "pan.jpg");
    when(documents.findByAccountIdAndSlot(id, "pan")).thenReturn(Optional.of(document));
    when(store.get("doc")).thenReturn(Optional.of(new byte[] {1}));
    assertThat(service.document(" PAN ").contentType()).isEqualTo("image/jpeg");
    when(store.get("doc")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.document("pan")).hasMessage(RiderRules.DOCUMENT);
    when(documents.findByAccountIdAndSlot(id, "aadhaar")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.document("aadhaar")).hasMessage(RiderRules.DOCUMENT);
    RiderPhoto photo = RiderPhoto.create(id, id, "pic", "image/png", 1, 2, NOW);
    when(photos.findByIdAndAccountId(id, id)).thenReturn(Optional.of(photo));
    when(store.get("pic")).thenReturn(Optional.of(new byte[] {2}));
    assertThat(service.photo(id).body()).containsExactly(2);
    when(photos.findByIdAndAccountId(id, id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.photo(id)).hasMessage(RiderRules.PHOTO);
    CurrentPrincipal.set(new Principal(id, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> service.view())
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.view())
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
  }

  @Test
  void saveInputIsPassedThrough() {
    when(profiles.findById(id)).thenReturn(Optional.of(RiderProfile.open(id, NOW)));
    RiderForm input =
        new RiderForm(
            Map.of("name", "Asha"),
            Map.of("pan", new RiderForm.Named("pan.jpg", new byte[] {1})),
            java.util.Arrays.asList(new RiderForm.Named("pic.jpg", new byte[] {1}), null),
            List.of("1"),
            List.of("2"));
    when(writes.apply(eq(id), any())).thenReturn(List.of());
    when(documents.findByAccountId(id)).thenReturn(List.of());
    when(photos.findByAccountIdOrderByCreatedAtAscIdAsc(id)).thenReturn(List.of());
    when(accounts.findById(id)).thenReturn(Optional.empty());
    assertThat(service.save(input).name()).isNull();
  }
}
