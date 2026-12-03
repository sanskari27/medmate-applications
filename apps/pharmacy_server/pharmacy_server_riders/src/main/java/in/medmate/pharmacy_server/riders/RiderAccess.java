package in.medmate.pharmacy_server.riders;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;

public final class RiderAccess {

    private RiderAccess() {}

    public static boolean allowed(AccountPrincipal principal) {
        return principal != null && !principal.disabled() && principal.accountType() == AccountType.RIDER;
    }
}
