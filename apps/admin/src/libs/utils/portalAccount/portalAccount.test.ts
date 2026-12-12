import { describe, expect, it } from "vitest";
import type { Account, AccountType } from "@/libs/types";
import {
  accountRoleLabel,
  canHandleSupportCases,
  canManageCatalog,
  canManageCoupons,
  canManageUsers,
  canPrepareInventory,
  canReview,
  canReviewPrescriptions,
  canSupport,
  canUseAdminPortal,
  canViewOrders,
} from "./portalAccount";

function account(type: AccountType, subtypes: string[] = []): Account {
  return {
    id: "account-id",
    accountType: type,
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes,
    permissions: [],
    pinSetupRequired: false,
  };
}

describe("accountRoleLabel", () => {
  it("names an admin and joins staff roles in a fixed order", () => {
    expect(accountRoleLabel(account("admin"))).toBe("Platform admin");
    expect(accountRoleLabel(account("staff", ["finance"]))).toBe("Finance");
    expect(accountRoleLabel(account("staff", ["finance", "compliance"]))).toBe(
      "Compliance, Finance",
    );
    expect(accountRoleLabel(account("staff", ["support", "sales"]))).toBe("Sales, Support");
    expect(accountRoleLabel(account("staff", []))).toBe("Staff");
  });
});

describe("portal access", () => {
  it("keeps admin and every staff subtype", () => {
    expect(canUseAdminPortal(account("admin"))).toBe(true);
    expect(canUseAdminPortal(account("staff", ["compliance"]))).toBe(true);
    expect(canUseAdminPortal(account("staff", ["finance"]))).toBe(true);
    expect(canUseAdminPortal(account("staff", ["sales"]))).toBe(true);
    expect(canUseAdminPortal(account("staff", ["support"]))).toBe(true);
    expect(canUseAdminPortal(account("staff", ["pharmacist"]))).toBe(true);
    expect(canUseAdminPortal(account("staff", []))).toBe(false);
    expect(canUseAdminPortal(account("pharmacy"))).toBe(false);
    expect(canReview(account("admin"))).toBe(true);
    expect(canReview(account("staff", ["compliance"]))).toBe(true);
    expect(canReview(account("staff", ["finance", "compliance"]))).toBe(true);
    expect(canReview(account("staff", ["finance"]))).toBe(false);
    expect(canSupport(account("admin"))).toBe(true);
    expect(canSupport(account("staff", ["support"]))).toBe(true);
    expect(canSupport(account("staff", ["finance", "support"]))).toBe(true);
    expect(canSupport(account("staff", ["finance"]))).toBe(false);
    expect(canHandleSupportCases(account("admin"))).toBe(false);
    expect(canHandleSupportCases(account("staff", ["support"]))).toBe(true);
    expect(canManageCatalog(account("admin"))).toBe(true);
    expect(canManageCatalog(account("staff", ["sales"]))).toBe(true);
    expect(canManageCatalog(account("staff", ["support", "sales"]))).toBe(true);
    expect(canManageCatalog(account("staff", ["support"]))).toBe(false);
    expect(canManageCatalog(account("staff", ["finance"]))).toBe(false);
    expect(canManageCoupons(account("admin"))).toBe(true);
    expect(canManageCoupons(account("staff", ["sales"]))).toBe(true);
    expect(canManageCoupons(account("staff", ["support", "sales"]))).toBe(true);
    expect(canManageCoupons(account("staff", ["support"]))).toBe(false);
    expect(canManageCoupons(account("staff", ["finance"]))).toBe(false);
    expect(canPrepareInventory(account("admin"))).toBe(true);
    expect(canPrepareInventory(account("staff", ["sales"]))).toBe(true);
    expect(canPrepareInventory(account("staff", ["support", "sales"]))).toBe(true);
    expect(canPrepareInventory(account("staff", ["support"]))).toBe(false);
    expect(canPrepareInventory(account("staff", ["finance"]))).toBe(false);
    expect(canManageUsers(account("admin"))).toBe(true);
    expect(canManageUsers(account("staff", ["compliance"]))).toBe(false);
    expect(canManageUsers(account("staff", ["finance", "sales", "support"]))).toBe(false);
    expect(canManageUsers(account("pharmacy"))).toBe(false);
    expect(canReviewPrescriptions(account("admin"))).toBe(true);
    expect(canReviewPrescriptions(account("staff", ["pharmacist"]))).toBe(true);
    expect(canReviewPrescriptions(account("staff", ["finance", "pharmacist"]))).toBe(true);
    expect(canReviewPrescriptions(account("staff", ["compliance"]))).toBe(false);
    expect(canReviewPrescriptions(account("pharmacy"))).toBe(false);
    expect(canViewOrders(account("admin"))).toBe(true);
    expect(canViewOrders(account("staff", ["pharmacist"]))).toBe(true);
    expect(canViewOrders(account("staff", ["support"]))).toBe(true);
    expect(canViewOrders(account("staff", ["compliance"]))).toBe(false);
    expect(canViewOrders(account("staff", ["finance"]))).toBe(false);
    expect(canViewOrders(account("pharmacy"))).toBe(false);
  });
});
