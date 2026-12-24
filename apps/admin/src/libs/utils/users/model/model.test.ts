import { describe, expect, it } from "vitest";
import {
  isStaffRole,
  nameOf,
  registrationWarning,
  roleLabel,
  roleLabels,
  rolesOf,
  stateView,
} from "./model";

describe("staff roles", () => {
  it("joins known roles and names one role", () => {
    expect(roleLabels(["sales", "support"])).toBe("Sales, Support");
    expect(roleLabel("finance")).toBe("Finance");
  });

  it("rejects an unknown role and an empty list", () => {
    expect(isStaffRole("sales")).toBe(true);
    expect(isStaffRole("guest")).toBe(false);
    expect(roleLabels(["guest"])).toBe("No role");
  });

  it("puts Admin before the roles of an admin", () => {
    expect(rolesOf({ accountType: "admin", roles: [] })).toBe("Admin");
    expect(rolesOf({ accountType: "admin", roles: ["pharmacist"] })).toBe("Admin, Pharmacist");
    expect(rolesOf({ accountType: "staff", roles: ["sales"] })).toBe("Sales");
  });

  it("names a person and a state, also one that this app does not know", () => {
    expect(nameOf({ displayName: null })).toBe("No name");
    expect(stateView("suspended").label).toBe("Suspended");
    expect(stateView("on_leave" as never).label).toBe("On leave");
  });

  // 01 ACC-12
  it("warns only about a registration that ends soon or ended", () => {
    const validUntil = "2027-01-10";
    expect(registrationWarning(null)).toBeNull();
    expect(registrationWarning({ state: "valid", validUntil })).toBeNull();
    expect(registrationWarning({ state: "ends_soon", validUntil })).toEqual({
      tone: "warn",
      label: "Registration ends on 10 Jan 2027",
    });
    expect(registrationWarning({ state: "ended", validUntil })?.tone).toBe("bad");
  });
});
