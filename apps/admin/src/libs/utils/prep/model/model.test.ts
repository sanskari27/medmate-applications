import { describe, expect, it } from "vitest";
import { fileName, hitsOf } from "./model";

describe("prep helpers", () => {
  it("slugs a file name and flattens an empty search", () => {
    expect(fileName("Morning List")).toBe("morning-list.csv");
    expect(hitsOf(null)).toEqual([]);
  });

  it("falls back when the name has no letters and flattens both catalogs", () => {
    expect(fileName("!!!")).toBe("inventory.csv");
    expect(hitsOf(undefined)).toEqual([]);
    expect(
      hitsOf({
        drug: [{ productId: "d1", productName: "Drug", marketerName: null, mrp: "1.00" }],
        fmcg: [{ productId: "f1", productName: "Soap", marketerName: "Ada", mrp: null }],
      }),
    ).toEqual([
      { kind: "drug", productId: "d1", productName: "Drug", marketerName: null, mrp: "1.00" },
      { kind: "fmcg", productId: "f1", productName: "Soap", marketerName: "Ada", mrp: null },
    ]);
  });
});
