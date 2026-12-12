package in.medmate.clinic_server.identity;

public final class UserRules {

    private UserRules() {}

    public static boolean isMaster(AccountType type, UserRole role) {
        return type == AccountType.USER && role == UserRole.MASTER;
    }

    public static UserRole staffRole(String raw) {
        UserRole role = UserRole.parse(raw);
        if (role == null || role == UserRole.MASTER) {
            return null;
        }
        return role;
    }
}
