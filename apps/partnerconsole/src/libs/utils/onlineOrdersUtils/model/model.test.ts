import { describe, expect, it } from "vitest";
import {
  canDecideOnlineOrders,
  canOpenOnlineOrders,
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortOrderId,
  statusLabel,
  statusTone,
} from "./model";

describe("online order access", () => {
  it("lets the owner in without a permission list", () => {
    expect(canOpenOnlineOrders("owner", undefined)).toBe(true);
    expect(canDecideOnlineOrders("owner", undefined)).toBe(true);
  });

  it("reads the permission list when the role is not owner", () => {
    expect(canOpenOnlineOrders("staff", undefined)).toBe(false);
    expect(canOpenOnlineOrders(null, [])).toBe(false);
    expect(canOpenOnlineOrders("staff", ["online-orders:read"])).toBe(true);
    expect(canDecideOnlineOrders("staff", undefined)).toBe(false);
    expect(canDecideOnlineOrders(null, [])).toBe(false);
    expect(canDecideOnlineOrders("staff", ["online-orders:decide"])).toBe(true);
  });
});

describe("online order labels", () => {
  it("formats status, delivery, payment, time, money, and the short id", () => {
    expect(statusLabel("CONFIRMATION_PENDING")).toBe("Confirmation Pending");
    expect(statusLabel("")).toBe("");
    expect(statusTone("OTHER")).toBe("bg-gray-pill text-muted");
    expect(deliveryLabel("HOME_DELIVERY")).toBe("Home Delivery");
    expect(paymentLabel("CASH")).toBe("Cash");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-06-01T04:30:00Z")).toContain("2026");
    expect(money(undefined)).toBe("—");
    expect(money("12")).toBe("₹12.00");
    expect(shortOrderId("abcd-ef")).toBe("#ABCDEF");
    expect(shortOrderId("---")).toBe("—");
  });
});
