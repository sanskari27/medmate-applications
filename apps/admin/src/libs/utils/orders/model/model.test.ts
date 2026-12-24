import { describe, expect, it } from "vitest";
import {
  canCancelOrder,
  canReassignOrder,
  deliveryLabel,
  formatWhen,
  isoToLocalInput,
  localInputToIso,
  money,
  ORDER_STATUSES,
  PAYMENT_STATUSES,
  paymentLabel,
  prescriptionFilterLabel,
  shortId,
  sortLabel,
  statusLabel,
  statusTone,
} from "./model";

describe("order actions", () => {
  it("follows the server states", () => {
    expect(ORDER_STATUSES.filter(canReassignOrder)).toEqual([
      "ASSIGNING_RIDER",
      "RIDER_ASSIGNED",
      "RIDER_ARRIVED_PHARMACY",
    ]);
    expect(ORDER_STATUSES.filter((status) => !canCancelOrder(status))).toEqual([
      "DELIVERED",
      "CANCELLED",
    ]);
    expect(PAYMENT_STATUSES).toContain("REFUNDED");
  });
});

describe("order statusLabel", () => {
  it("turns a status code into words", () => {
    expect(statusLabel("RIDER_ON_THE_WAY")).toBe("Rider on the way");
  });

  it("names tones, filters, money, and local times", () => {
    expect(statusTone("CONFIRMATION_PENDING")).toBe("warn");
    expect(statusTone("PRESCRIPTION_PENDING")).toBe("warn");
    expect(statusTone("PAYMENT_PENDING")).toBe("warn");
    expect(statusTone("CANCELLED")).toBe("bad");
    expect(statusTone("DELIVERED")).toBe("good");
    expect(statusTone("ASSIGNING_RIDER")).toBe("info");
    expect(statusTone("RIDER_ASSIGNED")).toBe("info");
    expect(statusTone("RIDER_ARRIVED_PHARMACY")).toBe("info");
    expect(statusTone("RIDER_ON_THE_WAY")).toBe("info");
    expect(statusTone("RIDER_ARRIVED_CUSTOMER")).toBe("info");
    expect(statusTone("OTHER")).toBe("quiet");
    expect(deliveryLabel("INSTANT")).toBe("Instant");
    expect(paymentLabel("UPI")).toBe("UPI");
    expect(paymentLabel("COD")).toBe("Cash on delivery");
    expect(paymentLabel("CARD")).toBe("Card");
    expect(prescriptionFilterLabel("required")).toBe("Rx required");
    expect(prescriptionFilterLabel("none")).toBe("No Rx");
    expect(prescriptionFilterLabel("any")).toBe("Any Rx");
    expect(sortLabel("oldest")).toBe("Oldest first");
    expect(sortLabel("payable")).toBe("Highest payable");
    expect(sortLabel("newest")).toBe("Newest first");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(money(null)).toBe("—");
    expect(money("")).toBe("—");
    expect(money("12")).toBe("₹12");
    expect(shortId("abc-def")).toBe("ABCDEF");
    expect(localInputToIso("")).toBeUndefined();
    expect(localInputToIso("not-a-date")).toBeUndefined();
    expect(localInputToIso("2026-01-02T03:04")).toBe("2026-01-01T21:34:00.000Z");
    expect(isoToLocalInput(undefined)).toBe("");
    expect(isoToLocalInput("")).toBe("");
    expect(isoToLocalInput("not-a-date")).toBe("");
    expect(isoToLocalInput("2026-01-02T03:04:00Z")).toBe("2026-01-02T08:34");
  });
});
