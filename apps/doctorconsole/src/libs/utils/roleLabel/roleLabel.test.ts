import { describe, expect, it } from "vitest";
import { roleLabel } from "./roleLabel";

function account(role: "master" | "admin" | "reception" | "nurse" | "lab" | "accounts" | null) {
  return {
    accountType: "user" as const,
    role,
  };
}

describe("roleLabel", () => {
  it("names the clinic account", () => {
    expect(roleLabel(account("master"))).toBe("Master");
    expect(roleLabel(account("reception"))).toBe("Reception");
    expect(roleLabel(account("nurse"))).toBe("Nurse");
    expect(roleLabel(account("lab"))).toBe("Lab");
    expect(roleLabel(account("accounts"))).toBe("Accounts");
    expect(roleLabel(account("admin"))).toBe("Admin");
    expect(roleLabel({ accountType: "admin", role: null })).toBe("Platform admin");
    expect(roleLabel(null)).toBe("Clinic");
    expect(roleLabel(undefined)).toBe("Clinic");
    expect(roleLabel(account(null))).toBe("Clinic");
  });
});
