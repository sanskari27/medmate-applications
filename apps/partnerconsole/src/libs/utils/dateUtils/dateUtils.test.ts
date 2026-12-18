import { describe, expect, it } from "vitest";
import { displayDate, displayDateTime, kolkataDay } from "./dateUtils";

describe("displayDate", () => {
  it("formats a Kolkata calendar day", () => {
    expect(displayDate("2026-01-15T00:00:00+05:30")).toBe("15 Jan 2026");
    expect(displayDate("not-a-date")).toBe("—");
    expect(displayDateTime("not-a-date")).toBe("—");
    expect(displayDateTime("2026-01-15T00:00:00+05:30")).toContain("15 Jan 2026");
  });

  it("uses the Kolkata calendar day", () => {
    expect(kolkataDay(new Date("2026-12-17T20:30:00Z"))).toBe("2026-12-18");
    expect(kolkataDay(new Date("2026-12-17T18:00:00Z"))).toBe("2026-12-17");
  });
});
