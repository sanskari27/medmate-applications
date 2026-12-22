import { describe, expect, it } from "vitest";
import { csvValues, moneyParam, toggleCsv } from "./filterQuery";

describe("filterQuery", () => {
  it("splits, toggles, and keeps money text", () => {
    expect(csvValues(" cash, upi ,")).toEqual(["cash", "upi"]);
    expect(toggleCsv("cash", "upi")).toBe("cash,upi");
    expect(toggleCsv("cash,upi", "cash")).toBe("upi");
    expect(toggleCsv("cash", "cash")).toBeNull();
    expect(moneyParam(" 12.50 ")).toBe("12.50");
    expect(moneyParam("")).toBeNull();
    expect(moneyParam("x")).toBeNull();
  });
});
