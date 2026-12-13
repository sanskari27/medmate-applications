package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.care.CareErasure;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.prescriptions.PrescriptionErasure;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.CustomerPrivacy;
import in.medmate.pharmacy.domain.customer.CustomerProfile;
import in.medmate.pharmacy.domain.customer.PartnerInterest;
import in.medmate.pharmacy.domain.customer.ProfileRules;
import in.medmate.pharmacy.domain.customer.ProfileRules.Partner;
import in.medmate.pharmacy.domain.customer.ProfileRules.Privacy;
import in.medmate.pharmacy.domain.customer.ProfileRules.Profile;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRules;
import in.medmate.pharmacy.persistence.customer.CustomerPrivacyRepository;
import in.medmate.pharmacy.persistence.customer.CustomerProfileRepository;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.customer.PartnerInterestRepository;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.customer.WalletEntryRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerProfileService {

  private static final Logger log = LoggerFactory.getLogger(CustomerProfileService.class);

  private final AccountRepository accounts;
  private final CustomerProfileRepository profiles;
  private final CustomerPrivacyRepository privacy;
  private final PartnerInterestRepository interests;
  private final DeliveryAddressRepository addresses;
  private final WalletEntryRepository entries;
  private final WalletAccountRepository wallets;
  private final PatientService patients;
  private final CareErasure care;
  private final PrescriptionErasure prescriptions;
  private final AppClock clock;

  public CustomerProfileService(
      AccountRepository accounts,
      CustomerProfileRepository profiles,
      CustomerPrivacyRepository privacy,
      PartnerInterestRepository interests,
      DeliveryAddressRepository addresses,
      WalletEntryRepository entries,
      WalletAccountRepository wallets,
      PatientService patients,
      CareErasure care,
      PrescriptionErasure prescriptions,
      AppClock clock) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.privacy = privacy;
    this.interests = interests;
    this.addresses = addresses;
    this.entries = entries;
    this.wallets = wallets;
    this.patients = patients;
    this.care = care;
    this.prescriptions = prescriptions;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ProfileBody get() {
    Account account = account(customer());
    return new ProfileBody(view(account, profiles.findById(account.getId()).orElse(null)));
  }

  @Transactional
  public ProfileBody save(JsonNode body) {
    Account account = account(customer());
    Profile draft =
        CustomerBodies.check(
            () ->
                ProfileRules.profile(
                    CustomerBodies.fields(body, ProfileRules.DETAILS), clock.today()));
    account.setDisplayName(StaffRules.displayName(draft.displayName()));
    accounts.save(account);
    CustomerProfile row = profiles.findById(account.getId()).orElse(null);
    if (row == null) {
      row = CustomerProfile.create(account.getId(), draft, clock.instant());
    } else {
      row.apply(draft, clock.instant());
    }
    profiles.save(row);
    // Clinical notes stay on the patient row. This only stores the account id.
    String digits = ProfileRules.national(account.getPhone());
    if (digits != null) {
      patients.linkAccount(digits, account.getId());
    }
    return new ProfileBody(view(account, row));
  }

  @Transactional
  public void erase() {
    Account account = account(customer());
    account.setDisabled(true);
    accounts.save(account);
    log.info("customer account disabled accountId={}", account.getId());
  }

  @Transactional(readOnly = true)
  public PrivacyBody privacy() {
    UUID id = account(customer()).getId();
    return new PrivacyBody(flags(privacy.findById(id).orElse(null)));
  }

  @Transactional
  public PrivacyBody savePrivacy(JsonNode body) {
    UUID id = account(customer()).getId();
    Privacy draft =
        CustomerBodies.check(
            () -> ProfileRules.privacy(CustomerBodies.fields(body, ProfileRules.PRIVACY)));
    CustomerPrivacy row = privacy.findById(id).orElse(null);
    if (row == null) {
      row = CustomerPrivacy.create(id, draft, clock.instant());
    } else {
      row.apply(draft, clock.instant());
    }
    privacy.save(row);
    return new PrivacyBody(flags(row));
  }

  @Transactional
  public PartnerBody partner(JsonNode body) {
    UUID id = account(customer()).getId();
    Partner draft =
        CustomerBodies.check(
            () -> ProfileRules.partner(CustomerBodies.fields(body, ProfileRules.PARTNER)));
    PartnerInterest row = interests.save(PartnerInterest.create(id, draft, clock.instant()));
    return new PartnerBody(row.getId());
  }

  public record ProfileView(
      String displayName,
      String email,
      String birthday,
      String gender,
      String bloodGroup,
      List<String> allergies,
      String allergyNote,
      String emergencyName,
      String emergencyPhone) {}

  public record ProfileBody(ProfileView profile) {}

  public record Flags(boolean location, boolean notifications, boolean camera) {}

  public record Consents(boolean health, boolean usage, boolean offers, boolean payments) {}

  public record PrivacyView(Flags permissions, Consents consents) {}

  public record PrivacyBody(PrivacyView privacy) {}

  public record PartnerBody(UUID id) {}

  private static ProfileView view(Account account, CustomerProfile row) {
    if (row == null) {
      return new ProfileView(
          account.getDisplayName(), null, null, null, null, List.of(), null, null, null);
    }
    return new ProfileView(
        account.getDisplayName(),
        row.getEmail(),
        row.getBirthday() == null ? null : row.getBirthday().toString(),
        row.getGender(),
        row.getBloodGroup(),
        ProfileRules.split(row.getAllergies()),
        row.getAllergyNote(),
        row.getEmergencyName(),
        row.getEmergencyPhone());
  }

  private static PrivacyView flags(CustomerPrivacy row) {
    if (row == null) {
      return new PrivacyView(
          new Flags(false, false, false), new Consents(false, false, false, false));
    }
    return new PrivacyView(
        new Flags(row.isLocation(), row.isNotifications(), row.isCamera()),
        new Consents(row.isHealth(), row.isUsage(), row.isOffers(), row.isPayments()));
  }

  public boolean sharesHealth(UUID accountId) {
    return privacy.findById(accountId).map(CustomerPrivacy::isHealth).orElse(false);
  }

  public boolean allowsPush(UUID accountId) {
    return privacy.findById(accountId).map(CustomerPrivacy::isNotifications).orElse(false);
  }

  private Account account(UUID id) {
    return accounts.findById(id).orElseThrow(() -> ApiException.notFound(ProfileRules.ACCOUNT));
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
