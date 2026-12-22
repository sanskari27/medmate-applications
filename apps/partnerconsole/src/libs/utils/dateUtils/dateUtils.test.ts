import { describe, expect, it } from "vitest";
import {
  displayDate,
  displayDateTime,
  isoToKolkataInput,
  kolkataDay,
  kolkataInputToIso,
} from "./dateUtils";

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

  it("treats datetime-local values as IST", () => {
    expect(kolkataInputToIso("2026-01-02T10:00")).toBe("2026-01-02T04:30:00.000Z");
    expect(kolkataInputToIso("2026-01-02T10:00:00")).toBe("2026-01-02T04:30:00.000Z");
    expect(kolkataInputToIso("")).toBeUndefined();
    expect(kolkataInputToIso("not-a-date")).toBeUndefined();
    expect(isoToKolkataInput("2026-01-02T04:30:00Z")).toBe("2026-01-02T10:00");
    expect(isoToKolkataInput("2026-01-02T10:00:00+05:30")).toBe("2026-01-02T10:00");
    expect(isoToKolkataInput("")).toBe("");
    expect(isoToKolkataInput("not-a-date")).toBe("");
  });
});
