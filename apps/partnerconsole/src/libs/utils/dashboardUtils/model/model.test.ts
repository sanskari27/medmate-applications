import { describe, expect, it } from "vitest";
import {
  dashboardWindow,
  elapsedBuckets,
  greeting,
  gross,
  inr,
  inrShort,
  kolkataDate,
  margin,
  moneyNumber,
  moneyTicks,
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

describe("elapsedBuckets", () => {
  const empty = (label: string, sales = "0.00", purchases = "0.00") => ({
    label,
    cash: "0.00",
    udhaar: "0.00",
    cashBills: 0,
    udhaarBills: 0,
    sales,
    purchases,
  });
  const labels = (rows: { label: string }[]) => rows.map((row) => row.label);

  it("ends a daily range at today", () => {
    const days = ["1", "2", "3", "4"].map((label) => empty(label));
    expect(labels(elapsedBuckets(days, "2026-12-01", "2026-12-04", "2026-12-02"))).toEqual([
      "1",
      "2",
    ]);
    expect(elapsedBuckets(days, "2026-12-01", "2026-12-04", "2027-01-09")).toHaveLength(4);
  });

  it("ends a monthly range at this month", () => {
    const months = ["Nov", "Dec", "Jan", "Feb"].map((label) => empty(label));
    expect(labels(elapsedBuckets(months, "2026-11-01", "2027-02-28", "2026-12-24"))).toEqual([
      "Nov",
      "Dec",
    ]);
  });

  it("keeps a later day that holds money", () => {
    const days = [empty("1"), empty("2"), empty("3", "0.00", "5.00"), empty("4")];
    expect(labels(elapsedBuckets(days, "2026-12-01", "2026-12-04", "2026-12-01"))).toEqual([
      "1",
      "2",
      "3",
    ]);
  });
});

describe("chart axis", () => {
  it("shortens rupees the Indian way", () => {
    expect([950, 12500, 140000, 20000000, -5000, 0].map(inrShort)).toEqual([
      "₹950",
      "₹12.5K",
      "₹1.4L",
      "₹2Cr",
      "-₹5K",
      "₹0",
    ]);
  });

  it("picks round values that cover the range", () => {
    expect(moneyTicks(0, 620000)).toEqual([0, 200000, 400000, 600000, 800000]);
    expect(moneyTicks(-30, 90)).toEqual([-50, 0, 50, 100]);
    expect(moneyTicks(0, 400)).toEqual([0, 100, 200, 300, 400]);
    expect(moneyTicks(0, 3000)).toEqual([0, 1000, 2000, 3000]);
    expect(moneyTicks(0, 0.4)).toEqual([0, 1]);
  });
});
