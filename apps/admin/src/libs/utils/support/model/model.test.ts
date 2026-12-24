import { describe, expect, it } from "vitest";
import { caseParty, caseRows, caseTotal, statusLabel, statusTone } from "./model";

describe("support cases", () => {
  it("reads rows from a page and falls back to the pharmacy name", () => {
    const row = {
      id: "case-1",
      pharmacyName: "Ada Pharmacy",
      openedByName: null,
      status: "open" as const,
    };
    expect(caseParty(row)).toBe("Ada Pharmacy");
    expect(caseRows({ cases: [row as never], total: 1, page: 1, size: 25 })).toHaveLength(1);
    expect(caseTotal(undefined)).toBe(0);
  });

  it("falls back through the opener and reads an array page", () => {
    expect(caseParty({ pharmacyName: "", openedByName: "Ada" })).toBe("Ada");
    expect(caseParty({ pharmacyName: "", openedByName: "" })).toBe("Pharmacy");
    const row = { id: "case-2" };
    expect(caseRows([row as never])).toEqual([row]);
    expect(caseRows(undefined)).toEqual([]);
    expect(caseRows({ cases: undefined as never, total: 0, page: 1, size: 25 })).toEqual([]);
    expect(caseTotal([row as never, row as never])).toBe(2);
    expect(statusLabel("waiting")).toBe("Waiting");
    expect(statusLabel("open")).toBe("Open");
    expect(statusLabel("resolved")).toBe("Resolved");
    expect((["waiting", "open", "resolved"] as const).map(statusTone)).toEqual([
      "warn",
      "info",
      "good",
    ]);
  });
});
