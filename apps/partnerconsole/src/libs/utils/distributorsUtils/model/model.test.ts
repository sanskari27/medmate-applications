import { describe, expect, it } from "vitest";
import { blankDraft, draftIsValid, draftProblem, isValidPhone, otherState, payload } from "./model";

describe("distributor draft", () => {
  it("requires a name and a dialable phone, and checks email, GSTIN, and opening balance", () => {
    expect(draftProblem(blankDraft())).toBe("Enter the distributor's name.");
    const named = { ...blankDraft(), name: "Apollo Wholesale" };
    expect(draftProblem(named)).toBe("Enter the distributor's phone number.");
    expect(draftIsValid({ ...named, phone: "98860 11111" })).toBe(true);
    expect(draftProblem({ ...named, phone: "12345" })).toBe(
      "Enter a valid phone number, including the country code if you use one.",
    );
    expect(draftProblem({ ...named, phone: "0000000000" })).toBe(
      "Enter a valid phone number, including the country code if you use one.",
    );
    expect(draftIsValid({ ...named, phone: "+919886011111" })).toBe(true);
    expect(draftIsValid({ ...named, phone: "919886011111" })).toBe(true);
    expect(draftIsValid({ ...named, phone: "9198860111" })).toBe(true);
    expect(draftIsValid({ ...named, phone: "09886011111" })).toBe(true);
    expect(isValidPhone("")).toBe(false);
    expect(payload({ ...named, phone: "+91 98860 11111" }).phone).toBe("9886011111");
    expect(payload({ ...named, phone: "919886011111" }).phone).toBe("9886011111");
    expect(payload({ ...named, phone: "x".repeat(21) }).phone).toBe("x".repeat(21));
    expect(draftProblem({ ...named, phone: "+91 80 4123 7788", email: "order@bpharma.in" })).toBe(
      null,
    );
    expect(draftProblem({ ...named, phone: "9886011111", email: "not-an-email" })).toBe(
      "Enter a valid email address, or leave it blank.",
    );
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "29ABC" })).toBe(
      "Enter a 15-character GSTIN, or leave it blank.",
    );
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "00ABCDE1234F1Z5" })).toBe(
      "Enter a 15-character GSTIN, or leave it blank.",
    );
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "99ABCDE1234F1Z5" })).toBe(
      "Enter a 15-character GSTIN, or leave it blank.",
    );
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "29ABCDE1234F1Z5" })).toBe(null);
    expect(draftProblem({ ...named, phone: "9886011111", gstin: "97ABCDE1234F1Z5" })).toBe(null);
    expect(draftProblem({ ...named, phone: "9886011111", drugLicenceNumber: "AB" })).toBe(
      "Enter a drug licence of at least 5 characters, or leave it blank.",
    );
    expect(draftProblem({ ...named, phone: "9886011111", drugLicenceNumber: "ABCDE" })).toBe(null);
    expect(draftProblem({ ...named, phone: "9886011111", openingBalance: "-1" })).toBe(
      "Enter outstanding rupees as a whole number of 0 or more.",
    );
  });

  it("sees another state only when both GSTINs are known", () => {
    expect(otherState("27ABCDE1234F1Z9", "29ABCDE1234F1Z5")).toBe(true);
    expect(otherState("29ABCDE1234F1Z9", "29ABCDE1234F1Z5")).toBe(false);
    expect(otherState(null, "29ABCDE1234F1Z5")).toBe(false);
    expect(otherState("27ABCDE1234F1Z9", undefined)).toBe(false);
  });
});
