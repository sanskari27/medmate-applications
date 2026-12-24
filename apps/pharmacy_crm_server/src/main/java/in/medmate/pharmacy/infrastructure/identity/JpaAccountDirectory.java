package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyMembership;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyMembershipRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPermissionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaAccountDirectory implements AccountDirectory {

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final PharmacyMembershipRepository memberships;
  private final PharmacyPermissionRepository permissions;
  private final StaffSubtypeRepository subtypes;
  private final AppClock clock;

  public JpaAccountDirectory(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      PharmacyMembershipRepository memberships,
      PharmacyPermissionRepository permissions,
      StaffSubtypeRepository subtypes,
      AppClock clock) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.memberships = memberships;
    this.permissions = permissions;
    this.subtypes = subtypes;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public Principal load(UUID accountId) {
    return load(account(accountId));
  }

  @Override
  @Transactional(readOnly = true)
  public Principal signedIn(UUID accountId, int epoch) {
    Account account = account(accountId);
    if (account.getSessionEpoch() != epoch) {
      throw ApiException.unauthorized("Session was not accepted.");
    }
    return load(account);
  }

  private Account account(UUID accountId) {
    return accounts
        .findById(accountId)
        .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
  }

  private Principal load(Account account) {
    return switch (account.getAccountType()) {
      case "admin" ->
          principal(account, AccountKind.ADMIN, null, null, List.of(), List.of(), false);
      case "customer" ->
          principal(account, AccountKind.CUSTOMER, null, null, List.of(), List.of(), false);
      case "rider" ->
          principal(account, AccountKind.RIDER, null, null, List.of(), List.of(), false);
      case "staff" ->
          principal(
              account,
              AccountKind.PLATFORM_STAFF,
              null,
              null,
              List.of(),
              subtypeNames(account.getId()),
              false);
      case "pharmacy" -> pharmacyPrincipal(account);
      default -> throw ApiException.unauthorized("Session was not accepted.");
    };
  }

  private Principal pharmacyPrincipal(Account account) {
    var owned = pharmacies.findByOwnerAccountId(account.getId());
    if (owned.isPresent()) {
      Pharmacy pharmacy = owned.get();
      return principal(
          account,
          AccountKind.PHARMACY_OWNER,
          pharmacy.getId(),
          pharmacy.getVerificationStatus(),
          List.of(),
          List.of(),
          false);
    }
    PharmacyMembership membership = memberships.findById(account.getId()).orElse(null);
    if (membership == null) {
      return principal(
          account, AccountKind.PHARMACY_STAFF, null, null, List.of(), List.of(), false);
    }
    Pharmacy pharmacy =
        pharmacies
            .findById(membership.getPharmacyId())
            .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
    Account owner =
        accounts
            .findById(pharmacy.getOwnerAccountId())
            .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
    List<String> keys =
        permissions.findByAccountId(account.getId()).stream()
            .map(permission -> permission.getPermissionKey())
            .toList();
    return principal(
        account,
        AccountKind.PHARMACY_STAFF,
        pharmacy.getId(),
        pharmacy.getVerificationStatus(),
        keys,
        List.of(),
        owner.isDisabled());
  }

  private List<String> subtypeNames(UUID accountId) {
    return subtypes.findByAccountId(accountId).stream().map(row -> row.getSubtype()).toList();
  }

  private Principal principal(
      Account account,
      AccountKind kind,
      UUID pharmacyId,
      String status,
      List<String> permissions,
      List<String> subtypes,
      boolean restricted) {
    return new Principal(
        account.getId(),
        kind,
        pharmacyId,
        !account.mayAct(clock.instant()),
        restricted,
        status,
        permissions,
        subtypes);
  }
}
