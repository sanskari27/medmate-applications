package in.medmate.pharmacy.domain.catalog;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;

public final class CatalogAccess {

  private CatalogAccess() {}

  public static boolean editor(Principal principal) {
    if (principal == null || principal.disabled()) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF && principal.subtypes().contains("sales");
  }
}
