package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.StaffView;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.PharmacyMembership;
import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.identity.StaffRole;
import in.medmate.pharmacy.domain.identity.StaffRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyMembershipRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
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
  private final PinCredentialRepository pins;
  private final IdentityCommits commits;
  private final SecretHasher secrets;
  private final AccountViews views;
  private final AppClock clock;

  public StaffService(
      AccountRepository accounts,
      PharmacyMembershipRepository memberships,
      PharmacyPermissionRepository permissions,
      PinCredentialRepository pins,
      IdentityCommits commits,
      SecretHasher secrets,
      AccountViews views,
      AppClock clock) {
    this.accounts = accounts;
    this.memberships = memberships;
    this.permissions = permissions;
    this.pins = pins;
    this.commits = commits;
    this.secrets = secrets;
    this.views = views;
    this.clock = clock;
  }

  public record RoleView(String key, String label) {}

  public record RightView(String key, String area, List<String> roles) {}

  public record RoleGuide(List<RoleView> roles, List<RightView> rights) {}

  /** Every member of staff reads it, because a page without a right names the role that has it. */
  public RoleGuide roleGuide(Principal principal) {
    if (StaffRight.keys(principal).isEmpty()) {
      throw ApiException.forbidden("The role guide is for MedMate staff");
    }
    return new RoleGuide(
        Arrays.stream(StaffRole.values())
            .map(role -> new RoleView(role.key(), role.label()))
            .toList(),
        Arrays.stream(StaffRight.values())
            .map(
                right ->
                    new RightView(
                        right.key(),
                        right.area(),
                        right.roles().stream().map(StaffRole::key).toList()))
            .toList());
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
    Account account = accounts.lockById(id).orElse(null);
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

  private void replacePermissions(UUID accountId, List<String> values) {
    permissions.deleteByAccountId(accountId);
    permissions.flush();
    for (String key : values) {
      permissions.save(new PharmacyPermission(UUID.randomUUID(), accountId, key));
    }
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
