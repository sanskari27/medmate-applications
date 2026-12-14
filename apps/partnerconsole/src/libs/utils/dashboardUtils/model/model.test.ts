import { describe, expect, it } from "vitest";
import { greeting, gross, inr, kolkataDate, margin, moneyNumber, payLabel, percent } from "./model";

describe("dashboard model", () => {
  it("formats money, payment labels, and the Kolkata greeting", () => {
    expect(moneyNumber("12.5")).toBe(12.5);
    expect(moneyNumber("nope")).toBe(0);
    expect(inr(12)).toBe("₹12.00");
    expect(inr("-12.50")).toBe("-₹12.50");
    expect(inr("12.50")).toBe("₹12.50");
    expect(payLabel("cash")).toBe("Cash");
    expect(payLabel("credit")).toBe("Credit");
    expect(payLabel("upi")).toBe("upi");
    expect(payLabel("udhaar")).toBe("Udhaar");
    expect(greeting(new Date("2026-01-15T03:30:00Z"), "Ada")).toBe("Good morning, Ada");
    expect(greeting(new Date("2026-01-15T08:30:00Z"), "Ada")).toBe("Good afternoon, Ada");
    expect(greeting(new Date("2026-01-15T14:30:00Z"), "  ")).toBe("Good evening, there");
    expect(kolkataDate(new Date("2026-01-15T08:30:00Z"))).toContain("January");
    expect(
      gross({
        taxable: "0",
        cgst: "0",
        sgst: "0",
        tax: "0",
        inclusive: "60.00",
        cogs: "20.00",
        qty: 1,
      }),
    ).toBe(40);
    expect(
      margin({
        taxable: "0",
        cgst: "0",
        sgst: "0",
        tax: "0",
        inclusive: "0.00",
        cogs: "20.00",
        qty: 0,
      }),
    ).toBe(0);
    expect(
      margin({
        taxable: "0",
        cgst: "0",
        sgst: "0",
        tax: "0",
        inclusive: "60.00",
        cogs: "20.00",
        qty: 1,
      }),
    ).toBeCloseTo(66.666, 2);
    expect(percent(12.5)).toBe("12.50%");
    expect(percent("83.61")).toBe("83.61%");
  });
});
