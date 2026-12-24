package in.medmate.pharmacy.shared.security;

import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.List;
import java.util.UUID;

/**
 * @param session the signed-in device, or null when it is not known
 */
public record Principal(
    UUID accountId,
    AccountKind kind,
    UUID pharmacyId,
    boolean disabled,
    boolean pharmacyRestricted,
    String verificationStatus,
    List<String> permissions,
    List<String> subtypes,
    UUID session) {

  public Principal(
      UUID accountId,
      AccountKind kind,
      UUID pharmacyId,
      boolean disabled,
      boolean pharmacyRestricted,
      String verificationStatus,
      List<String> permissions,
      List<String> subtypes) {
    this(
        accountId,
        kind,
        pharmacyId,
        disabled,
        pharmacyRestricted,
        verificationStatus,
        permissions,
        subtypes,
        null);
  }

  public Principal(UUID accountId, AccountKind kind, UUID pharmacyId) {
    this(accountId, kind, pharmacyId, false, false, null, List.of(), List.of());
  }

  public Principal {
    permissions = List.copyOf(permissions);
    subtypes = List.copyOf(subtypes);
  }

  /** The same person, who asks from this device. */
  public Principal on(UUID device) {
    return new Principal(
        accountId,
        kind,
        pharmacyId,
        disabled,
        pharmacyRestricted,
        verificationStatus,
        permissions,
        subtypes,
        device);
  }

  /** Somebody who works for MedMate. */
  public boolean staff() {
    return kind == AccountKind.ADMIN || kind == AccountKind.PLATFORM_STAFF;
  }

  public UUID requirePharmacyId() {
    if (pharmacyId == null) {
      throw ApiException.forbidden("This account is not signed in to a pharmacy.");
    }
    return pharmacyId;
  }
}
