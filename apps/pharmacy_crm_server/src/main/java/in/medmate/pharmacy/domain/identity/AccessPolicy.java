package in.medmate.pharmacy.domain.identity;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;

public final class AccessPolicy {

  AccessPolicy() {}

  public static boolean pharmacy(Principal principal, UUID pharmacyId, String key) {
    if (principal.disabled() || key == null || pharmacyId == null) {
      return false;
    }
    if (!pharmacyId.equals(principal.pharmacyId())) {
      return false;
    }
    if (!"approved".equals(principal.verificationStatus())) {
      return false;
    }
    if (principal.kind() == AccountKind.PHARMACY_OWNER) {
      return true;
    }
    return principal.kind() == AccountKind.PHARMACY_STAFF && principal.permissions().contains(key);
  }

  public static boolean documentReader(Principal principal, UUID pharmacyId) {
    if (StaffRight.PHARMACY_TAX_READ.allows(principal)) {
      return true;
    }
    return !principal.disabled()
        && principal.kind() == AccountKind.PHARMACY_OWNER
        && pharmacyId.equals(principal.pharmacyId());
  }

  public static List<String> queueStatuses(String status) {
    if (status == null || status.isBlank()) {
      return List.of("pending_compliance", "pending_admin");
    }
    if ("pending_compliance".equals(status) || "pending_admin".equals(status)) {
      return List.of(status);
    }
    return List.of();
  }
}
