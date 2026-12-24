import { describe, expect, it } from "vitest";
import type { Account, AccountType } from "@/libs/types";
import { accountRoleLabel, can, canUseAdminPortal } from "./portalAccount";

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
  });

  it("follows the rights that the server sent", () => {
    expect(can({ rights: ["orders:read"] }, "orders:read")).toBe(true);
    expect(can({ rights: ["orders:read"] }, "orders:act")).toBe(false);
    // A session from before the server sent rights has none, whatever its role is.
    expect(can(account("admin"), "orders:read")).toBe(false);
    expect(can(null, "orders:read")).toBe(false);
  });
});
