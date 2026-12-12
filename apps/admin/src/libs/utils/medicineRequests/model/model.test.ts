import { describe, expect, it } from "vitest";
import { formatWhen, prescriptionNeedLabel, statusLabel, statusTone, timingLabel } from "./model";

describe("medicine request statusLabel", () => {
  it("names a pending request", () => {
    expect(statusLabel("pending")).toBe("Pending");
  });

  it("names the other statuses, needs, and times", () => {
    expect(statusLabel("completed")).toBe("Completed");
    expect(statusLabel("rejected")).toBe("Rejected");
    expect(statusLabel("cancelled")).toBe("Cancelled");
    expect(statusLabel("other")).toBe("other");
    expect(statusTone("pending")).toContain("amber");
    expect(statusTone("rejected")).toContain("rose");
    expect(statusTone("cancelled")).toContain("rose");
    expect(statusTone("completed")).toContain("wash");
    expect(statusTone("other")).toContain("gray");
    expect(prescriptionNeedLabel("required")).toBe("Rx required");
    expect(prescriptionNeedLabel("not_required")).toBe("No Rx");
    expect(prescriptionNeedLabel("unsure")).toBe("Rx unsure");
    expect(prescriptionNeedLabel("maybe")).toBe("maybe");
    expect(timingLabel("asap")).toBe("ASAP");
    expect(timingLabel("scheduled")).toBe("Scheduled");
    expect(timingLabel("later")).toBe("later");
    expect(formatWhen(null)).toBe("");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
  });
});
