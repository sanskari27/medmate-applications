package in.medmate.pharmacy.domain.prep;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;

public final class PrepAccess {

  PrepAccess() {}

  public static boolean allowed(Principal principal) {
    if (principal.disabled()) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF && principal.subtypes().contains("sales");
  }
}
