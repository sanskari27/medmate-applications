import { describe, expect, it } from "vitest";
import { formatWhen, statusLabel, statusTone } from "./model";

describe("prescription statusLabel", () => {
  it("names an approved prescription", () => {
    expect(statusLabel("approved")).toBe("Approved");
  });

  it("names every status and keeps an unknown code", () => {
    expect(statusLabel("pending")).toBe("Pending");
    expect(statusLabel("rejected")).toBe("Rejected");
    expect(statusLabel("other")).toBe("other");
    expect(statusTone("pending")).toContain("amber");
    expect(statusTone("rejected")).toContain("rose");
    expect(statusTone("approved")).toContain("wash");
    expect(statusTone("other")).toContain("gray");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
  });
});
