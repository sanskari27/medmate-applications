package in.medmate.pharmacy.shared.security;

import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.List;
import java.util.UUID;

public record Principal(
    UUID accountId,
    AccountKind kind,
    UUID pharmacyId,
    boolean disabled,
    boolean pharmacyRestricted,
    String verificationStatus,
    List<String> permissions,
    List<String> subtypes) {

  public Principal(UUID accountId, AccountKind kind, UUID pharmacyId) {
    this(accountId, kind, pharmacyId, false, false, null, List.of(), List.of());
  }

  public Principal {
    permissions = List.copyOf(permissions);
    subtypes = List.copyOf(subtypes);
  }

  public UUID requirePharmacyId() {
    if (pharmacyId == null) {
      throw ApiException.forbidden("This account is not signed in to a pharmacy.");
    }
    return pharmacyId;
  }
}
