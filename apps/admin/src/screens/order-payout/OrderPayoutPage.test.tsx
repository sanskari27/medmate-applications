import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { OrderPayout } from "@/libs/types/payouts";
import { json, openPage, reasonCodes, serve } from "../../../test-page";
import { entry, hold, orderRow, parts } from "../../../test-payouts";
import { OrderPayoutPage } from "./OrderPayoutPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const detail = (more: Partial<OrderPayout> = {}): OrderPayout => ({
  order: orderRow(),
  entries: [entry()],
  sum: parts("1000.00"),
  request: null,
  hold: null,
  ...more,
});
const receipt = { id: "r", title: "Correct", expiresAt: "2026-12-27T04:00:00Z", runsAt: null };
const manual = (amount: string) =>
  entry({ id: "wrong", kind: "manual", parts: parts(amount, { correction: amount }) });

function show(data: OrderPayout, { role = "finance", act = () => json(receipt) } = {}) {
  const calls = serve((url, request) => {
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    return request.method === "POST" ? act() : json(data);
  });
  openPage(
    "/payouts/shops/a/orders/payout-1",
    { "/payouts/shops/:pharmacyId/orders/:payoutId": <OrderPayoutPage /> },
    role,
  );
  return () => calls.filter(([line]) => line.startsWith("POST"));
}

async function press(name: string) {
  fireEvent.click(await screen.findByRole("button", { name }));
  const dialog = within(await screen.findByRole("dialog"));
  await dialog.findByRole("option", { name: "Suspected fraud" });
  return dialog;
}

const type = (field: HTMLElement, value: string) => fireEvent.change(field, { target: { value } });

describe("OrderPayoutPage", () => {
  // 12 PAY-6 and AC-10
  it("puts one order on hold", async () => {
    const sent = show(detail(), { act: () => json(null) });
    const dialog = await press("Put order on hold");
    type(dialog.getByLabelText("Reason"), "fraud");
    fireEvent.click(dialog.getByRole("button", { name: "Put on hold" }));
    expect(await screen.findByText("The order is on hold.")).toBeTruthy();
    expect(sent()).toEqual([
      [
        "POST /api/v1/admin/payouts/shops/a/holds",
        { payoutId: "payout-1", reasonCode: "fraud", note: "" },
      ],
    ]);
  });

  // The server refuses a hold after "sent", and an admin can put a stricter one over a weak one.
  it.each([
    ["finance", { state: "in_payment", paymentStatus: "prepared" }, null, true],
    ["finance", { state: "in_payment", paymentStatus: "sent" }, null, false],
    ["finance", { state: "held" }, hold(), false],
    ["admin", { state: "held" }, hold(), true],
    ["admin", { state: "held" }, hold({ strict: true }), false],
  ] as const)("offers %s a hold on %j", async (role, order, open, offered) => {
    show(detail({ order: orderRow(order), hold: open }), { role });
    expect(await screen.findByText("Can be paid from")).toBeTruthy();
    const button = screen.queryByRole("button", { name: "Put order on hold" });
    expect(!!button).toBe(offered);
    if (offered && open) {
      const dialog = await press("Put order on hold");
      expect(dialog.getByText(/only a second person can end it/)).toBeTruthy();
    }
  });

  it("refuses a minus, because the direction is chosen above", async () => {
    const sent = show(detail());
    const dialog = await press("Add correction");
    type(dialog.getByLabelText("Amount"), "-50");
    type(dialog.getByLabelText("Reason"), "fraud");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await dialog.findByText("Type the amount without a minus.")).toBeTruthy();
    expect(sent()).toEqual([]);
    type(dialog.getByLabelText("Amount"), "50");
    expect(dialog.queryByText("Type the amount without a minus.")).toBeNull();
  });

  it("shows no words for a link that finance cannot use", async () => {
    show(detail({ request: "r" }));
    expect(await screen.findByText(/A correction waits for an admin/)).toBeTruthy();
    expect(screen.queryByText("Open request")).toBeNull();
  });

  // 12 PAY-8 and 03 AC-6
  it.each([
    ["Add correction", null, "more", "12.50", "12.50", null],
    ["Add correction", null, "less", "12.50", "-12.50", null],
    ["Add correction", null, "less", "", "", null],
    ["Take back the correction of ₹20.00", "20.00", null, "5", "-5", "wrong"],
    ["Take back the correction of -₹20.00", "-20.00", null, "5", "5", "wrong"],
  ])("%s of %s, %s %s", async (button, wrong, way, typed, amount, correctsId) => {
    const sent = show(detail({ entries: [entry(), manual(wrong ?? "1.00")] }));
    const dialog = await press(button);
    if (way) type(dialog.getByLabelText("The pharmacy gets"), way);
    type(dialog.getByLabelText("Amount"), typed);
    type(dialog.getByLabelText("Reason"), "fraud");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/was sent for approval/)).toBeTruthy();
    expect(sent()).toEqual([
      [
        "POST /api/v1/admin/payouts/shops/a/corrections",
        { payoutId: "payout-1", correctsId, amount, reasonCode: "fraud", note: "" },
      ],
    ]);
  });

  it("offers no second correction while one waits, and no hold after the payment", async () => {
    show(
      detail({
        request: "r",
        order: orderRow({
          state: "paid",
          paymentStatus: "paid",
          paymentId: "pay-1",
          reference: "UTR 1",
        }),
      }),
      { role: "admin" },
    );
    expect((await screen.findByRole("link", { name: "Open request" })).getAttribute("href")).toBe(
      "/approvals/r",
    );
    expect(screen.getByRole("link", { name: "UTR 1" }).getAttribute("href")).toBe(
      "/payouts/payments/pay-1",
    );
    expect(screen.queryByRole("button", { name: /correction|hold/ })).toBeNull();
    cleanup();
    show(detail({ order: orderRow({ state: "in_payment", paymentId: "pay-1" }) }), {
      role: "compliance",
    });
    expect(await screen.findByRole("link", { name: "Open payment" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /correction|hold/ })).toBeNull();
  });
});
