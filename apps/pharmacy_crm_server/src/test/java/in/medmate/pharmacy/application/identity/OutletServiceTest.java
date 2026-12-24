package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft;
import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import in.medmate.pharmacy.domain.identity.PinCredential;
import in.medmate.pharmacy.infrastructure.identity.MemoryDocumentStore;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyHourRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@MockitoSettings(strictness = Strictness.LENIENT)
class OutletServiceTest {
  private final HealthAccessRepository views = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(views, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");
  private static final FilePart PDF = new FilePart("application/pdf", new byte[] {1});
  private static final FilePart PNG = new FilePart("image/png", new byte[] {1});
  private static final FilePart EMPTY = new FilePart("image/png", new byte[0]);
  private static final FilePart NO_BODY = new FilePart("image/png", null);

  private final UUID ownerId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final PharmacyDocumentRepository documents = mock(PharmacyDocumentRepository.class);
  private final PharmacyHourRepository hours = mock(PharmacyHourRepository.class);
  private final PinCredentialRepository pins = mock(PinCredentialRepository.class);
  private final OutletCommits commits = mock(OutletCommits.class);
  private final MemoryDocumentStore store = new MemoryDocumentStore();
  private Account account;
  private Pharmacy pharmacy;
  private OutletService outlets;

  @BeforeEach
  void setUp() {
    account = new Account(ownerId, "+919800000001", "pharmacy", "Ada", NOW);
    pharmacy = new Pharmacy(pharmacyId, ownerId, NOW);
    pharmacy.applySubmission(draft(), NOW);
    pharmacy.decide("approved", null, null);
    outlets =
        new OutletService(
            accounts,
            pharmacies,
            documents,
            hours,
            pins,
            commits,
            new UploadSwap(store),
            store,
            new AccountViews(),
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            access);
    when(pharmacies.findByOwnerAccountId(ownerId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId)).thenReturn(Optional.of(account));
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(List.of());
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "signature"))
        .thenReturn(
            Optional.of(
                new PharmacyDocument(
                    UUID.randomUUID(), pharmacyId, "signature", "old-sig", "image/png")));
    when(hours.findByPharmacyId(pharmacyId)).thenReturn(List.of());
    when(pins.findById(any())).thenReturn(Optional.empty());
  }

  @AfterEach
  void signOut() {
    CurrentPrincipal.clear();
  }

  @Test
  void submitStoresTheApplicationAndReloadsIt() {
    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    assertThatThrownBy(() -> outlets.submit(customer, application("Care", EMPTY)))
        .hasMessage("Only the pharmacy owner can submit");
    when(pharmacies.findByOwnerAccountId(ownerId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.submit(owner(), application("Care", EMPTY)))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.findByOwnerAccountId(ownerId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.submit(owner(), application("Care", EMPTY)))
        .hasMessage("Session was not accepted.");
    when(accounts.findById(ownerId)).thenReturn(Optional.of(account));
    assertThatThrownBy(() -> outlets.submit(owner(), application(null, EMPTY)))
        .hasMessage("Pharmacy name is required");
    assertThatThrownBy(() -> outlets.submit(owner(), application("Care", EMPTY, "nope")))
        .hasMessage("Opening hours are not valid.");

    assertThat(outlets.submit(owner(), application("Care", NO_BODY)).pharmacyId())
        .isEqualTo(pharmacyId);
    assertThat(outlets.submit(owner(), application("Care", EMPTY)).status()).isEqualTo("approved");

    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.submit(owner(), application("Care", PNG)))
        .isInstanceOf(NoSuchElementException.class);
  }

  @Test
  void readsVerificationProfileAndInvoice() {
    pharmacy.decide("rejected", "admin", "no");
    when(documents.findByPharmacyId(pharmacyId))
        .thenReturn(
            List.of(
                new PharmacyDocument(
                    UUID.randomUUID(), pharmacyId, "logo", "logo-key", "image/png")));
    when(hours.findByPharmacyId(pharmacyId))
        .thenReturn(
            List.of(
                new PharmacyHour(UUID.randomUUID(), pharmacyId, "nope", true, null, null),
                new PharmacyHour(
                    UUID.randomUUID(), pharmacyId, "monday", false, "09:00", "18:00")));
    assertThat(outlets.application(owner()).rejection().comment()).isEqualTo("no");
    assertThat(outlets.application(owner()).openingHours()).hasSize(1);
    pharmacy.decide("approved", null, null);

    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    assertThatThrownBy(() -> outlets.verification(customer))
        .hasMessage("Verification is for a pharmacy account");
    assertThatThrownBy(
            () -> outlets.verification(new Principal(ownerId, AccountKind.PHARMACY_OWNER, null)))
        .hasMessage("Verification is for a pharmacy account");
    Principal staff = new Principal(UUID.randomUUID(), AccountKind.PHARMACY_STAFF, pharmacyId);
    assertThat(outlets.verification(staff).pharmacyId()).isEqualTo(pharmacyId);
    when(pins.findById(any())).thenReturn(Optional.empty());
    assertThat(outlets.verification(owner()).pinSetupRequired()).isTrue();
    when(pins.findById(any())).thenReturn(Optional.of(new PinCredential(ownerId, "hash", NOW)));
    assertThat(outlets.verification(owner()).pinSetupRequired()).isFalse();
    when(pins.findById(any())).thenReturn(Optional.empty());
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.verification(staff)).hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));

    assertThatThrownBy(() -> outlets.invoice(customer))
        .hasMessage("Invoice settings cannot be read");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.invoice(owner())).hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.invoice(owner())).hasMessage("Pharmacy was not found");
    when(accounts.findById(ownerId)).thenReturn(Optional.of(account));
    assertThat(outlets.invoice(owner()).pharmacy().name()).isEqualTo("Care");
    pharmacy.applyInvoice(
        new Pharmacy.InvoiceDraft(
            "modern", "#112233", "Bill", "MM", "Sign", "bank", true, "pay", true, false),
        false,
        NOW);
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(stored(true));
    assertThat(outlets.invoice(owner()).logo()).isEqualTo("logo-key");
    assertThat(outlets.invoice(owner()).signature()).isEqualTo("signature-key");
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(List.of());
    assertThat(outlets.invoice(owner()).logo()).isNull();
    assertThat(outlets.invoice(owner()).signature()).isNull();
    when(pins.findById(ownerId)).thenReturn(Optional.of(new PinCredential(ownerId, "hash", NOW)));
    assertThat(outlets.invoice(owner()).showBank()).isTrue();
  }

  @Test
  void profileAndInvoiceUpdatesCoverReopenAndRemoval() {
    Pharmacy pending = new Pharmacy(UUID.randomUUID(), ownerId, NOW);
    when(pharmacies.findByOwnerAccountId(ownerId)).thenReturn(Optional.of(pending));
    assertThatThrownBy(
            () ->
                outlets.updateProfile(owner(), profile(null, null, null, null, null, false, false)))
        .hasMessage("Profile can only be changed while the pharmacy is approved");
    when(pharmacies.findByOwnerAccountId(ownerId)).thenReturn(Optional.of(pharmacy));
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(stored(false));
    assertThatThrownBy(
            () ->
                outlets.updateProfile(owner(), profile(null, null, null, null, "{", false, false)))
        .hasMessage("Extra details are not valid.");
    assertThatThrownBy(
            () ->
                outlets.updateProfile(
                    owner(), profile(null, null, null, "nope", null, false, false)))
        .hasMessage("Opening hours are not valid.");
    assertThatThrownBy(() -> outlets.updateProfile(owner(), named("")))
        .hasMessage("Pharmacy name is required");

    PharmacyDocument logo =
        new PharmacyDocument(UUID.randomUUID(), pharmacyId, "logo", "logo-key", "image/png");
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "logo")).thenReturn(Optional.of(logo));
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "banner")).thenReturn(Optional.empty());
    assertThat(
            outlets
                .updateProfile(owner(), profile(null, null, null, null, null, false, false))
                .status())
        .isEqualTo("approved");
    assertThat(
            outlets
                .updateProfile(owner(), profile(null, null, null, " ", "[]", true, false))
                .pharmacyId())
        .isEqualTo(pharmacyId);
    assertThat(
            outlets
                .updateProfile(
                    owner(),
                    profile(
                        PNG,
                        PNG,
                        NO_BODY,
                        hoursJson(),
                        "[{\"label\":\"a\",\"value\":\"b\"}]",
                        true,
                        true))
                .status())
        .isEqualTo("approved");
    assertThat(
            outlets
                .updateProfile(owner(), profile(null, EMPTY, PNG, null, null, true, true))
                .pharmacyId())
        .isEqualTo(pharmacyId);

    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                outlets.updateProfile(
                    owner(), profile(null, EMPTY, null, hoursJson(), null, false, false)))
        .isInstanceOf(NoSuchElementException.class);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));

    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    assertThatThrownBy(
            () ->
                outlets.updateInvoice(
                    customer, invoice(null, PNG, "bank", "pay", true, true, true)))
        .hasMessage("Invoice settings cannot be updated");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                outlets.updateInvoice(owner(), invoice(null, PNG, "bank", "pay", true, true, true)))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    assertThatThrownBy(() -> outlets.updateInvoice(owner(), badTemplate()))
        .hasMessage("Invoice template is not recognised");
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(stored(true));
    assertThat(
            outlets
                .updateInvoice(owner(), invoice(PNG, PNG, "bank", "pay", true, false, true))
                .pinSetupRequired())
        .isTrue();
    when(pins.findById(ownerId)).thenReturn(Optional.of(new PinCredential(ownerId, "hash", NOW)));
    assertThat(
            outlets
                .updateInvoice(owner(), invoice(null, null, null, null, false, false, false))
                .pinSetupRequired())
        .isFalse();
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy), Optional.empty());
    assertThatThrownBy(
            () -> outlets.updateInvoice(owner(), invoice(null, null, "", "", false, true, false)))
        .isInstanceOf(NoSuchElementException.class);
  }

  @Test
  void downloadChecksTheSlotTheReaderAndTheBytes() {
    Principal admin = new Principal(UUID.randomUUID(), AccountKind.ADMIN, null);
    assertThatThrownBy(() -> outlets.download(admin, pharmacyId, "nope"))
        .hasMessage("Document is not recognised");
    Principal stranger = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    CurrentPrincipal.set(stranger);
    assertThatThrownBy(() -> outlets.download(stranger, pharmacyId, "logo"))
        .hasMessage("Document is not available");
    Principal emptyStaff =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of());
    CurrentPrincipal.set(emptyStaff);
    assertThatThrownBy(() -> outlets.download(emptyStaff, pharmacyId, "logo"))
        .hasMessage("Document is not available");
    // A refused try is remembered.
    verify(views).save(any());
    CurrentPrincipal.set(admin);
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "logo")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> outlets.download(admin, pharmacyId, "logo"))
        .hasMessage("Document was not found");
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "logo"))
        .thenReturn(
            Optional.of(
                new PharmacyDocument(
                    UUID.randomUUID(), pharmacyId, "logo", "absent", "image/png")));
    assertThatThrownBy(() -> outlets.download(admin, pharmacyId, "logo"))
        .hasMessage("Document was not found");
    String key = store.put(pharmacyId, "logo", new byte[] {9}, "image/png");
    when(documents.findByPharmacyIdAndSlot(pharmacyId, "logo"))
        .thenReturn(
            Optional.of(
                new PharmacyDocument(UUID.randomUUID(), pharmacyId, "logo", key, "image/png")));
    assertThat(outlets.download(owner(), pharmacyId, "logo").body()).containsExactly(9);
  }

  private Principal owner() {
    return new Principal(
        ownerId,
        AccountKind.PHARMACY_OWNER,
        pharmacyId,
        false,
        false,
        "approved",
        List.of(),
        List.of());
  }

  private static OutletDraft draft() {
    return new OutletDraft(
        "Care",
        "hi",
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[\"Retail Pharmacy\"]",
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

  private List<PharmacyDocument> stored(boolean logo) {
    List<String> slots =
        new ArrayList<>(
            List.of(
                "gst",
                "pan",
                "drug-licence",
                "fssai",
                "trade-licence",
                "pharmacist-certificate",
                "signature"));
    if (logo) {
      slots.add("logo");
    }
    List<PharmacyDocument> rows = new ArrayList<>();
    for (String slot : slots) {
      rows.add(
          new PharmacyDocument(
              UUID.randomUUID(), pharmacyId, slot, slot + "-key", "application/pdf"));
    }
    return rows;
  }

  private static String hoursJson() {
    StringBuilder builder = new StringBuilder("[");
    int index = 0;
    for (String day : in.medmate.pharmacy.domain.identity.PharmacyChecks.DAYS) {
      if (index++ > 0) {
        builder.append(',');
      }
      builder.append("{\"day\":\"").append(day).append("\",\"closed\":true}");
    }
    return builder.append(']').toString();
  }

  private OutletService.ApplicationForm application(String name, FilePart logo) {
    return application(name, logo, null);
  }

  private OutletService.ApplicationForm application(String name, FilePart logo, String opening) {
    return new OutletService.ApplicationForm(
        name,
        "hi",
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        List.of("Retail Pharmacy"),
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        PDF,
        "ABCDE1234F",
        PDF,
        "DL",
        PDF,
        "FS",
        PDF,
        "TR",
        PDF,
        false,
        true,
        "Ada",
        PDF,
        "MM",
        PNG,
        "pay",
        true,
        false,
        null,
        false,
        true,
        logo,
        null,
        opening);
  }

  private OutletService.ProfileForm named(String name) {
    OutletService.ProfileForm form = profile(null, null, null, null, null, false, false);
    return new OutletService.ProfileForm(
        name,
        form.tagline(),
        form.email(),
        form.address(),
        form.city(),
        form.state(),
        form.pincode(),
        form.latitude(),
        form.longitude(),
        form.businessTypes(),
        form.industry(),
        form.registrationType(),
        form.gstin(),
        form.gst(),
        form.pan(),
        form.panCard(),
        form.drugLicenceNo(),
        form.drugLicence(),
        form.fssaiNo(),
        form.fssai(),
        form.tradeLicenceNo(),
        form.tradeLicence(),
        form.enableTds(),
        form.enableTcs(),
        form.eInvoicing(),
        form.pharmacistName(),
        form.pharmacistCertificate(),
        form.logo(),
        form.banner(),
        form.phone(),
        form.openingHours(),
        form.extraDetails(),
        form.removeLogo(),
        form.removeBanner());
  }

  private OutletService.ProfileForm profile(
      FilePart gst,
      FilePart logo,
      FilePart banner,
      String opening,
      String extras,
      boolean removeLogo,
      boolean removeBanner) {
    return new OutletService.ProfileForm(
        "Care",
        "hi",
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        List.of("Retail Pharmacy"),
        "Retail",
        "Proprietorship",
        "29ABCDE1234F1Z5",
        gst,
        "ABCDE1234F",
        null,
        "DL",
        null,
        "FS",
        null,
        "TR",
        null,
        false,
        false,
        false,
        "Ada",
        null,
        logo,
        banner,
        null,
        opening,
        extras,
        removeLogo,
        removeBanner);
  }

  private OutletService.InvoiceForm badTemplate() {
    return new OutletService.InvoiceForm(
        "nope", "#112233", "Bill", "MM", "Sign", "bank", true, "pay", true, true, null, PNG);
  }

  private OutletService.InvoiceForm invoice(
      FilePart logo,
      FilePart signature,
      String bank,
      String terms,
      Boolean showBank,
      Boolean showLogo,
      Boolean showStamp) {
    return new OutletService.InvoiceForm(
        "classic", "#112233", "Bill", "MM", "Sign", bank, showBank, terms, showLogo, showStamp,
        logo, signature);
  }
}
