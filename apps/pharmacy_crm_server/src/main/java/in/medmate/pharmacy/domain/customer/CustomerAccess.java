package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;

public final class CustomerAccess {

  public static final String DENIED = "This action is not allowed.";

  CustomerAccess() {}

  public static boolean customer(Principal principal) {
    return principal != null && !principal.disabled() && principal.kind() == AccountKind.CUSTOMER;
  }
}
