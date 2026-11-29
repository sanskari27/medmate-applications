package in.medmate.pharmacy_server.identity.access;

import java.util.List;

public final class PharmacyPermissions {

    public static final List<String> KEYS = List.of(
            "users:read",
            "users:create",
            "users:update",
            "users:delete",
            "support:read",
            "support:write",
            "employees:read",
            "employees:create",
            "employees:update",
            "employees:delete",
            "invoice-settings:read",
            "invoice-settings:update",
            "distributors:read",
            "distributors:create",
            "distributors:update",
            "distributors:delete",
            "distributors:pay",
            "purchases:read",
            "purchases:create",
            "purchases:return",
            "inventory:read",
            "inventory:update",
            "inventory:export",
            "racks:read",
            "racks:create",
            "racks:update",
            "racks:export",
            "offers:read",
            "offers:create",
            "offers:update",
            "offers:delete",
            "billing:read",
            "billing:create",
            "order-prescriptions:read",
            "order-prescriptions:review",
            "online-orders:read",
            "online-orders:decide",
            "sales:read",
            "sales:return",
            "patients:read",
            "patients:update",
            "expenses:read",
            "expenses:create",
            "reports:read",
            "reports:export",
            "doctors:read",
            "doctors:create",
            "doctors:update",
            "departments:read",
            "departments:create",
            "departments:update",
            "wards:read",
            "wards:create",
            "wards:update",
            "wards:admit",
            "wards:transfer",
            "wards:discharge");

    private PharmacyPermissions() {}

    public static boolean valid(String key) {
        return key != null && KEYS.contains(key);
    }
}
