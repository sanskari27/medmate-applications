import { describe, expect, it } from "vitest";
import {
  deliveryLabel,
  filterLabel,
  formatWhen,
  money,
  paymentLabel,
  statusLabel,
  statusTone,
} from "./model";

describe("order prescription labels", () => {
  it("names the pending filter and a missing amount", () => {
    expect(filterLabel("pending")).toBe("Pending");
    expect(money(null)).toBe("—");
  });

  it("names filters, tones, and amounts", () => {
    expect(filterLabel("forwarded")).toBe("Forwarded");
    expect(filterLabel("rejected")).toBe("Rejected");
    expect(filterLabel("all")).toBe("All");
    expect(statusLabel("RIDER_ON_THE_WAY")).toBe("Rider On The Way");
    expect(statusTone("CONFIRMATION_PENDING")).toContain("amber");
    expect(statusTone("PRESCRIPTION_PENDING")).toContain("amber");
    expect(statusTone("CANCELLED")).toContain("rose");
    expect(statusTone("DELIVERED")).toContain("wash");
    expect(statusTone("ASSIGNING_RIDER")).toContain("wash");
    expect(statusTone("RIDER_ASSIGNED")).toContain("wash");
    expect(statusTone("RIDER_ARRIVED_PHARMACY")).toContain("wash");
    expect(statusTone("RIDER_ON_THE_WAY")).toContain("wash");
    expect(statusTone("RIDER_ARRIVED_CUSTOMER")).toContain("wash");
    expect(statusTone("OTHER")).toContain("gray");
    expect(deliveryLabel("INSTANT")).toBe("Instant");
    expect(paymentLabel("CASH_ON_DELIVERY")).toBe("Cash On Delivery");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(money("")).toBe("—");
    expect(money("10")).toBe("₹10");
  });
});
