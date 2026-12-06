import { describe, expect, it } from "vitest";
import { amountField, parseWorkRates, stageFields } from "./workRatesForm";

describe("parseWorkRates", () => {
  it("turns blank pay fields into unset amounts and keeps bonus stages", () => {
    expect(amountField(null)).toBe("");
    expect(amountField(undefined)).toBe("");
    expect(amountField(25)).toBe("25");
    expect(stageFields([{ orderCount: 5, bonusRupees: 50 }])).toEqual([
      { orders: "5", rupees: "50" },
    ]);
    expect(
      parseWorkRates({
        perOrder: " 25 ",
        perKm: "",
        stages: [
          { orders: "10", rupees: "150" },
          { orders: " 5 ", rupees: "50" },
        ],
      }),
    ).toEqual({
      perOrderRupees: 25,
      perKmRupees: null,
      dailyBonuses: [
        { orderCount: 5, bonusRupees: 50 },
        { orderCount: 10, bonusRupees: 150 },
      ],
    });
    expect(parseWorkRates({ perOrder: "0", perKm: "100000", stages: [] })).toEqual({
      perOrderRupees: 0,
      perKmRupees: 100000,
      dailyBonuses: [],
    });
  });

  it("refuses letters, decimals, duplicate counts, and amounts above the limit", () => {
    expect(parseWorkRates({ perOrder: "25.5", perKm: "6", stages: [] })).toBeNull();
    expect(parseWorkRates({ perOrder: "25", perKm: "six", stages: [] })).toBeNull();
    expect(
      parseWorkRates({ perOrder: "25", perKm: "6", stages: [{ orders: "5", rupees: "100001" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({ perOrder: "25", perKm: "6", stages: [{ orders: "0", rupees: "50" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({
        perOrder: "25",
        perKm: "6",
        stages: [
          { orders: "5", rupees: "50" },
          { orders: "5", rupees: "80" },
        ],
      }),
    ).toBeNull();
  });
});
