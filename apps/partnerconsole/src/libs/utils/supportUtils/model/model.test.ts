import { describe, expect, it } from "vitest";
import { caseRows, caseTotal, statusLabel, timeAgo } from "./model";

describe("timeAgo", () => {
  const now = Date.parse("2026-11-12T12:00:00Z");

  it("names minutes, hours, and days", () => {
    expect(timeAgo("2026-11-12T11:58:00Z", now)).toBe("2 m ago");
    expect(timeAgo("2026-11-12T10:00:00Z", now)).toBe("2 h ago");
    expect(timeAgo("2026-11-10T12:00:00Z", now)).toBe("2 d ago");
    expect(timeAgo("2026-11-12T12:00:00Z", now)).toBe("just now");
    expect(timeAgo("not-a-date", now)).toBe("");
  });

  it("reads a case page or a bare list", () => {
    const row = {
      id: "c1",
      ticketNumber: "T1",
      pharmacyId: "p1",
      pharmacyName: "Care",
      subject: "Help",
      category: "Billing",
      status: "open" as const,
      assigneeId: null,
      assigneeName: null,
      createdAt: "2026-11-12T12:00:00Z",
      resolvedAt: null,
    };
    expect(caseRows(undefined)).toEqual([]);
    expect(caseRows([row])).toEqual([row]);
    expect(caseRows({ cases: [row], page: 1, size: 20, total: 1 })).toEqual([row]);
    expect(caseRows({ cases: undefined as unknown as [], page: 1, size: 20, total: 0 })).toEqual(
      [],
    );
    expect(caseTotal(undefined)).toBe(0);
    expect(caseTotal([row])).toBe(1);
    expect(caseTotal({ cases: [row], page: 1, size: 20, total: 4 })).toBe(4);
    expect(statusLabel("waiting")).toBe("Waiting");
    expect(statusLabel("open")).toBe("Open");
    expect(statusLabel("resolved")).toBe("Resolved");
  });
});
