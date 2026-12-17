import { describe, expect, it } from "vitest";
import {
  canCreateHospitals,
  canOpenHospitals,
  canUpdateHospitals,
  hospitalDraftProblem,
} from "./model";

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

describe("hospitalDraftProblem", () => {
  it("requires a name and a 10-digit phone", () => {
    expect(hospitalDraftProblem({ name: "", phone: "9886012345", contactName: "" })).toBe(
      "Name is required",
    );
    expect(hospitalDraftProblem({ name: "City Clinic", phone: "98860", contactName: "" })).toBe(
      "Enter a 10-digit phone",
    );
    expect(
      hospitalDraftProblem({ name: "City Clinic", phone: "9886012345", contactName: "" }),
    ).toBeNull();
    expect(
      hospitalDraftProblem({ name: "City Clinic", phone: "+91 98860 12345", contactName: "" }),
    ).toBeNull();
  });
});
