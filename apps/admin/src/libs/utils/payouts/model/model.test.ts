import { describe, expect, it } from "vitest";
import type { PaymentRow } from "@/libs/types/payouts";
import { account, dueShop, hold, payment, upi } from "../../../../../test-payouts";
import {
  accountText,
  bankView,
  canPrepare,
  canSend,
  entryLabel,
  holdText,
  less,
  movementLabel,
  ordersFile,
  paymentView,
  shopName,
} from "./model";

describe("payouts model", () => {
  it("writes a deduction with the sign that it has in the sum", () => {
    expect(less("30.30")).toBe("-₹30.30");
    expect(less("0.00")).toBe("₹0.00");
    // A return gives a part of the commission back.
    expect(less("-2.00")).toBe("₹2.00");
  });

  it("prepares only what can be paid now", () => {
    expect(canPrepare(dueShop("a"))).toBe(true);
    // 12 AC-5
    expect(bankView("missing").label).toBe("Bank details missing");
    for (const more of [
      { bank: "missing" },
      { bank: "waiting" },
      { onHold: true },
      { toPay: "0.00" },
      { toPay: "-5.00" },
    ] as const) {
      expect(canPrepare(dueShop("a", more)), JSON.stringify(more)).toBe(false);
    }
  });

  it.each([
    [{}, "Prepared", true],
    [{ approval: "waiting" }, "Waits for approval", false],
    [{ approval: "missing" }, "Needs approval", false],
    [{ status: "approved", approval: "approved" }, "Approved", true],
    [{ status: "sent", approval: "approved" }, "Sent to the bank", false],
    [{ status: "withdrawn", approval: "missing" }, "Withdrawn", false],
  ] as [Partial<PaymentRow>, string, boolean][])("%j is %s", (row, label, send) => {
    expect(paymentView(payment(row)).label).toBe(label);
    expect(canSend(payment(row))).toBe(send);
  });

  it("names a file by what is in it", () => {
    expect(["", "due", "unpaid", "paid"].map(ordersFile)).toEqual([
      "payout-orders-all.csv",
      "payout-orders-can-be-paid-or-waits.csv",
      "payout-orders-not-paid.csv",
      "payout-orders-paid.csv",
    ]);
  });

  it("names records in words", () => {
    expect(accountText(account)).toBe("Shop A, •••• 9012, HDFC0001234");
    expect(accountText(upi)).toBe("UPI sh•••@okaxis");
    expect(shopName(null)).toBe("Pharmacy without a name");
    expect(entryLabel("return")).toBe("Goods returned");
    expect(movementLabel("payment_failed")).toBe("Payment came back");
    expect(holdText(hold({ note: "Asked by phone" }))).toBe(
      "Order ABCDEF. A complaint is open. Asked by phone",
    );
    expect(holdText(hold({ orderId: null }))).toBe("The whole pharmacy. A complaint is open");
  });
});
