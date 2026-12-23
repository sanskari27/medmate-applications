package in.medmate.pharmacy.domain.identity;

import java.util.List;

public final class PermissionCatalog {

  public static final List<String> KEYS =
      List.of(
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
          "inventory:adjust",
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
          "online-orders:read",
          "online-orders:decide",
          "sales:read",
          "sales:return",
          "patients:read",
          "patients:update",
          "hospitals:read",
          "hospitals:create",
          "hospitals:update",
          "expenses:read",
          "expenses:create",
          "reports:read",
          "reports:export");

  PermissionCatalog() {}

  public static boolean valid(String key) {
    return key != null && KEYS.contains(key);
  }
}
