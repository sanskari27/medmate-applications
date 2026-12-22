import { describe, expect, it } from "vitest";
import {
  canDecideOnlineOrders,
  canOpenOnlineOrders,
  deliveryLabel,
  formatWhen,
  itemSummary,
  matchesQuery,
  money,
  needsAction,
  needsRx,
  paymentLabel,
  relativeWhen,
  shortOrderId,
  showsRider,
  statusLabel,
  statusTone,
  unitCount,
  unpaid,
} from "./model";
import type { OnlineOrder } from "../types";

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
    expect(statusLabel("PAYMENT_PENDING")).toBe("Payment pending");
    expect(statusLabel("PRESCRIPTION_PENDING")).toBe("Prescription pending");
    expect(statusLabel("CONFIRMATION_PENDING")).toBe("New order");
    expect(statusLabel("ASSIGNING_RIDER")).toBe("Accepted");
    expect(statusLabel("RIDER_ASSIGNED")).toBe("Rider assigned");
    expect(statusLabel("RIDER_ARRIVED_PHARMACY")).toBe("Rider at pharmacy");
    expect(statusLabel("CANCELLED")).toBe("Cancelled");
    expect(statusLabel("")).toBe("");
    expect(statusTone("OTHER")).toBe("bg-gray-pill text-muted");
    expect(deliveryLabel("HOME_DELIVERY")).toBe("Home Delivery");
    expect(paymentLabel("CASH")).toBe("Cash");
    expect(paymentLabel("COD")).toBe("Cash on Delivery");
    expect(paymentLabel("CARD")).toBe("Card");
    expect(paymentLabel("UPI")).toBe("UPI");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-06-01T04:30:00Z")).toContain("2026");
    expect(money(undefined)).toBe("—");
    expect(money("12")).toBe("₹12.00");
    expect(shortOrderId("abcd-ef")).toBe("#ABCDEF");
    expect(shortOrderId("---")).toBe("—");
  });

  it("filters desk rows and describes items", () => {
    const order = {
      id: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      status: "CONFIRMATION_PENDING",
      statusNote: null,
      paymentMethod: "COD",
      paymentStatus: "PENDING",
      deliveryType: "HOME_DELIVERY",
      prescriptionUploadId: "rx-1",
      lines: [
        {
          pharmacyId: "p",
          productId: "1",
          name: "Crocin",
          image: null,
          qty: 2,
          unitPrice: "10.00",
          lineTotal: "20.00",
          requiresPrescription: true,
        },
      ],
      address: {
        label: "Home",
        line1: "12 Market",
        line2: null,
        landmark: null,
        city: "Bengaluru",
        pincode: "560001",
        receiverName: "Ada",
        receiverPhone: "9886012345",
      },
      merchandise: "20.00",
      deliveryFee: "0.00",
      discount: "0.00",
      payable: "20.00",
      createdAt: "2026-11-13T09:00:00Z",
      updatedAt: "2026-11-13T09:00:00Z",
    } satisfies OnlineOrder;
    expect(needsAction(order.status)).toBe(true);
    expect(needsAction("ASSIGNING_RIDER")).toBe(false);
    expect(showsRider("RIDER_ASSIGNED")).toBe(true);
    expect(showsRider("RIDER_ARRIVED_PHARMACY")).toBe(true);
    expect(showsRider("ASSIGNING_RIDER")).toBe(false);
    expect(unpaid(order)).toBe(true);
    expect(unpaid({ ...order, paymentStatus: "PAID" })).toBe(false);
    expect(unpaid({ ...order, paymentStatus: null })).toBe(true);
    expect(unpaid({ ...order, paymentMethod: "UPI", paymentStatus: null })).toBe(false);
    expect(unitCount(order)).toBe(2);
    expect(itemSummary(order)).toBe("Crocin");
    expect(needsRx(order)).toBe(true);
    expect(matchesQuery(order, "ada")).toBe(true);
    expect(matchesQuery(order, "missing")).toBe(false);
    expect(relativeWhen("2026-11-13T09:00:00Z", Date.parse("2026-11-13T09:16:00Z"))).toBe(
      "16 min ago",
    );
    expect(relativeWhen("not-a-date")).toBe("not-a-date");
    expect(relativeWhen("2026-11-13T09:00:00Z", Date.parse("2026-11-13T09:00:10Z"))).toBe(
      "Just now",
    );
    expect(relativeWhen("2026-11-13T09:00:00Z", Date.parse("2026-11-13T11:00:00Z"))).toBe(
      "2 hr ago",
    );
    expect(relativeWhen("2026-11-13T09:00:00Z", Date.parse("2026-11-15T09:00:00Z"))).toBe(
      "2 d ago",
    );
    expect(matchesQuery(order, "")).toBe(true);
    expect(statusTone("PAYMENT_PENDING")).toBe("bg-amber-bg text-gold-d");
    expect(statusTone("CANCELLED")).toBe("bg-rose-bg text-rose");
    expect(statusTone("RIDER_ASSIGNED")).toBe("bg-wash text-mid");
  });
});
