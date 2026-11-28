package in.medmate.pharmacy_server.coupons;

import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;

public final class CouponAccess {

    public static final String READ = "offers:read";
    public static final String CREATE = "offers:create";
    public static final String UPDATE = "offers:update";

    private CouponAccess() {}

    public static boolean manage(AccountPrincipal principal) {
        if (principal == null) {
            return false;
        }
        return Access.platform(principal.accountType(), principal.disabled(), principal.subtypes(), "sales");
    }

    public static boolean pharmacy(AccountPrincipal principal, String key) {
        if (principal == null) {
            return false;
        }
        return Access.pharmacy(
                principal.accountType(),
                principal.disabled(),
                principal.pharmacyRole(),
                principal.pharmacyId(),
                principal.pharmacyId(),
                principal.verificationStatus(),
                principal.permissions(),
                key);
    }

    public static boolean customer(AccountPrincipal principal) {
        return CustomerAccess.allowed(principal);
    }
}
