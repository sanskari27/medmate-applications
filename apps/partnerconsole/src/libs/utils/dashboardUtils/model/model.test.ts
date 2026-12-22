import { describe, expect, it } from "vitest";
import {
  dashboardWindow,
  greeting,
  gross,
  inr,
  kolkataDate,
  margin,
  moneyNumber,
  payLabel,
  percent,
  shiftDay,
} from "./model";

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
        taxable: "50.00",
        cgst: "0",
        sgst: "0",
        tax: "0",
        inclusive: "60.00",
        cogs: "20.00",
        qty: 1,
      }),
    ).toBe(30);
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
        taxable: "50.00",
        cgst: "0",
        sgst: "0",
        tax: "0",
        inclusive: "60.00",
        cogs: "20.00",
        qty: 1,
      }),
    ).toBe(60);
    expect(percent(12.5)).toBe("12.50%");
    expect(percent("83.61")).toBe("83.61%");
    expect(shiftDay("2026-12-13", -6)).toBe("2026-12-07");
    expect(dashboardWindow("today", "2026-12-13")).toEqual({
      from: "2026-12-13",
      to: "2026-12-13",
    });
    expect(dashboardWindow("month", "2026-12-13")).toEqual({
      from: "2026-12-01",
      to: "2026-12-31",
    });
    expect(dashboardWindow("7d", "2026-12-13")).toEqual({ from: "2026-12-07", to: "2026-12-13" });
    expect(dashboardWindow("30d", "2026-12-13")).toEqual({ from: "2026-11-14", to: "2026-12-13" });
    expect(dashboardWindow("12m", "2026-12-13")).toEqual({ from: "2026-01-01", to: "2026-12-31" });
    expect(dashboardWindow("12m", "2026-07-15")).toEqual({ from: "2025-08-01", to: "2026-07-31" });
    expect(dashboardWindow("custom", "2026-12-13")).toEqual({
      from: "2026-12-07",
      to: "2026-12-13",
    });
  });
});
