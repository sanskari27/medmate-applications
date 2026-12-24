package in.medmate.pharmacy.domain.identity;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;

public enum StaffRole {
  FINANCE("finance", "Finance"),
  SUPPORT("support", "Support"),
  SALES("sales", "Sales"),
  COMPLIANCE("compliance", "Compliance"),
  PHARMACIST("pharmacist", "Pharmacist"),
  ADMIN("admin", "Admin");

  private final String key;
  private final String label;

  StaffRole(String key, String label) {
    this.key = key;
    this.label = label;
  }

  public String key() {
    return key;
  }

  public String label() {
    return label;
  }

  boolean heldBy(Principal principal) {
    if (this == ADMIN) {
      return principal.kind() == AccountKind.ADMIN;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF && principal.subtypes().contains(key);
  }
}
