import { describe, expect, it } from "vitest";
import type { RoleGuide } from "@/libs/types/roleGuide";
import { guideRows, rolesWith } from "./model";

const guide: RoleGuide = {
  roles: [
    { key: "finance", label: "Finance" },
    { key: "compliance", label: "Compliance" },
    { key: "admin", label: "Admin" },
  ],
  rights: [
    { key: "payouts:read", area: "Payouts", roles: ["finance", "compliance", "admin"] },
    { key: "payouts:act", area: "Payouts", roles: ["finance", "admin"] },
    { key: "pharmacy-lock:prepare", area: "Pharmacy locks", roles: ["compliance"] },
  ],
};

describe("role guide model", () => {
  it("joins the rights of one area in one row", () => {
    expect(guideRows(guide)).toEqual([
      { area: "Payouts", cells: ["Read, Act", "Read", "Read, Act"] },
      { area: "Pharmacy locks", cells: ["", "Prepare", ""] },
    ]);
  });

  it("names the roles that hold a right", () => {
    expect(rolesWith(guide, "payouts:read")).toBe("Finance, Compliance or Admin");
    expect(rolesWith(guide, "pharmacy-lock:prepare")).toBe("Compliance");
    expect(rolesWith(guide, "staff:act")).toBe("");
  });
});
