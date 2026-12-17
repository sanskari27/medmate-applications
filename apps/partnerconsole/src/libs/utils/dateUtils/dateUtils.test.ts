import { describe, expect, it } from "vitest";
import { displayDate, todayIso } from "./dateUtils";

describe("displayDate", () => {
  it("formats a Kolkata calendar day", () => {
    expect(displayDate("2026-01-15T00:00:00+05:30")).toBe("15 Jan 2026");
    expect(displayDate("not-a-date")).toBe("—");
    expect(todayIso(new Date("2026-11-12T12:00:00+05:30"))).toBe("2026-11-12");
  });
});
