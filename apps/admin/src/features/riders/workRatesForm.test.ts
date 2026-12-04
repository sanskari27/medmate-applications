import { describe, expect, it } from "vitest";
import { amountField, parseWorkRates } from "./workRatesForm";

describe("parseWorkRates", () => {
  it("turns blank fields into unset amounts and keeps whole rupees", () => {
    expect(amountField(null)).toBe("");
    expect(amountField(undefined)).toBe("");
    expect(amountField(25)).toBe("25");
    expect(parseWorkRates({ perOrder: " 25 ", perKm: "", dailyBonus: "300" })).toEqual({
      perOrderRupees: 25,
      perKmRupees: null,
      dailyBonusRupees: 300,
    });
    expect(parseWorkRates({ perOrder: "0", perKm: "100000", dailyBonus: "6" })).toEqual({
      perOrderRupees: 0,
      perKmRupees: 100000,
      dailyBonusRupees: 6,
    });
  });

  it("refuses letters, decimals, and amounts above 100000", () => {
    expect(parseWorkRates({ perOrder: "25.5", perKm: "6", dailyBonus: "300" })).toBeNull();
    expect(parseWorkRates({ perOrder: "25", perKm: "six", dailyBonus: "300" })).toBeNull();
    expect(parseWorkRates({ perOrder: "25", perKm: "6", dailyBonus: "100001" })).toBeNull();
  });
});
