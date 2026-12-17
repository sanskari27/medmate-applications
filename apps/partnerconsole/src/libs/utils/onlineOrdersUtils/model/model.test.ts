import { describe, expect, it, vi } from "vitest";
import {
  canDecideOnlineOrders,
  canOpenOnlineOrders,
  chimeNewOrder,
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  pendingCount,
  shortOrderId,
  shouldChime,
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
    expect(money("12")).toBe("₹12");
    expect(shortOrderId("abcd-ef")).toBe("#ABCDEF");
    expect(shortOrderId("---")).toBe("—");
    expect(pendingCount([{ status: "CONFIRMATION_PENDING" }, { status: "DELIVERED" }])).toBe(1);
    expect(shouldChime(null, 1)).toBe(false);
    expect(shouldChime(0, 1)).toBe(true);
    expect(shouldChime(2, 2)).toBe(false);
  });

  it("plays a beep when AudioContext exists and stays quiet otherwise", () => {
    const start = vi.fn();
    const stop = vi.fn();
    const connect = vi.fn();
    class FakeAudio {
      currentTime = 0;
      destination = {};
      createOscillator() {
        return { type: "sine", frequency: { value: 0 }, connect, start, stop };
      }
      createGain() {
        return { gain: { value: 0 }, connect };
      }
    }
    vi.stubGlobal("AudioContext", FakeAudio);
    chimeNewOrder();
    expect(start).toHaveBeenCalledOnce();
    Object.defineProperty(window, "AudioContext", { configurable: true, value: undefined });
    Object.defineProperty(window, "webkitAudioContext", {
      configurable: true,
      value: FakeAudio,
    });
    chimeNewOrder();
    expect(start).toHaveBeenCalledTimes(2);
    expect(stop).toHaveBeenCalledTimes(2);
    vi.stubGlobal(
      "AudioContext",
      class Boom {
        constructor() {
          throw new Error("denied");
        }
      },
    );
    expect(() => chimeNewOrder()).not.toThrow();
    vi.unstubAllGlobals();
    const audio = window.AudioContext;
    Object.defineProperty(window, "AudioContext", { configurable: true, value: undefined });
    Object.defineProperty(window, "webkitAudioContext", { configurable: true, value: undefined });
    expect(() => chimeNewOrder()).not.toThrow();
    Object.defineProperty(window, "AudioContext", { configurable: true, value: audio });
  });
});
