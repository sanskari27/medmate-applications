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
    expect(statusLabel("RIDER_ON_THE_WAY")).toBe("Rider on the way");
    expect(statusTone("CONFIRMATION_PENDING")).toBe("warn");
    expect(statusTone("PRESCRIPTION_PENDING")).toBe("warn");
    expect(statusTone("CANCELLED")).toBe("bad");
    expect(statusTone("DELIVERED")).toBe("good");
    expect(statusTone("ASSIGNING_RIDER")).toBe("info");
    expect(statusTone("RIDER_ASSIGNED")).toBe("info");
    expect(statusTone("RIDER_ARRIVED_PHARMACY")).toBe("info");
    expect(statusTone("RIDER_ON_THE_WAY")).toBe("info");
    expect(statusTone("RIDER_ARRIVED_CUSTOMER")).toBe("info");
    expect(statusTone("OTHER")).toBe("quiet");
    expect(deliveryLabel("INSTANT")).toBe("Instant");
    expect(paymentLabel("CASH_ON_DELIVERY")).toBe("Cash on delivery");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(money("")).toBe("—");
    expect(money("10")).toBe("₹10");
  });
});
