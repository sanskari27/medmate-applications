import { describe, expect, it } from "vitest";
import { canCreateHospitals, canOpenHospitals, canUpdateHospitals } from "./model";

describe("hospital access", () => {
  it("lets the owner through and otherwise checks the key", () => {
    expect(canOpenHospitals("owner", undefined)).toBe(true);
    expect(canOpenHospitals("staff", undefined)).toBe(false);
    expect(canOpenHospitals("staff", ["hospitals:read"])).toBe(true);
    expect(canOpenHospitals(null, [])).toBe(false);
    expect(canUpdateHospitals("owner", undefined)).toBe(true);
    expect(canUpdateHospitals("staff", ["hospitals:update"])).toBe(true);
    expect(canUpdateHospitals("staff", [])).toBe(false);
    expect(canCreateHospitals("owner", undefined)).toBe(true);
    expect(canCreateHospitals("staff", ["hospitals:create"])).toBe(true);
    expect(canCreateHospitals("staff", [])).toBe(false);
  });
});
