import { describe, expect, it } from "vitest";
import { blankDraft, draftIsValid, percentProblem } from "./model";

describe("offer percent cap", () => {
  it("refuses a percent above 100 and keeps a flat amount", () => {
    const over = { ...blankDraft(), title: "Sale", code: "SALE", value: "100.01" };
    expect(percentProblem(over)).toBe("Percent off cannot be more than 100. Enter 100 or less.");
    expect(draftIsValid(over)).toBe(false);
    expect(draftIsValid({ ...over, value: "100" })).toBe(true);
    expect(draftIsValid({ ...over, type: "flat", value: "250" })).toBe(true);
  });
});
