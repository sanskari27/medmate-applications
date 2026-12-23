package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.StaffView;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.PharmacyMembership;
import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.StaffRules;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyMembershipRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffService {

  private final AccountRepository accounts;
  private final PharmacyMembershipRepository memberships;
  private final PharmacyPermissionRepository permissions;
  private final StaffSubtypeRepository subtypes;
  private final PinCredentialRepository pins;
  private final IdentityCommits commits;
  private final SecretHasher secrets;
  private final AccountViews views;
  private final AppClock clock;

  public StaffService(
      AccountRepository accounts,
      PharmacyMembershipRepository memberships,
      PharmacyPermissionRepository permissions,
      StaffSubtypeRepository subtypes,
      PinCredentialRepository pins,
      IdentityCommits commits,
      SecretHasher secrets,
      AccountViews views,
      AppClock clock) {
    this.accounts = accounts;
    this.memberships = memberships;
    this.permissions = permissions;
    this.subtypes = subtypes;
    this.pins = pins;
    this.commits = commits;
    this.secrets = secrets;
    this.views = views;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<StaffView> platformStaff(Principal principal) {
    admin(principal);
    return accounts.findByAccountTypeOrderByDisplayNameAscPhoneAsc("staff").stream()
        .map(this::platformView)
        .toList();
  }

  @Transactional
  public StaffView createPlatformStaff(
      Principal principal, String phoneRaw, String displayName, List<String> subtypeValues) {
    admin(principal);
    String phone = phone(phoneRaw);
    String name = requiredName(displayName);
    String subtypeProblem = StaffRules.subtypesProblem(subtypeValues);
    if (subtypeProblem != null) {
      throw ApiException.badRequest(subtypeProblem);
    }
    if (accounts.existsByPhoneAndAccountType(phone, "admin")) {
      throw ApiException.conflict("A platform admin already exists for this phone");
    }
    if (accounts.existsByPhoneAndAccountType(phone, "staff")) {
      throw ApiException.conflict("A staff account already exists for this phone");
    }
    try {
      Account account =
          accounts.saveAndFlush(
              new Account(UUID.randomUUID(), phone, "staff", name, clock.instant()));
      replaceSubtypes(account.getId(), StaffRules.distinct(subtypeValues));
      return platformView(account);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A staff account already exists for this phone");
    }
  }

  @Transactional
  public StaffView updatePlatformStaff(
      Principal principal,
      UUID id,
      String displayName,
      List<String> subtypeValues,
      Boolean disabled) {
    admin(principal);
    Account account = staffAccount(id);
    if (displayName != null) {
      account.setDisplayName(requiredName(displayName));
    }
    if (subtypeValues != null) {
      String subtypeProblem = StaffRules.subtypesProblem(subtypeValues);
      if (subtypeProblem != null) {
        throw ApiException.badRequest(subtypeProblem);
      }
      replaceSubtypes(account.getId(), StaffRules.distinct(subtypeValues));
    }
    if (disabled != null) {
      account.setDisabled(disabled);
    }
    accounts.save(account);
    return platformView(account);
  }

  @Transactional(readOnly = true)
  public List<StaffView> pharmacyStaff(Principal principal) {
    owner(principal);
    List<StaffView> rows = new ArrayList<>();
    for (PharmacyMembership membership : memberships.findByPharmacyId(principal.pharmacyId())) {
      accounts
          .findById(membership.getAccountId())
          .ifPresent(account -> rows.add(pharmacyView(account, principal.pharmacyId())));
    }
    rows.sort(
        Comparator.comparing(StaffView::displayName, Comparator.nullsLast(String::compareTo))
            .thenComparing(StaffView::phone));
    return rows;
  }

  @Transactional(readOnly = true)
  public String exportPharmacyStaff(Principal principal) {
    List<in.medmate.pharmacy.domain.identity.StaffRules.StaffCsvRow> csv = new ArrayList<>();
    for (StaffView row : pharmacyStaff(principal)) {
      int enabled = row.permissions().size();
      csv.add(
          new in.medmate.pharmacy.domain.identity.StaffRules.StaffCsvRow(
              row.displayName(),
              row.phone(),
              enabled + " permissions",
              row.disabled(),
              row.pinSet()));
    }
    return in.medmate.pharmacy.domain.identity.StaffRules.csv(csv);
  }

  @Transactional
  public StaffView createPharmacyStaff(
      Principal principal,
      String phoneRaw,
      String displayName,
      String pin,
      List<String> permissionKeys) {
    owner(principal);
    String phone = phone(phoneRaw);
    String name = requiredName(displayName);
    if (!AuthRules.fourDigits(pin)) {
      throw ApiException.badRequest("PIN must be 4 digits");
    }
    String permissionProblem = StaffRules.permissionsProblem(permissionKeys);
    if (permissionProblem != null) {
      throw ApiException.badRequest(permissionProblem);
    }
    releaseLeaver(phone);
    if (accounts.existsByPhoneAndAccountType(phone, "pharmacy")) {
      throw ApiException.conflict("A pharmacy account already exists for this phone");
    }
    try {
      Account account =
          accounts.saveAndFlush(
              new Account(UUID.randomUUID(), phone, "pharmacy", name, clock.instant()));
      memberships.save(new PharmacyMembership(account.getId(), principal.pharmacyId()));
      replacePermissions(account.getId(), StaffRules.distinct(permissionKeys));
      commits.savePin(account.getId(), secrets.hash(pin), null, clock.instant());
      return pharmacyView(account, principal.pharmacyId());
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A pharmacy account already exists for this phone");
    }
  }

  @Transactional
  public StaffView updatePharmacyStaff(
      Principal principal,
      UUID id,
      String phoneRaw,
      String displayName,
      String pin,
      List<String> permissionKeys,
      Boolean disabled) {
    owner(principal);
    Account account = accounts.findById(id).orElse(null);
    if (account == null || !"pharmacy".equals(account.getAccountType())) {
      throw ApiException.notFound("Account was not found");
    }
    PharmacyMembership membership = memberships.findById(id).orElse(null);
    if (membership == null || !principal.pharmacyId().equals(membership.getPharmacyId())) {
      throw ApiException.notFound("Pharmacy staff were not found");
    }
    if (phoneRaw != null) {
      String phone = phone(phoneRaw);
      if (!phone.equals(account.getPhone())
          && accounts.existsByPhoneAndAccountType(phone, "pharmacy")) {
        throw ApiException.conflict("A pharmacy account already exists for this phone");
      }
      account.setPhone(phone);
    }
    if (displayName != null) {
      account.setDisplayName(requiredName(displayName));
    }
    if (pin != null) {
      if (!AuthRules.fourDigits(pin)) {
        throw ApiException.badRequest("PIN must be 4 digits");
      }
      commits.savePin(account.getId(), secrets.hash(pin), null, clock.instant());
    }
    if (permissionKeys != null) {
      String permissionProblem = StaffRules.permissionsProblem(permissionKeys);
      if (permissionProblem != null) {
        throw ApiException.badRequest(permissionProblem);
      }
      replacePermissions(account.getId(), StaffRules.distinct(permissionKeys));
    }
    if (disabled != null) {
      account.setDisabled(disabled);
    }
    accounts.save(account);
    return pharmacyView(account, principal.pharmacyId());
  }

  /** Staff blocked by their old shop free the number. Their old account stays for the records. */
  private void releaseLeaver(String phone) {
    accounts
        .findByPhoneAndAccountType(phone, "pharmacy")
        .filter(account -> account.isDisabled() && memberships.existsById(account.getId()))
        .ifPresent(
            account -> {
              account.releasePhone();
              accounts.saveAndFlush(account);
            });
  }

  private void replaceSubtypes(UUID accountId, List<String> values) {
    subtypes.deleteByAccountId(accountId);
    subtypes.flush();
    for (String subtype : values) {
      subtypes.save(new StaffSubtypeRow(UUID.randomUUID(), accountId, subtype));
    }
  }

  private void replacePermissions(UUID accountId, List<String> values) {
    permissions.deleteByAccountId(accountId);
    permissions.flush();
    for (String key : values) {
      permissions.save(new PharmacyPermission(UUID.randomUUID(), accountId, key));
    }
  }

  private StaffView platformView(Account account) {
    return views.staff(
        account,
        null,
        subtypes.findByAccountId(account.getId()).stream()
            .map(StaffSubtypeRow::getSubtype)
            .toList(),
        List.of(),
        pins.findById(account.getId()).isPresent());
  }

  private StaffView pharmacyView(Account account, UUID pharmacyId) {
    return views.staff(
        account,
        pharmacyId,
        List.of(),
        permissions.findByAccountId(account.getId()).stream()
            .map(PharmacyPermission::getPermissionKey)
            .toList(),
        pins.findById(account.getId()).isPresent());
  }

  private Account staffAccount(UUID id) {
    Account account = accounts.findById(id).orElse(null);
    if (account == null || !"staff".equals(account.getAccountType())) {
      throw ApiException.notFound("Account was not found");
    }
    return account;
  }

  private static void admin(Principal principal) {
    if (!AccessPolicy.enabledAdmin(principal)) {
      throw ApiException.forbidden("Only an admin can manage platform staff");
    }
  }

  private static void owner(Principal principal) {
    if (principal.disabled()
        || principal.kind() != AccountKind.PHARMACY_OWNER
        || !"approved".equals(principal.verificationStatus())) {
      throw ApiException.forbidden("Only an approved pharmacy owner can manage staff");
    }
  }

  private static String phone(String raw) {
    String normalized = PhoneNumbers.normalize(raw);
    if (normalized == null) {
      throw ApiException.badRequest("Enter an Indian mobile number");
    }
    return normalized;
  }

  private static String requiredName(String raw) {
    String name = StaffRules.displayName(raw);
    if (name == null) {
      throw ApiException.badRequest("Display name is required");
    }
    return name;
  }
}
