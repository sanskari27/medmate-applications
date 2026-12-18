import { describe, expect, it } from "vitest";
import { inr } from "./moneyUtils";

describe("inr", () => {
  it("groups Indian rupees with two decimals", () => {
    expect(inr(12)).toBe("₹12.00");
    expect(inr("1000.5")).toBe("₹1,000.50");
    expect(inr(1987606)).toBe("₹19,87,606.00");
    expect(inr("-12.50")).toBe("-₹12.50");
    expect(inr("nope")).toBe("₹0.00");
  });
});
