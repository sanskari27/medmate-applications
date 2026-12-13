import { describe, expect, it } from "vitest";
import {
  ORDER_MAX,
  RATE_MAX,
  STAGE_MAX,
  amountField,
  parseWorkRates,
  stageFields,
} from "./workRatesForm";

describe("parseWorkRates", () => {
  it("rejects more stages than the form allows", () => {
    const stages = Array.from({ length: STAGE_MAX + 1 }, (_, index) => ({
      orders: String(index + 1),
      rupees: "1",
    }));
    expect(parseWorkRates({ perOrder: "10", perKm: "2", stages })).toBeNull();
  });

  it("rejects blank, non-numeric, oversized, and duplicate stages", () => {
    expect(amountField(null)).toBe("");
    expect(amountField("")).toBe("");
    expect(amountField("12")).toBe("12");
    expect(amountField("12.00")).toBe("12");
    expect(amountField("12.50")).toBe("12.50");
    expect(amountField("x")).toBe("x");
    expect(stageFields(null)).toEqual([]);
    expect(stageFields([{ orderCount: 2, bonusRupees: "5.00" }])).toEqual([
      { orders: "2", rupees: "5" },
    ]);
    expect(parseWorkRates({ perOrder: " ", perKm: "1", stages: [] })).toEqual({
      perOrderRupees: null,
      perKmRupees: "1",
      dailyBonuses: [],
    });
    expect(parseWorkRates({ perOrder: "nope", perKm: "1", stages: [] })).toBeNull();
    expect(parseWorkRates({ perOrder: "1", perKm: "1.5", stages: [] })).toBeNull();
    expect(parseWorkRates({ perOrder: String(RATE_MAX + 1), perKm: "1", stages: [] })).toBeNull();
    expect(
      parseWorkRates({ perOrder: "1", perKm: "1", stages: [{ orders: "0", rupees: "1" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({
        perOrder: "1",
        perKm: "1",
        stages: [{ orders: String(ORDER_MAX + 1), rupees: "1" }],
      }),
    ).toBeNull();
    expect(
      parseWorkRates({ perOrder: "1", perKm: "1", stages: [{ orders: "x", rupees: "1" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({ perOrder: "1", perKm: "1", stages: [{ orders: "2", rupees: "" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({ perOrder: "1", perKm: "1", stages: [{ orders: "2", rupees: "bad" }] }),
    ).toBeNull();
    expect(
      parseWorkRates({
        perOrder: "1",
        perKm: "1",
        stages: [
          { orders: "4", rupees: "2" },
          { orders: "4", rupees: "3" },
        ],
      }),
    ).toBeNull();
    expect(
      parseWorkRates({
        perOrder: "1",
        perKm: "1",
        stages: [
          { orders: "4", rupees: "2" },
          { orders: "2", rupees: "3" },
        ],
      })?.dailyBonuses.map((stage) => stage.orderCount),
    ).toEqual([2, 4]);
  });
});
