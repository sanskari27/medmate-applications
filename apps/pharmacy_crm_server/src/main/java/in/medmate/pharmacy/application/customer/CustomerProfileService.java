package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.domain.customer.ConsentEvent;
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
import in.medmate.pharmacy.persistence.customer.ConsentEventRepository;
import in.medmate.pharmacy.persistence.customer.CustomerPrivacyRepository;
import in.medmate.pharmacy.persistence.customer.CustomerProfileRepository;
import in.medmate.pharmacy.persistence.customer.PartnerInterestRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerProfileService {

  private final AccountRepository accounts;
  private final CustomerProfileRepository profiles;
  private final CustomerPrivacyRepository privacy;
  private final PartnerInterestRepository interests;
  private final ConsentEventRepository consents;
  private final PatientService patients;
  private final AppClock clock;

  public CustomerProfileService(
      AccountRepository accounts,
      CustomerProfileRepository profiles,
      CustomerPrivacyRepository privacy,
      PartnerInterestRepository interests,
      ConsentEventRepository consents,
      PatientService patients,
      AppClock clock) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.privacy = privacy;
    this.interests = interests;
    this.consents = consents;
    this.patients = patients;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ProfileBody get() {
    Account account = account(customer());
    return new ProfileBody(view(account, profiles.findById(account.getId()).orElse(null)));
  }

  @Transactional
  public ProfileBody save(JsonNode body) {
    // Locked, so that a name does not return to an account that is deleted at the same moment.
    Account account =
        accounts
            .lockById(customer())
            .filter(row -> !row.isDisabled())
            .orElseThrow(() -> ApiException.notFound(ProfileRules.ACCOUNT));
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
    Consents before = flags(row).consents();
    if (row == null) {
      row = CustomerPrivacy.create(id, draft, clock.instant());
    } else {
      row.apply(draft, clock.instant());
    }
    privacy.save(row);
    PrivacyView saved = flags(row);
    record(id, before, saved.consents());
    return new PrivacyBody(saved);
  }

  /** The settings row holds only the last answer. Proof of consent needs each change. */
  private void record(UUID id, Consents before, Consents now) {
    record(id, "health", before.health(), now.health());
    record(id, "usage", before.usage(), now.usage());
    record(id, "offers", before.offers(), now.offers());
    record(id, "payments", before.payments(), now.payments());
  }

  private void record(UUID id, String consent, boolean before, boolean now) {
    if (before != now) {
      consents.save(ConsentEvent.of(id, consent, now, clock.instant()));
    }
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
