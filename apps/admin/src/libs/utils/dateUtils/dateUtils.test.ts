import { describe, expect, it } from "vitest";
import {
  ageText,
  displayDateTime,
  displayTime,
  isoToKolkataInput,
  kolkataInputToIso,
  addDays,
  validDay,
} from "./dateUtils";

describe("displayDateTime", () => {
  it("formats an instant in IST", () => {
    expect(displayDateTime("2026-01-15T00:00:00Z")).toContain("15 Jan 2026");
    expect(displayDateTime("2026-01-15T00:00:00Z")).toMatch(/5:30/);
    // A stored day has no hour, so "05:30 am" would be false.
    expect(displayDateTime("2026-01-15")).toBe("15 Jan 2026");
    expect(displayDateTime("not-a-date")).toBe("—");
  });

  it("treats datetime-local values as IST", () => {
    expect(kolkataInputToIso("2026-01-02T10:00")).toBe("2026-01-02T04:30:00.000Z");
    expect(kolkataInputToIso("2026-01-02T10:00:00")).toBe("2026-01-02T04:30:00.000Z");
    expect(kolkataInputToIso("")).toBeUndefined();
    expect(kolkataInputToIso("not-a-date")).toBeUndefined();
    expect(isoToKolkataInput("2026-01-02T04:30:00Z")).toBe("2026-01-02T10:00");
    expect(isoToKolkataInput("2026-01-02T10:00:00+05:30")).toBe("2026-01-02T10:00");
  });
});

describe("displayTime", () => {
  // 04 rule 6
  it("shows India time wherever the computer stands", () => {
    const at = Date.parse("2026-01-15T20:02:00Z");
    expect(displayTime(at, at + 60_000)).toBe("01:32");
    expect(displayTime(at, at + 86_400_000)).toContain("16 Jan 2026");
  });
});

describe("ageText", () => {
  const now = Date.parse("2026-01-15T12:00:00Z");
  it.each([
    ["2026-01-15T11:59:30Z", "Less than 1 min"],
    ["2026-01-15T11:18:00Z", "42 min"],
    ["2026-01-15T09:00:00Z", "3 h"],
    ["2026-01-15T09:45:00Z", "2 h 15 min"],
    ["2026-01-14T12:00:00Z", "1 day"],
    ["2026-01-12T07:00:00Z", "3 days 5 h"],
    ["not-a-date", "—"],
  ])("reads %s as %s", (since, text) => {
    expect(ageText(since, now)).toBe(text);
  });
});

describe("days", () => {
  it("adds days across months", () => {
    expect(addDays("2026-12-24", 10)).toBe("2027-01-03");
    expect(addDays("2026-03-01", -1)).toBe("2026-02-28");
  });

  it("takes only a real day from the address", () => {
    expect(validDay("2026-02-28", "x")).toBe("2026-02-28");
    for (const wrong of ["", "2026-02-31", "2026-13-01", "tomorrow", "2026-02-28T10:00"]) {
      expect(validDay(wrong, "x")).toBe("x");
    }
  });
});
