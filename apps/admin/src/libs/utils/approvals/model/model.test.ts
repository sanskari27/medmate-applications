import { describe, expect, it } from "vitest";
import type { ApprovalRequest, WhySecondPerson } from "@/libs/types/approvals";
import {
  failText,
  limitText,
  paidOn,
  receiverTarget,
  sentNotice,
  sheetValue,
  whyText,
} from "./model";

const row = { receiverType: "pharmacy", receiverId: "shop-1" } as ApprovalRequest;

describe("approvals model", () => {
  it("knows the page of the receiver and the page where the money is marked as paid", () => {
    expect(receiverTarget(row)).toEqual({ to: "/pharmacies/shop-1", right: "pharmacies:read" });
    const page = "Pharmacy payments";
    expect(paidOn({ ...row, targetType: "payment", targetId: "pay-1" })).toEqual({
      to: "/payouts/payments/pay-1",
      page,
    });
    expect(paidOn(row)).toEqual({ to: "/payouts/payments?pharmacyId=shop-1", page });
    const rider = { ...row, receiverType: "rider", receiverId: "rider-1", targetId: "c-1" };
    expect(receiverTarget(rider)).toEqual({ to: "/riders/rider-1", right: "rider-bank:read" });
    expect(paidOn(rider)).toEqual({ to: "/cash-outs/c-1", page: "Cash-outs" });
    expect(receiverTarget({ ...row, receiverType: null })).toBeNull();
    expect(paidOn({ ...row, receiverType: null })).toBeNull();
  });

  it("tells the person who asked what happens next and where the state is", () => {
    const receipt = { id: "r", title: "Pay a cash-out", expiresAt: "2026-12-27T04:30:00Z" };
    expect(sentNotice({ ...receipt, runsAt: null })).toMatch(
      /^"Pay a cash-out" was sent for approval\. If nobody decides it by .+, it expires\. .+My requests\.$/,
    );
    expect(sentNotice({ ...receipt, runsAt: "2026-12-25T04:30:00Z" })).toMatch(
      /^"Pay a cash-out" waits\. You are the only active admin, so it runs by itself on .+My requests\.$/,
    );
  });

  it("says why a second person is needed, with the limit of the server", () => {
    const onePerson = { amount: "4500.50", hours: 12 };
    expect(limitText(onePerson)).toBe("₹4,500.50 within 12 hours");
    expect(limitText({ ...onePerson, amount: "4000.00" })).toBe("₹4,000 within 12 hours");
    const text = (reason: string) => whyText({ reason, onePerson } as WhySecondPerson);
    expect(text("always")).toBe("This action needs a second person.");
    expect(text("amount")).toMatch(/₹4,500\.50 within 12 hours\. This amount is more than that\.$/);
    expect(text("total")).toMatch(/the payments below are together more than that\.$/);
    expect(text("none")).toMatch(/it does not need a second person\.$/);
  });

  it("says why one person cannot say that a transfer failed", () => {
    expect(failText(null)).toBeUndefined();
    expect(failText("paid")).toMatch(/^It was marked as paid, so an admin decides this\./);
    expect(failText("approved")).toMatch(/^A second person approved this transfer, so/);
    expect(failText("amount")).toMatch(/^The amount is above the limit of one person, so/);
  });

  it("writes a value of the sheet in its form", () => {
    expect(sheetValue("money", "6000.00")).toBe("₹6,000.00");
    expect(sheetValue("text", "Asha")).toBe("Asha");
    expect(sheetValue("text", "")).toBe("—");
    expect(sheetValue("money", null)).toBe("—");
    expect(sheetValue("time", "2026-12-24T04:30:00Z")).toMatch(/2026/);
  });
});
