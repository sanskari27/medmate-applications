package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.feature.identity.Uploads;
import in.medmate.pharmacy.infrastructure.identity.BcryptSecrets;
import in.medmate.pharmacy.infrastructure.identity.JpaAccountDirectory;
import in.medmate.pharmacy.infrastructure.identity.MemoryDocumentStore;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyMembershipRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class IdentityEdgesTest {

  private static final in.medmate.pharmacy.shared.clock.AppClock CLOCK =
      new in.medmate.pharmacy.shared.clock.AppClock("Asia/Kolkata");

  @Test
  void uploadsSecretsAndStore() throws Exception {
    new Uploads();
    assertThat(Uploads.read(null)).isNull();
    assertThat(Uploads.read(new MockMultipartFile("f", new byte[0]))).isNull();
    assertThat(
            Uploads.read(new MockMultipartFile("f", "a.png", "image/png", new byte[] {1})).body())
        .containsExactly(1);
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getBytes()).thenThrow(new java.io.IOException("bad"));
    assertThatThrownBy(() -> Uploads.read(broken)).isInstanceOf(ApiException.class);
    assertThat(Uploads.values(null)).isEmpty();
    assertThat(Uploads.values(java.util.Arrays.asList(null, " ", "a, b")))
        .containsExactly("a", "b");
    assertThat(Uploads.values(List.of("a, ,b,"))).containsExactly("a", "b");
    BcryptSecrets secrets = new BcryptSecrets();
    assertThat(secrets.matches(null, "x")).isFalse();
    assertThat(secrets.matches("x", null)).isFalse();
    assertThat(secrets.hash("1234")).isNotBlank();
    assertThat(secrets.sha256("abc")).hasSize(64);
    String pinHash = secrets.hash("1234");
    assertThat(secrets.matches("1234", pinHash)).isTrue();
    assertThat(secrets.matches("9999", pinHash)).isFalse();
    assertThat(secrets.otpCode()).hasSize(6);
    assertThat(secrets.refreshToken()).hasSize(64);
    BcryptSecrets brokenHash =
        new BcryptSecrets(
            input -> {
              throw new java.security.NoSuchAlgorithmException("no");
            });
    assertThatThrownBy(() -> brokenHash.sha256("abc")).isInstanceOf(IllegalStateException.class);
    MemoryDocumentStore store = new MemoryDocumentStore();
    assertThat(store.get("missing")).isEmpty();
    String key = store.put(UUID.randomUUID(), "logo", new byte[] {1}, "image/png");
    assertThat(store.get(key)).isPresent();
    store.delete(key);
    assertThat(store.get(key)).isEmpty();
    DocumentStore failing = mock(DocumentStore.class);
    org.mockito.Mockito.doThrow(new IllegalStateException("down")).when(failing).delete("old");
    UploadSwap swap = new UploadSwap(failing);
    assertThat(
            swap.stage(
                UUID.randomUUID(),
                List.of(
                    new UploadSwap.Plan("logo", "image/png", new byte[0], null),
                    new UploadSwap.Plan("banner", "image/png", null, null))))
        .isEmpty();
    swap.deletePrevious(java.util.Arrays.asList(null, " ", "old"));
  }

  @Test
  void commitsAndDirectory() {
    AccountRepository accounts = mock(AccountRepository.class);
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    OtpChallengeRepository challenges = mock(OtpChallengeRepository.class);
    PinCredentialRepository pins = mock(PinCredentialRepository.class);
    IdentityCommits commits =
        new IdentityCommits(
            accounts,
            pharmacies,
            challenges,
            mock(in.medmate.pharmacy.persistence.identity.OtpDispatchRepository.class),
            pins,
            mock(in.medmate.pharmacy.persistence.identity.RefreshSessionRepository.class),
            mock(in.medmate.pharmacy.application.identity.ports.SecretHasher.class),
            mock(in.medmate.pharmacy.application.identity.ports.AccessTokens.class),
            mock(in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository.class),
            mock(in.medmate.pharmacy.application.messages.Outbox.class),
            mock(in.medmate.pharmacy.application.audit.StaffAudit.class));
    UUID id = UUID.randomUUID();
    when(challenges.findById(id)).thenReturn(Optional.empty());
    when(pins.findById(id)).thenReturn(Optional.empty());
    commits.clearPinFailures(id);
    commits.savePin(id, "hash", null, Instant.parse("2026-12-13T08:00:00Z"));
    PinCredential existing = new PinCredential(id, "old", Instant.parse("2026-12-13T08:00:00Z"));
    when(pins.findById(id)).thenReturn(Optional.of(existing));
    commits.savePin(id, "new", null, Instant.parse("2026-12-13T09:00:00Z"));
    when(accounts.saveAndFlush(org.mockito.ArgumentMatchers.any()))
        .thenThrow(new DataIntegrityViolationException("race"));
    assertThatThrownBy(
            () ->
                commits.openOwner("+919800000001", id, Instant.parse("2026-12-13T08:00:00Z"), null))
        .isInstanceOf(ApiException.class);
    when(accounts.findById(id)).thenReturn(Optional.empty());
    JpaAccountDirectory directory =
        new JpaAccountDirectory(
            accounts,
            pharmacies,
            mock(PharmacyMembershipRepository.class),
            mock(PharmacyPermissionRepository.class),
            mock(StaffSubtypeRepository.class),
            CLOCK);
    assertThatThrownBy(() -> directory.load(id)).isInstanceOf(ApiException.class);
    Account odd =
        new Account(id, "+919800000001", "other", null, Instant.parse("2026-12-13T08:00:00Z"));
    when(accounts.findById(id)).thenReturn(Optional.of(odd));
    assertThatThrownBy(() -> directory.load(id)).isInstanceOf(ApiException.class);
    Account pharmacy =
        new Account(id, "+919800000001", "pharmacy", null, Instant.parse("2026-12-13T08:00:00Z"));
    when(accounts.findById(id)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.findByOwnerAccountId(id)).thenReturn(Optional.empty());
    assertThat(directory.load(id).kind()).isNotNull();
  }

  @Test
  void commitsSaveTheRowsThatExist() {
    AccountRepository accounts = mock(AccountRepository.class);
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    OtpChallengeRepository challenges = mock(OtpChallengeRepository.class);
    PinCredentialRepository pins = mock(PinCredentialRepository.class);
    var secrets = mock(in.medmate.pharmacy.application.identity.ports.SecretHasher.class);
    var tokens = mock(in.medmate.pharmacy.application.identity.ports.AccessTokens.class);
    var sessions = mock(in.medmate.pharmacy.persistence.identity.RefreshSessionRepository.class);
    IdentityCommits commits =
        new IdentityCommits(
            accounts,
            pharmacies,
            challenges,
            mock(in.medmate.pharmacy.persistence.identity.OtpDispatchRepository.class),
            pins,
            sessions,
            secrets,
            tokens,
            mock(in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository.class),
            mock(in.medmate.pharmacy.application.messages.Outbox.class),
            mock(in.medmate.pharmacy.application.audit.StaffAudit.class));
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-12-13T08:00:00Z");
    when(challenges.findById(id))
        .thenReturn(
            Optional.of(
                new in.medmate.pharmacy.domain.identity.OtpChallenge(
                    id, "+919800000001", "pharmacy", "login", "hash", now, 0)));
    PinCredential pin = new PinCredential(id, "old", now);
    when(pins.findById(id)).thenReturn(Optional.of(pin));
    commits.clearPinFailures(id);
    when(accounts.saveAndFlush(org.mockito.ArgumentMatchers.any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(pharmacies.saveAndFlush(org.mockito.ArgumentMatchers.any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(secrets.refreshToken()).thenReturn("refresh");
    when(secrets.sha256("refresh")).thenReturn("hash");
    when(tokens.issue(
            org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.any()))
        .thenReturn("access");
    when(tokens.expiresInSeconds()).thenReturn(900L);
    when(tokens.refreshSeconds()).thenReturn(100L);
    Account created = commits.createCustomer("+919800000001", "customer", now);
    assertThat(created.getPhone()).isEqualTo("+919800000001");
    IdentityCommits.Issued opened = commits.openOwner("+919800000009", id, now, null);
    assertThat(opened.accessToken()).isEqualTo("access");
    assertThat(commits.issue(created, null, now, null).refreshToken()).isEqualTo("refresh");
    assertThat(commits.issue(created, id, now, null).expiresIn()).isEqualTo(900L);
  }

  @Test
  void directoryLoadsEveryAccountKind() {
    AccountRepository accounts = mock(AccountRepository.class);
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    PharmacyMembershipRepository memberships = mock(PharmacyMembershipRepository.class);
    PharmacyPermissionRepository permissions = mock(PharmacyPermissionRepository.class);
    StaffSubtypeRepository subtypes = mock(StaffSubtypeRepository.class);
    JpaAccountDirectory directory =
        new JpaAccountDirectory(accounts, pharmacies, memberships, permissions, subtypes, CLOCK);
    Instant now = Instant.parse("2026-12-13T08:00:00Z");
    UUID id = UUID.randomUUID();
    for (String type : List.of("admin", "customer", "rider")) {
      when(accounts.findById(id))
          .thenReturn(Optional.of(new Account(id, "+919800000001", type, "Ada", now)));
      assertThat(directory.load(id).kind()).isNotNull();
    }
    when(accounts.findById(id))
        .thenReturn(Optional.of(new Account(id, "+919800000001", "staff", "Ada", now)));
    when(subtypes.findByAccountId(id))
        .thenReturn(
            List.of(
                new in.medmate.pharmacy.domain.identity.StaffSubtypeRow(
                    UUID.randomUUID(), id, "compliance")));
    assertThat(directory.load(id).subtypes()).containsExactly("compliance");
    Pharmacy pharmacy =
        new in.medmate.pharmacy.domain.identity.Pharmacy(UUID.randomUUID(), id, now);
    when(accounts.findById(id))
        .thenReturn(Optional.of(new Account(id, "+919800000001", "pharmacy", null, now)));
    when(pharmacies.findByOwnerAccountId(id)).thenReturn(Optional.of(pharmacy));
    assertThat(directory.load(id).pharmacyId()).isEqualTo(pharmacy.getId());
    UUID staffId = UUID.randomUUID();
    UUID missingPharmacy = UUID.randomUUID();
    when(accounts.findById(staffId))
        .thenReturn(Optional.of(new Account(staffId, "+919800000002", "pharmacy", null, now)));
    when(pharmacies.findByOwnerAccountId(staffId)).thenReturn(Optional.empty());
    when(memberships.findById(staffId))
        .thenReturn(
            Optional.of(
                new in.medmate.pharmacy.domain.identity.PharmacyMembership(
                    staffId, missingPharmacy)));
    when(pharmacies.findById(missingPharmacy)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> directory.load(staffId)).isInstanceOf(ApiException.class);
    when(pharmacies.findById(pharmacy.getId())).thenReturn(Optional.of(pharmacy));
    when(memberships.findById(staffId))
        .thenReturn(
            Optional.of(
                new in.medmate.pharmacy.domain.identity.PharmacyMembership(
                    staffId, pharmacy.getId())));
    when(accounts.findById(pharmacy.getOwnerAccountId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> directory.load(staffId)).isInstanceOf(ApiException.class);
    Account owner = new Account(id, "+919800000001", "pharmacy", "Ada", now);
    owner.setDisabled(true);
    when(accounts.findById(id)).thenReturn(Optional.of(owner));
    when(permissions.findByAccountId(staffId))
        .thenReturn(
            List.of(
                new in.medmate.pharmacy.domain.identity.PharmacyPermission(
                    UUID.randomUUID(), staffId, "users:read")));
    assertThat(directory.load(staffId).pharmacyRestricted()).isTrue();
  }

  @Test
  void outletCommitsSwapAndRemoveDocuments() {
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    var documents = mock(in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository.class);
    var hours = mock(in.medmate.pharmacy.persistence.identity.PharmacyHourRepository.class);
    PharmacyMail mail = mock(PharmacyMail.class);
    OutletCommits commits = new OutletCommits(pharmacies, documents, hours, mail);
    UUID pharmacyId = UUID.randomUUID();
    Instant now = Instant.parse("2026-12-13T08:00:00Z");
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                commits.saveInvoice(
                    pharmacyId,
                    new in.medmate.pharmacy.domain.identity.Pharmacy.InvoiceDraft(
                        "classic", "#112233", "Bill", "MM", "Sign", "", false, "", true, false),
                    List.of(),
                    false,
                    now))
        .isInstanceOf(ApiException.class);
    in.medmate.pharmacy.domain.identity.Pharmacy pharmacy =
        new in.medmate.pharmacy.domain.identity.Pharmacy(pharmacyId, UUID.randomUUID(), now);
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    var existing =
        new in.medmate.pharmacy.domain.identity.PharmacyDocument(
            UUID.randomUUID(), pharmacyId, "logo", "old-logo", "image/png");
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "logo")).thenReturn(Optional.of(existing));
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "gst")).thenReturn(Optional.empty());
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "banner")).thenReturn(Optional.empty());
    List<String> removed =
        commits.saveProfile(
            pharmacyId,
            draft(),
            null,
            List.of(
                new UploadSwap.Staged("logo", "new-logo", "image/png", "old-logo"),
                new UploadSwap.Staged("gst", "gst-key", "application/pdf", null)),
            List.of("banner", "logo"),
            false,
            now);
    assertThat(removed).contains("old-logo");
    commits.saveProfile(
        pharmacyId,
        draft(),
        List.of(
            new in.medmate.pharmacy.domain.identity.PharmacyChecks.DayHours(
                "monday", true, null, null)),
        List.of(),
        List.of(),
        true,
        now);
    for (boolean reopen : new boolean[] {false, true}) {
      commits.saveInvoice(
          pharmacyId,
          new in.medmate.pharmacy.domain.identity.Pharmacy.InvoiceDraft(
              "classic", "#112233", "Bill", "MM", "Sign", "", false, "", true, false),
          List.of(),
          reopen,
          now);
    }
    // One email for each change that needs a new check, and none for the others.
    org.mockito.Mockito.verify(mail, org.mockito.Mockito.times(2))
        .send(pharmacy, in.medmate.pharmacy.domain.identity.PharmacyMails.changesReceived());
    pharmacy.decide("rejected", "admin", "no");
    assertThat(commits.saveSubmission(pharmacyId, draft(), null, List.of(), now)).isEmpty();
    org.mockito.Mockito.verify(mail)
        .send(pharmacy, in.medmate.pharmacy.domain.identity.PharmacyMails.received());
    pharmacy.applySubmission(draft(), now);
    assertThatThrownBy(() -> commits.saveSubmission(pharmacyId, draft(), null, List.of(), now))
        .isInstanceOf(ApiException.class);
  }

  private static in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft draft() {
    return new in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft(
        "Care",
        null,
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[]",
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        "ABCDE1234F",
        "DL",
        "FS",
        "TR",
        false,
        false,
        "Ada",
        "MM",
        null,
        false,
        false,
        false,
        false,
        "[]");
  }
}
