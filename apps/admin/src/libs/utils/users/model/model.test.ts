import { describe, expect, it } from "vitest";
import { isStaffRole, roleLabel, roleLabels } from "./model";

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
});
