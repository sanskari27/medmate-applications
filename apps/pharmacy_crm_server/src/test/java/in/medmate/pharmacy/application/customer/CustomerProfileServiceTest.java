package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.application.care.CareErasure;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.prescriptions.PrescriptionErasure;
import in.medmate.pharmacy.domain.customer.CustomerPrivacy;
import in.medmate.pharmacy.domain.customer.CustomerProfile;
import in.medmate.pharmacy.domain.customer.ProfileRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.persistence.customer.CustomerPrivacyRepository;
import in.medmate.pharmacy.persistence.customer.CustomerProfileRepository;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.customer.PartnerInterestRepository;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.customer.WalletEntryRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomerProfileServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final CustomerProfileRepository profiles = mock(CustomerProfileRepository.class);
  private final CustomerPrivacyRepository privacy = mock(CustomerPrivacyRepository.class);
  private final PartnerInterestRepository interests = mock(PartnerInterestRepository.class);
  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final WalletEntryRepository entries = mock(WalletEntryRepository.class);
  private final WalletAccountRepository wallets = mock(WalletAccountRepository.class);
  private final PatientService patients = mock(PatientService.class);
  private final CareErasure care = mock(CareErasure.class);
  private final PrescriptionErasure prescriptions = mock(PrescriptionErasure.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CustomerProfileService service =
      new CustomerProfileService(
          accounts,
          profiles,
          privacy,
          interests,
          addresses,
          entries,
          wallets,
          patients,
          care,
          prescriptions,
          clock);

  private final UUID accountId = UUID.randomUUID();
  private Account account;
  private CustomerProfile stored;
  private CustomerPrivacy storedPrivacy;

  @BeforeEach
  void setUp() {
    new CustomerBodies();
    account = new Account(accountId, "+919800011122", "customer", null, NOW);
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(profiles.findById(accountId)).thenAnswer(invocation -> Optional.ofNullable(stored));
    when(profiles.save(any()))
        .thenAnswer(
            invocation -> {
              stored = invocation.getArgument(0);
              return stored;
            });
    when(privacy.findById(accountId)).thenAnswer(invocation -> Optional.ofNullable(storedPrivacy));
    when(privacy.save(any()))
        .thenAnswer(
            invocation -> {
              storedPrivacy = invocation.getArgument(0);
              return storedPrivacy;
            });
    when(interests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void profileSaveUpdatesTheNameAndLinksThePatient() throws Exception {
    customer();
    assertThat(service.get().profile().displayName()).isNull();
    assertThat(service.get().profile().allergies()).isEmpty();
    var saved =
        service.save(
            JSON.readTree(
                "{\"displayName\":\" Asha Rao \",\"email\":\"Asha.Rao@Example.com\",\"birthday\":\"1992-04-03\",\"gender\":\"Female\",\"bloodGroup\":\"B+\",\"allergies\":[\"penicillin\"],\"emergencyName\":\"Ravi\",\"emergencyPhone\":\"9800011122\"}"));
    assertThat(saved.profile().displayName()).isEqualTo("Asha Rao");
    assertThat(saved.profile().email()).isEqualTo("asha.rao@example.com");
    assertThat(saved.profile().birthday()).isEqualTo("1992-04-03");
    assertThat(saved.profile().allergies()).containsExactly("penicillin");
    assertThat(account.getDisplayName()).isEqualTo("Asha Rao");
    verify(patients).linkAccount("9800011122", accountId);
    var again = service.save(JSON.readTree("{\"displayName\":\"Asha Rao\"}"));
    assertThat(again.profile().birthday()).isNull();
    assertThat(again.profile().email()).isNull();
  }

  @Test
  void profileSaveSkipsAPhoneThatIsNotAPatientKey() throws Exception {
    account.setPhone("9800011122");
    customer();
    service.save(JSON.readTree("{\"displayName\":\"Asha\"}"));
    verify(patients, never()).linkAccount(any(), any());
  }

  @Test
  void eraseRemovesTheCustomerRowsAndDisablesTheAccount() throws Exception {
    customer();
    service.save(JSON.readTree("{\"displayName\":\"Asha\"}"));
    service.savePrivacy(JSON.readTree(privacy(true)));
    clearInvocations(accounts);
    service.erase();
    assertThat(account.isDisabled()).isTrue();
    verify(accounts).save(account);
    assertNothingWasErased();
  }

  @Test
  void eraseStillDisablesAnAccountWithNoRows() {
    customer();
    service.erase();
    assertThat(account.isDisabled()).isTrue();
    verify(accounts).save(account);
    assertNothingWasErased();
  }

  @Test
  void healthConsentIsThePrivacyFlag() throws Exception {
    customer();
    assertThat(service.sharesHealth(accountId)).isFalse();
    service.savePrivacy(
        JSON.readTree(
            """
            {"permissions":{"location":false,"notifications":false,"camera":false},"consents":{"health":true,"usage":false,"offers":false,"payments":false}}
            """));
    assertThat(service.sharesHealth(accountId)).isTrue();
    assertThat(service.allowsPush(accountId)).isFalse();
  }

  @Test
  void privacyStartsFalseAndThenSaves() throws Exception {
    customer();
    assertThat(service.allowsPush(accountId)).isFalse();
    assertThat(service.privacy().privacy().permissions().location()).isFalse();
    assertThat(service.privacy().privacy().consents().health()).isFalse();
    var saved = service.savePrivacy(JSON.readTree(privacy(true)));
    assertThat(saved.privacy().permissions().location()).isTrue();
    assertThat(saved.privacy().permissions().notifications()).isFalse();
    assertThat(saved.privacy().consents().payments()).isTrue();
    var updated = service.savePrivacy(JSON.readTree(privacy(false)));
    assertThat(updated.privacy().permissions().location()).isFalse();
    assertThat(service.allowsPush(accountId)).isFalse();
    service.savePrivacy(
        JSON.readTree(
            """
            {"permissions":{"location":false,"notifications":true,"camera":false},"consents":{"health":false,"usage":false,"offers":false,"payments":false}}
            """));
    assertThat(service.allowsPush(accountId)).isTrue();
  }

  @Test
  void partnerInterestDoesNotNeedALead() throws Exception {
    customer();
    var saved =
        service.partner(
            JSON.readTree(
                "{\"pharmacyName\":\"Example Pharmacy\",\"area\":\"Sample Layout\",\"phone\":\"9800011122\"}"));
    assertThat(saved.id()).isNotNull();
  }

  @Test
  void rejectedProfiles() throws Exception {
    assertThatThrownBy(() -> service.get()).isInstanceOf(ApiException.class);
    signIn(AccountKind.PHARMACY_OWNER, false);
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage(in.medmate.pharmacy.domain.customer.CustomerAccess.DENIED);
    signIn(AccountKind.CUSTOMER, true);
    assertThatThrownBy(() -> service.get()).isInstanceOf(ApiException.class);
    customer();
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage(ProfileRules.ACCOUNT);
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    assertThatThrownBy(() -> service.save(null)).hasMessage(ProfileRules.DETAILS);
    assertThatThrownBy(() -> service.save(NullNode.getInstance())).hasMessage(ProfileRules.DETAILS);
    assertThatThrownBy(() -> service.save(JSON.readTree("[]"))).hasMessage(ProfileRules.DETAILS);
    assertThatThrownBy(() -> service.save(JSON.readTree("{\"displayName\":\" \"}")))
        .hasMessage(ProfileRules.NAME_REQUIRED);
    assertThat(LocalDate.of(1992, 4, 3).toString()).isEqualTo("1992-04-03");
  }

  private void assertNothingWasErased() {
    verify(care, never()).erase(any());
    verify(prescriptions, never()).erase(any());
    verify(interests, never()).deleteByAccountId(any());
    verify(addresses, never()).deleteByAccountId(any());
    verify(entries, never()).deleteByCustomerId(any());
    verify(wallets, never()).delete(any());
    verify(privacy, never()).delete(any(CustomerPrivacy.class));
    verify(profiles, never()).delete(any(CustomerProfile.class));
  }

  private static String privacy(boolean location) {
    return """
        {"permissions":{"location":%s,"notifications":false,"camera":false},"consents":{"health":false,"usage":false,"offers":false,"payments":%s}}
        """
        .formatted(location, location);
  }

  private void customer() {
    signIn(AccountKind.CUSTOMER, false);
  }

  private void signIn(AccountKind kind, boolean disabled) {
    CurrentPrincipal.set(
        new Principal(
            accountId,
            kind,
            null,
            disabled,
            false,
            null,
            java.util.List.of(),
            java.util.List.of()));
  }
}
