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
    expect(
      hospitalDraftProblem({ name: "", phone: "9886012345", contactName: "", gstin: "" }),
    ).toBe("Enter the hospital's name.");
    expect(
      hospitalDraftProblem({ name: "City Clinic", phone: "98860", contactName: "", gstin: "" }),
    ).toBe("Enter a 10-digit Indian mobile number starting with 6–9.");
    expect(
      hospitalDraftProblem({
        name: "City Clinic",
        phone: "9886012345",
        contactName: "",
        gstin: "",
      }),
    ).toBeNull();
  });

  it("allows a blank GSTIN and refuses a wrong one", () => {
    const draft = { name: "City Clinic", phone: "9886012345", contactName: "" };
    expect(hospitalDraftProblem({ ...draft, gstin: "29ABCDE1234F1Z" })).toBe(
      "Enter a 15-character GSTIN, or leave it blank.",
    );
    expect(hospitalDraftProblem({ ...draft, gstin: " 29abcde1234f1z5 " })).toBeNull();
  });
});
