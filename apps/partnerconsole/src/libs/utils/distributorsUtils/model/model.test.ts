import { describe, expect, it } from "vitest";
import { blankDraft, draftIsValid, draftProblem } from "./model";

describe("distributor draft", () => {
  it("requires a name and a dialable phone, and checks email, GSTIN, and opening balance", () => {
    expect(draftProblem(blankDraft())).toBe("Name is required");
    const named = { ...blankDraft(), name: "Apollo Wholesale" };
    expect(draftProblem(named)).toBe("Phone is required");
    expect(draftIsValid({ ...named, phone: "98860 11111" })).toBe(true);
    expect(draftIsValid({ ...named, phone: "09886011111" })).toBe(true);
    expect(draftIsValid({ ...named, phone: "919886011111" })).toBe(true);
    expect(draftProblem({ ...named, phone: "12345" })).toBe("Phone is invalid");
    expect(draftProblem({ ...named, phone: "+91 80 4123 7788", email: "order@bpharma.in" })).toBe(
      null,
    );
    expect(draftProblem({ ...named, phone: "9886011111", email: "not-an-email" })).toBe(
      "Email is invalid",
    );
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "29ABC" })).toBe(
      "GSTIN is invalid",
    );
    expect(draftProblem({ ...named, phone: "9886011111", openingBalance: "-1" })).toBe(
      "Outstanding must be zero or more",
    );
    expect(draftProblem({ ...named, phone: "0000000000" })).toBe("Phone is invalid");
    expect(draftProblem({ ...named, phone: "1234567890" })).toBe("Phone is invalid");
    expect(draftProblem({ ...named, phone: "98860111111" })).toBeNull();
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "99ABCDE1234F1Z5" })).toBe(
      "GSTIN is invalid",
    );
    expect(draftProblem({ ...named, phone: "9886011111", drugLicenceNumber: "1" })).toBe(
      "Drug licence is too short",
    );
    expect(draftProblem({ ...named, phone: "9886011111", openingBalance: "1.555" })).toBe(
      "Outstanding must be a whole number",
    );
    expect(draftProblem({ ...named, phone: "9886011111", openingBalance: "99999999999" })).toBe(
      "Outstanding is too large",
    );
    expect(draftProblem({ ...named, phone: "9886011111", openingBalance: "  " })).toBeNull();
  });
});
