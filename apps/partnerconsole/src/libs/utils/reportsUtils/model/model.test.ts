import { describe, expect, it } from "vitest";
import { canExportReports, canOpenReports, normalizeReport, reportRange, takenOff } from "./model";

describe("normalizeReport", () => {
  const columns = [
    { key: "slab", label: "Slab", money: false, num: false },
    { key: "bills", label: "Bills", money: false, num: true },
    { key: "amount", label: "Amount", money: true, num: false },
  ];

  it("keeps array rows and turns keyed rows into column order", () => {
    const arrays = normalizeReport({
      columns,
      rows: [["5%", 2, "10.00"]],
      totals: ["", 2, "10.00"],
    });
    expect(arrays.rows).toEqual([["5%", 2, "10.00"]]);
    expect(arrays.totals).toEqual(["", 2, "10.00"]);

    const keyed = normalizeReport({
      columns,
      rows: [{ slab: "12%", bills: 4, amount: null }],
      totals: { slab: "TOTAL", bills: 4, amount: "40.00" },
    });
    expect(keyed.rows).toEqual([["12%", 4, ""]]);
    expect(keyed.totals).toEqual(["TOTAL", 4, "40.00"]);
  });

  it("leaves a missing or null total out of the result", () => {
    expect(normalizeReport({ columns, rows: [] })).toEqual({ columns, rows: [] });
    expect(normalizeReport({ columns, rows: [], totals: null })).toEqual({
      columns,
      rows: [],
      totals: null,
    });
  });
});

describe("report access", () => {
  it("lets the owner and a reader open the page", () => {
    expect(canOpenReports("owner", [])).toBe(true);
    expect(canOpenReports("staff", ["reports:read"])).toBe(true);
    expect(canOpenReports("staff", ["reports:export"])).toBe(false);
    expect(canOpenReports("staff", [])).toBe(false);
  });

  it("lets the owner and an exporter download", () => {
    expect(canExportReports("owner", [])).toBe(true);
    expect(canExportReports("staff", ["reports:export"])).toBe(true);
    expect(canExportReports("staff", ["reports:read"])).toBe(false);
  });

  it("uses the current month, the fiscal year, and custom dates", () => {
    expect(reportRange("month", "2026-11-13")).toEqual({ from: "2026-11-01", to: "2026-11-30" });
    expect(reportRange("fy", "2026-11-13")).toEqual({ from: "2026-04-01", to: "2027-03-31" });
    expect(reportRange("fy", "2026-02-01")).toEqual({ from: "2025-04-01", to: "2026-03-31" });
    expect(reportRange("prev-year", "2026-11-13")).toEqual({
      from: "2025-01-01",
      to: "2025-12-31",
    });
    expect(reportRange("prev-fy", "2026-11-13")).toEqual({ from: "2025-04-01", to: "2026-03-31" });
    expect(reportRange("prev-fy", "2026-02-01")).toEqual({ from: "2024-04-01", to: "2025-03-31" });
    expect(reportRange("custom", "2026-11-13", "2026-01-01", "2026-01-31")).toEqual({
      from: "2026-01-01",
      to: "2026-01-31",
    });
    expect(reportRange("custom", "2026-11-13")).toBeNull();
  });

  it("writes an amount that is taken off with the sign that it has in the sum", () => {
    expect(["45.00", "0.00", "-2.00"].map(takenOff)).toEqual(["-45.00", "0.00", "2.00"]);
  });
});
