import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { ApprovalRequest } from "@/libs/types/approvals";
import type { PaymentDetail } from "@/libs/types/payouts";
import { FAILED_WHEN } from "@/libs/utils/payouts/model";
import { json, openPage, reasonCodes, serve, totalWhy } from "../../../test-page";
import { entry, parts, paymentDetail, upi } from "../../../test-payouts";
import { PaymentDetailPage } from "./PaymentDetailPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const receipt = {
  id: "r",
  title: "Pay a pharmacy",
  expiresAt: "2026-12-27T04:00:00Z",
  runsAt: null,
};

function show(
  detail: PaymentDetail,
  { role = "finance", act }: { role?: string; act?: () => Response } = {},
) {
  const state = { detail };
  const calls = serve((url, request) => {
    if (url.pathname.endsWith("/approvals/why")) return json(totalWhy);
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    if (request.method === "POST") return act?.() ?? json(null);
    return json(state.detail);
  });
  const page = openPage(
    "/payouts/payments/pay-1",
    { "/payouts/payments/:paymentId": <PaymentDetailPage /> },
    role,
  );
  const sent = () => calls.filter(([line]) => line.startsWith("POST"));
  return { ...page, state, sent };
}

async function press(name: string) {
  fireEvent.click(await screen.findByRole("button", { name }));
  return within(await screen.findByRole("dialog"));
}

const type = (field: HTMLElement, value: string) => fireEvent.change(field, { target: { value } });

describe("PaymentDetailPage", () => {
  // 12 AC-9: the answer to "why is it this amount".
  it("shows each order, return and correction, and the sum", async () => {
    show(
      paymentDetail(
        { reference: "UTR 1", paidOn: "2026-12-24", status: "paid" },
        {
          entries: [
            entry({ medmateDiscount: "50.00" }),
            entry({
              id: "back",
              kind: "return",
              parts: parts("-38.00", { goods: "0.00", returned: "40.00", commission: "-2.00" }),
            }),
            entry({
              id: "wrong",
              kind: "manual",
              reason: "The amount was typed wrong",
              note: "Ticket 7",
              parts: parts("-12.34", { goods: "0.00", correction: "-12.34" }),
            }),
          ],
          sum: parts("949.66", { goods: "1000.00", returned: "40.00", commission: "-2.00" }),
          warnings: [
            { text: "New bank details were recorded.", at: "2026-12-20T04:00:00Z" },
            { text: "The first payment.", at: null },
          ],
          history: [
            {
              step: "prepared",
              at: "2026-12-24T04:00:00Z",
              by: null,
              note: "Old",
              approvalId: null,
            },
          ],
        },
      ),
    );
    const table = within(await screen.findByRole("table", { name: "Why it is this amount" }));
    expect(table.getByText("MedMate pays a discount of ₹50.00")).toBeTruthy();
    expect(table.getByText("The amount was typed wrong. Ticket 7")).toBeTruthy();
    expect(table.getAllByText("-₹40.00")).toHaveLength(2);
    const last = table.getAllByRole("row").at(-1)!;
    expect(within(last).getByText("Together")).toBeTruthy();
    expect(within(last).getByText("₹949.66")).toBeTruthy();
    expect(
      screen.getByText("New bank details were recorded. Date: 20 Dec 2026, 09:30 am."),
    ).toBeTruthy();
    expect(screen.getByText("UTR 1")).toBeTruthy();
    expect(screen.getByText("Old")).toBeTruthy();
  });

  // 12 PAY-12, PAY-4 and AC-3
  it("goes from prepared to sent to paid, in two steps", async () => {
    const page = show(paymentDetail(), {
      act: () => {
        page.state.detail = paymentDetail({ status: "sent" });
        return json(null);
      },
    });
    fireEvent.click((await press("Mark as sent")).getByRole("button", { name: "Mark as sent" }));
    expect(await screen.findByText(/^Marked as sent\. Make the transfer now/)).toBeTruthy();
    expect(await screen.findByText(/never send this amount a second time/)).toBeTruthy();

    const dialog = await press("Mark as paid");
    type(dialog.getByLabelText("Amount that left the bank"), " 1000 ");
    type(dialog.getByLabelText("Reference of the bank"), " UTR 9 ");
    type(dialog.getByLabelText("Day of the transfer"), "2026-12-23");
    fireEvent.click(dialog.getByRole("button", { name: "Mark as paid" }));
    expect(await screen.findByText("₹1,000.00 to Shop a is marked as paid.")).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/payments/pay-1/sent"],
      [
        "POST /api/v1/admin/payouts/payments/pay-1/paid",
        { amount: "1000", reference: "UTR 9", paidOn: "2026-12-23" },
      ],
    ]);
  });

  // 12, failure cases: after "sent" the payment stays, and somebody looks at the bank first.
  it.each([
    ["waiting", /no admin has confirmed them yet\..* prepare it again when the new details/],
    ["confirmed", /are in use now\..* After that, prepare it again\. In every other case, finish/],
  ] as const)("warns that %s bank details are newer than the payment", async (state, words) => {
    show(
      paymentDetail({
        status: "sent",
        newBank: { madeFor: "•••• 9012", state, recordedAt: "2026-12-24T04:00:00Z" },
      }),
    );
    expect(await screen.findByText(words)).toBeTruthy();
    expect(screen.getByText(/^This payment was made for the account •••• 9012\./)).toBeTruthy();
    expect((await press("Mark as paid")).getByText(words)).toBeTruthy();
    expect(screen.getAllByText((text) => text.includes(FAILED_WHEN))).toHaveLength(2);
  });

  // Two payments can have the same amount, and two of them can be open side by side.
  it("names the pharmacy and the account where the reference is typed", async () => {
    show(paymentDetail({ status: "sent" }));
    const dialog = await press("Mark as paid");
    expect(dialog.getByText("Shop a. Account: Shop A, •••• 9012, HDFC0001234")).toBeTruthy();
    cleanup();
    show(paymentDetail({ status: "sent" }, { account: null }));
    expect((await press("Mark as paid")).getByText("Shop a. Account: not known")).toBeTruthy();
  });

  it("says what to do when the answer of the server is lost", async () => {
    const page = show(paymentDetail({ status: "sent" }), {
      act: () => {
        page.state.detail = paymentDetail({ status: "paid" });
        throw new TypeError("Failed to fetch");
      },
    });
    const dialog = await press("Mark as paid");
    fireEvent.click(dialog.getByRole("button", { name: "Mark as paid" }));
    expect(
      await screen.findByText(
        "No answer came. Check the state on this page before you do anything else.",
      ),
    ).toBeTruthy();
    expect(await screen.findByText("Paid")).toBeTruthy();
  });

  it("keeps what was typed when the server refuses the amount", async () => {
    show(paymentDetail({ status: "sent" }), {
      act: () => json({ detail: "This payment is ₹1,000.00, and you typed ₹999.00." }, 400),
    });
    const dialog = await press("Mark as paid");
    type(dialog.getByLabelText("Amount that left the bank"), "999");
    fireEvent.click(dialog.getByRole("button", { name: "Mark as paid" }));
    expect(await dialog.findByText(/you typed ₹999\.00/)).toBeTruthy();
    expect(dialog.getByLabelText<HTMLInputElement>("Amount that left the bank").value).toBe("999");
  });

  it("withdraws a payment that has not left", async () => {
    const page = show(paymentDetail({ status: "approved", approval: "approved" }));
    const dialog = await press("Withdraw payment");
    type(dialog.getByLabelText("Reason"), "Wrong shop");
    fireEvent.click(dialog.getByRole("button", { name: "Withdraw payment" }));
    expect(await screen.findByText(/^The payment is withdrawn/)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/payments/pay-1/withdraw", { reason: "Wrong shop" }],
    ]);
  });

  // 12 PAY-5: alone for a small transfer, with a second person after an approval or a payment.
  it.each([
    ["sent", null, "Mark as failed", null, /^The payment is marked as failed/],
    ["sent", "approved", "Send for approval", receipt, /was sent for approval/],
    ["paid", "paid", "Send for approval", receipt, /was sent for approval/],
  ] as const)(
    "fails a %s payment, second person: %s",
    async (status, why, confirm, answer, notice) => {
      const page = show(paymentDetail({ status }, { secondToFail: why }), {
        act: () => json(answer),
      });
      const dialog = await press("Mark as failed");
      expect(dialog.queryAllByText(/so an admin decides this/)).toHaveLength(why ? 1 : 0);
      expect(dialog.getByText(/still counts for the limit of one person/)).toBeTruthy();
      // The same rule as beside newer bank details. A transfer that nobody made is a reason too.
      expect(dialog.getByText((text) => text.includes(FAILED_WHEN))).toBeTruthy();
      expect(FAILED_WHEN).toMatch(
        /^Look at the bank first\..*no transfer was made, or .*came back/,
      );
      await dialog.findByRole("option", { name: "Suspected fraud" });
      type(dialog.getByRole("combobox"), "fraud");
      fireEvent.click(dialog.getByRole("button", { name: confirm }));
      expect(await screen.findByText(notice)).toBeTruthy();
      expect(page.sent()).toEqual([
        ["POST /api/v1/admin/payouts/payments/pay-1/failed", { reasonCode: "fraud", note: "" }],
      ]);
    },
  );

  it("asks a second person again after a refusal", async () => {
    const request = { id: "r", note: "Check the cheque.", askedById: "x" } as ApprovalRequest;
    const page = show(paymentDetail({ approval: "missing" }, { request }), {
      act: () => json(receipt),
    });
    expect(await screen.findByText(/Check the cheque\./)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Mark as sent" })).toBeNull();
    const dialog = await press("Send for approval");
    type(dialog.getByLabelText("Reason"), "Checked now");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/was sent for approval/)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/payments/pay-1/approval", { reason: "Checked now" }],
    ]);
  });

  it("links the open request only for who can open it", async () => {
    const request = { id: "r", note: null, askedById: "account-id" } as ApprovalRequest;
    const waits = (row: ApprovalRequest | null) =>
      paymentDetail({ approval: "waiting" }, { request: row });
    show(waits(request));
    expect((await screen.findByRole("link", { name: "Open request" })).getAttribute("href")).toBe(
      "/approvals/r",
    );
    expect(screen.queryByRole("button", { name: "Mark as sent" })).toBeNull();
    cleanup();
    for (const [row, role, links] of [
      [{ ...request, askedById: "x" }, "finance", 0],
      [{ ...request, askedById: "x" }, "admin", 1],
      [null, "finance", 0],
    ] as const) {
      show(waits(row), { role });
      expect(await screen.findByText(/An admin must approve this payment/)).toBeTruthy();
      expect(screen.queryAllByRole("link", { name: "Open request" })).toHaveLength(links);
      cleanup();
    }
  });

  it("offers nothing more while somebody decides about the failure", async () => {
    show(paymentDetail({ status: "paid" }, { failRequest: "r-2" }), { role: "admin" });
    expect((await screen.findByRole("link", { name: "Open request" })).getAttribute("href")).toBe(
      "/approvals/r-2",
    );
    expect(screen.queryByRole("button", { name: "Mark as failed" })).toBeNull();
    cleanup();
    show(paymentDetail({ status: "paid" }, { failRequest: "r-2" }));
    expect(await screen.findByText(/An admin decides it/)).toBeTruthy();
    expect(screen.queryByText("Open request")).toBeNull();
  });

  it("shows no action to a reader or for a closed payment, and an unknown account", async () => {
    show(paymentDetail(), { role: "compliance" });
    expect(await screen.findByText("Shop A")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /^(Mark|Withdraw)/ })).toBeNull();
    cleanup();
    show(paymentDetail({ status: "withdrawn", preparedBy: null }, { account: null }));
    expect(await screen.findByText("Not known")).toBeTruthy();
    expect(screen.getByText(/nobody on record/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: /^(Mark|Withdraw)/ })).toBeNull();
    cleanup();
    show(paymentDetail({}, { account: upi }));
    expect(await screen.findByRole("button", { name: "Show UPI id of Shop a" })).toBeTruthy();
  });

  // The full number is on the page for a minute and never in the store.
  it("shows the full account number only with a reason", async () => {
    const page = show(paymentDetail(), { act: () => json({ value: "123456789012" }) });
    const dialog = await press("Show account number of Shop a");
    type(dialog.getByLabelText("Reason"), "Compare");
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("123456789012")).toBeTruthy();
    expect(JSON.stringify(page.store.getState())).not.toContain("123456789012");
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/shops/a/bank/bank-1/number", { reason: "Compare" }],
    ]);
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });
});
