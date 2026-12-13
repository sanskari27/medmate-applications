package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;

public final class CustomerAccess {

  public static final String DENIED = "This action is not allowed.";

  CustomerAccess() {}

  public static boolean customer(Principal principal) {
    return principal != null && !principal.disabled() && principal.kind() == AccountKind.CUSTOMER;
  }

  public static boolean sections(Principal principal) {
    if (principal == null || principal.disabled()) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF && principal.subtypes().contains("sales");
  }
}
