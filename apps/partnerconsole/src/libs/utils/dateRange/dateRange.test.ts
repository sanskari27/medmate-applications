import { describe, expect, it } from "vitest";
import { dateRange, matchPreset, resolveDateFilter, spanHint } from "./dateRange";

describe("dateRange", () => {
  it("defaults unresolved filters to this month", () => {
    expect(resolveDateFilter("", "", "", "2026-12-20")).toEqual({
      preset: "this-month",
      from: "2026-12-01",
      to: "2026-12-31",
      label: "This Month",
    });
  });

  it("matches a stored range back to its preset", () => {
    expect(matchPreset("2026-12-20", "2026-12-20", "2026-12-20")).toBe("today");
    expect(matchPreset("2026-12-01", "2026-12-19", "2026-12-20")).toBe("custom");
    expect(dateRange("this-week", "2026-11-13")).toEqual({
      from: "2026-11-09",
      to: "2026-11-15",
      label: "This Week",
    });
    expect(spanHint("2026-12-01", "2026-12-31")).toContain("Dec");
    expect(dateRange("today", "2026").from).toBeTruthy();
    expect(dateRange("today", "2026-01").from).toBeTruthy();
    expect(spanHint("2026", "2026-01")).toContain("2026");
  });

  it("keeps a custom span and a named preset from the URL", () => {
    expect(resolveDateFilter("custom", "2026-01-01", "2026-01-31", "2026-12-20").from).toBe(
      "2026-01-01",
    );
    expect(resolveDateFilter("today", "", "", "2026-12-20").preset).toBe("today");
    expect(resolveDateFilter("", "2026-12-20", "2026-12-20", "2026-12-20").preset).toBe("today");
    expect(resolveDateFilter("", "2026-01-01", "", "2026-12-20").preset).toBe("custom");
    expect(resolveDateFilter("nope", "", "", "2026-12-20").preset).toBe("this-month");
  });
});
