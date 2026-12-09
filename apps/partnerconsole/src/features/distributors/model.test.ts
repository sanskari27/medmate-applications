import { describe, expect, it } from "vitest";
import { blankDraft, draftIsValid, draftProblem } from "./model";

describe("distributor draft", () => {
  it("requires a name and a dialable phone, and checks email, GSTIN, and opening balance", () => {
    expect(draftProblem(blankDraft())).toBe("Name is required");
    const named = { ...blankDraft(), name: "Apollo Wholesale" };
    expect(draftProblem(named)).toBe("Phone is required");
    expect(draftIsValid({ ...named, phone: "98860 11111" })).toBe(true);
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
  });
});
