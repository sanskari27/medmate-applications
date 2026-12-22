import { describe, expect, it } from "vitest";
import { displayDateTime, isoToKolkataInput, kolkataInputToIso } from "./dateUtils";

describe("displayDateTime", () => {
  it("formats an instant in IST", () => {
    expect(displayDateTime("2026-01-15T00:00:00Z")).toContain("15 Jan 2026");
    expect(displayDateTime("2026-01-15T00:00:00Z")).toMatch(/5:30/);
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
