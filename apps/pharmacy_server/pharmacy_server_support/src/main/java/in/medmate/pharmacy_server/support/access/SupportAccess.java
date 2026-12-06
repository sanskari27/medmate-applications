package in.medmate.pharmacy_server.support.access;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.StaffSubtype;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import java.util.Set;
import java.util.UUID;

public final class SupportAccess {

    private SupportAccess() {}

    public static boolean faqs(AccountPrincipal principal) {
        return owner(principal) || admin(principal) || support(principal);
    }

    public static boolean editFaqs(AccountPrincipal principal) {
        return admin(principal) || support(principal);
    }

    public static boolean listCases(AccountPrincipal principal) {
        return faqs(principal) || personal(principal);
    }

    public static boolean createCase(AccountPrincipal principal) {
        return owner(principal) || personal(principal);
    }

    public static boolean readCase(AccountPrincipal principal, UUID pharmacyId, UUID openedBy) {
        if (admin(principal) || support(principal)) {
            return true;
        }
        if (owner(principal) && pharmacyId != null && pharmacyId.equals(principal.pharmacyId())) {
            return true;
        }
        return personal(principal) && pharmacyId == null && openedBy != null && openedBy.equals(principal.id());
    }

    public static boolean reply(AccountPrincipal principal, UUID pharmacyId, UUID openedBy) {
        if (support(principal)) {
            return true;
        }
        if (owner(principal) && pharmacyId != null && pharmacyId.equals(principal.pharmacyId())) {
            return true;
        }
        return personal(principal) && pharmacyId == null && openedBy != null && openedBy.equals(principal.id());
    }

    public static boolean claim(AccountPrincipal principal) {
        return support(principal);
    }

    public static boolean resolve(AccountPrincipal principal, UUID pharmacyId, UUID openedBy) {
        return reply(principal, pharmacyId, openedBy);
    }

    public static boolean connect(AccountPrincipal principal) {
        return listCases(principal);
    }

    private static boolean personal(AccountPrincipal principal) {
        return active(principal)
                && (principal.accountType() == AccountType.CUSTOMER || principal.accountType() == AccountType.RIDER);
    }

    private static boolean owner(AccountPrincipal principal) {
        return active(principal)
                && principal.accountType() == AccountType.PHARMACY
                && principal.pharmacyRole() == PharmacyRole.OWNER
                && principal.verificationStatus() == VerificationStatus.APPROVED
                && principal.pharmacyId() != null;
    }

    private static boolean admin(AccountPrincipal principal) {
        return active(principal) && principal.accountType() == AccountType.ADMIN;
    }

    private static boolean support(AccountPrincipal principal) {
        if (!active(principal) || principal.accountType() != AccountType.STAFF) {
            return false;
        }
        Set<StaffSubtype> subtypes = principal.subtypes();
        return subtypes != null && subtypes.contains(StaffSubtype.SUPPORT);
    }

    private static boolean active(AccountPrincipal principal) {
        return principal != null && !principal.disabled();
    }
}
