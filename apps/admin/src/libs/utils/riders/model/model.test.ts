import { describe, expect, it } from "vitest";
import {
  canDecide,
  fieldValue,
  formatWhen,
  partnerLabel,
  payoutLabel,
  riderName,
  slotLabel,
  statusLabel,
  statusTone,
} from "./model";

describe("rider status", () => {
  it("names a pending rider and allows a decision", () => {
    expect(statusLabel("pending")).toBe("Pending");
    expect(canDecide("pending")).toBe(true);
    expect(canDecide("approved")).toBe(false);
  });

  it("names slots, payouts, partners, and blank fields", () => {
    expect(slotLabel("aadhaar")).toBe("Aadhaar");
    expect(slotLabel("unknown-slot")).toBe("unknown-slot");
    expect(statusLabel("approved")).toBe("Approved");
    expect(statusLabel("rejected")).toBe("Rejected");
    expect(statusLabel("incomplete")).toBe("Incomplete");
    expect(statusLabel("other")).toBe("other");
    expect(statusTone("pending")).toBe("warn");
    expect(statusTone("rejected")).toBe("bad");
    expect(statusTone("approved")).toBe("good");
    expect(statusTone("other")).toBe("quiet");
    expect(payoutLabel("bank")).toBe("Bank account");
    expect(payoutLabel("upi")).toBe("UPI");
    expect(payoutLabel(null)).toBe("—");
    expect(payoutLabel("cash")).toBe("—");
    expect(partnerLabel(null)).toBe("—");
    expect(partnerLabel("")).toBe("—");
    expect(partnerLabel("DELIVERY_PARTNER")).toBe("Delivery partner");
    expect(partnerLabel("MEDMATE_EMPLOYEE")).toBe("Medmate employee");
    expect(partnerLabel("OTHER")).toBe("OTHER");
    expect(formatWhen(null)).toBe("—");
    expect(formatWhen("")).toBe("—");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(fieldValue(null)).toBe("—");
    expect(fieldValue("  ")).toBe("—");
    expect(fieldValue(" Ada ")).toBe("Ada");
    expect(canDecide("rejected")).toBe(true);
    expect(riderName(null)).toBe("Rider");
    expect(riderName("  ")).toBe("Rider");
    expect(riderName(" Asha ")).toBe("Asha");
  });
});
