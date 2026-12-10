package in.medmate.clinic_server.identity;

public final class ClinicAccess {

    private ClinicAccess() {}

    public static boolean pinLogin(
            AccountType type, ClinicRole role, VerificationStatus status, boolean pinSet, boolean disabled) {
        return type == AccountType.CLINIC
                && !disabled
                && status == VerificationStatus.APPROVED
                && pinSet
                && (role == ClinicRole.OWNER || role == ClinicRole.STAFF);
    }

    public static boolean canSetPin(AccountType type, ClinicRole role, VerificationStatus status, boolean disabled) {
        return type == AccountType.CLINIC
                && role == ClinicRole.OWNER
                && status == VerificationStatus.APPROVED
                && !disabled;
    }

    public static boolean pinResetAllowed(
            AccountType type, ClinicRole role, VerificationStatus status, boolean pinSet, boolean disabled) {
        return canSetPin(type, role, status, disabled) && pinSet;
    }
}
