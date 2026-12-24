import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { CashoutDetail } from "@/libs/types/riderCash";
import { cashout, cashoutDetail } from "../../../test-cash";
import { json, openPage, reasonCodes, serve, totalWhy } from "../../../test-page";
import { CashoutDetailPage } from "./CashoutDetailPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const receipt = {
  id: "r",
  title: "Pay a cash-out",
  expiresAt: "2026-12-27T04:00:00Z",
  runsAt: null,
};

function show(
  detail: CashoutDetail,
  {
    role = "finance",
    act = () => json({}),
    other,
  }: { role?: string; act?: () => Response; other?: CashoutDetail } = {},
) {
  const calls = serve((url, sent) => {
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    if (url.pathname.endsWith("/approvals/why")) return json(totalWhy);
    if (sent.method === "POST") return act();
    return json(other && url.pathname.endsWith(other.cashout.id) ? other : detail);
  });
  const page = openPage(
    "/cash-outs/cashout-1",
    { "/cash-outs/:cashoutId": <CashoutDetailPage /> },
    role,
  );
  return { ...page, calls, sent: () => calls.filter(([line]) => /^POST/.test(line)) };
}

async function press(name: string) {
  fireEvent.click(await screen.findByRole("button", { name }));
  return within(await screen.findByRole("dialog"));
}

const type = (field: HTMLElement, value: string) => fireEvent.change(field, { target: { value } });
const fact = (label: string) => screen.getByText(label).parentElement!.textContent;
const buttons = () => screen.queryAllByRole("button").map((button) => button.textContent);

describe("CashoutDetailPage", () => {
  it("shows what somebody needs to decide", async () => {
    show(
      cashoutDetail(
        {
          payoutKind: "bank",
          accountHolder: "Asha Rao",
          accountNumber: "•••• 9012",
          ifsc: "HDFC0001234",
          upiId: null,
        },
        { sameAccount: ["Bela", "Chitra"], earlier: [cashout({ id: "old", status: "sent" })] },
      ),
    );
    expect(await screen.findByText("Asha Rao")).toBeTruthy();
    expect(fact("Wallet before this cash-out")).toMatch(/₹1,000\.00$/);
    expect(fact("Wallet after this cash-out")).toMatch(/₹700\.00$/);
    expect(fact("MedMate's cash still held")).toMatch(/₹120\.00$/);
    expect(screen.getByText(/also receives the cash-outs of Bela, Chitra/)).toBeTruthy();
    expect(screen.getByText("Asked for by the rider")).toBeTruthy();
    const others = screen.getByRole("table", {
      name: "Other cash-outs of this rider, the last 10",
    });
    expect(within(others).getByText("Sent to the bank")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open cash" }).getAttribute("href")).toBe(
      "/rider-cash/rider-1",
    );
  });

  it("shows the full number only after a reason, and never stores it", async () => {
    const page = show(cashoutDetail(), { act: () => json({ value: "ravi@okaxis" }) });
    const dialog = await press("Show UPI id of Asha");
    type(dialog.getByRole("textbox"), "Bank asked");
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("ravi@okaxis")).toBeTruthy();
    expect(JSON.stringify(page.store.getState())).not.toContain("ravi@okaxis");
    expect(page.address()).toBe("/cash-outs/cashout-1");
  });

  // The protection against two people who both make the transfer.
  it("is marked as sent before the transfer", async () => {
    const page = show(cashoutDetail());
    const dialog = await press("Mark as sent");
    expect(dialog.getByText(/nobody makes it a second time/)).toBeTruthy();
    expect(dialog.getByText("Asha, ₹300.00. UPI id: ra•••@okaxis")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Mark as sent" }));
    expect(await screen.findByText(/^Marked as sent\. Make the transfer now/)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/rider-cashouts/cashout-1", { decision: "sent" }],
    ]);
  });

  it("tells the person who marked it something else than everybody else", async () => {
    show(cashoutDetail({ status: "sent", by: "Farah" }, { sentByMe: true }));
    expect(
      await screen.findByText(/^You marked this as sent, so you make the transfer/),
    ).toBeTruthy();
    expect(screen.queryByText(/do not send this amount/)).toBeNull();
    cleanup();
    show(cashoutDetail({ status: "sent", by: "Farah" }));
    expect(
      await screen.findByText(
        /^Farah marked this as sent\. Only the person who marked it makes the transfer, so do not send/,
      ),
    ).toBeTruthy();
  });

  it("warns about a debt that is newer than the request", async () => {
    show(cashoutDetail({}, { newDebt: "300.00" }));
    expect(await screen.findByText(/^After this request ₹300\.00 of missing cash/)).toBeTruthy();
    const dialog = await press("Mark as sent");
    expect(dialog.getByText(/^After this request ₹300\.00/)).toBeTruthy();
    cleanup();
    show(cashoutDetail({ status: "paid", wasPaid: true }, { newDebt: "300.00" }));
    expect(await screen.findByText("Paid")).toBeTruthy();
    expect(screen.queryByText(/^After this request/)).toBeNull();
  });

  it("starts anew for another cash-out", async () => {
    show(cashoutDetail({}, { earlier: [cashout({ id: "cashout-2" })] }), {
      other: cashoutDetail({ id: "cashout-2", amount: "77.00" }),
    });
    const dialog = await press("Mark as sent");
    fireEvent.click(dialog.getByRole("button", { name: "Mark as sent" }));
    expect(await screen.findByText(/^Marked as sent\. Make the transfer now/)).toBeTruthy();
    const others = within(screen.getByRole("table"));
    fireEvent.click(others.getAllByRole("link")[0]!);
    expect(await screen.findByText(/^₹77\.00, asked for on/)).toBeTruthy();
    // Nobody marked this one.
    expect(screen.queryByText(/^Marked as sent/)).toBeNull();
  });

  it("links an open request only for who can open it", async () => {
    const waits = { approval: "waiting", approvalId: "r-1" } as const;
    for (const [detail, role, links] of [
      [cashoutDetail({ ...waits, mine: true }), "finance", 1],
      [cashoutDetail(waits), "finance", 0],
      [cashoutDetail(waits), "admin", 1],
      [cashoutDetail({ status: "sent" }, { failing: "r-1", failingMine: true }), "finance", 1],
      [cashoutDetail({ status: "sent" }, { failing: "r-1" }), "finance", 0],
    ] as const) {
      show(detail, { role });
      expect(await screen.findByText("Cash-out of Asha")).toBeTruthy();
      expect(screen.queryAllByRole("link", { name: "Open request" })).toHaveLength(links);
      cleanup();
    }
  });

  // 13 AC-2
  it("is marked as paid with reference and day, and says when the server refuses", async () => {
    let refuse = true;
    const page = show(cashoutDetail({ status: "sent", by: "Farah" }), {
      act: () => (refuse ? json({ detail: "This reference was used before." }, 409) : json({})),
    });
    expect(await screen.findByText(/^Farah marked this as sent/)).toBeTruthy();
    const dialog = await press("Mark as paid");
    // Only a payment to a pharmacy is typed again.
    expect(dialog.queryByLabelText("Amount that left the bank")).toBeNull();
    expect(dialog.getByText(/^Asha, ₹300\.00\. UPI id: ra•••@okaxis$/)).toBeTruthy();
    type(dialog.getByLabelText("Reference of the bank"), " UTR 1 ");
    type(dialog.getByLabelText("Day of the transfer"), "2026-12-24");
    fireEvent.click(dialog.getByRole("button", { name: "Mark as paid" }));
    expect(await dialog.findByText("This reference was used before.")).toBeTruthy();
    refuse = false;
    fireEvent.click(dialog.getByRole("button", { name: "Mark as paid" }));
    expect(await screen.findByText(/^₹300\.00 to Asha is marked as paid/)).toBeTruthy();
    expect(page.sent().at(-1)).toEqual([
      "POST /api/v1/admin/rider-cashouts/cashout-1",
      { decision: "paid", reference: "UTR 1", paidOn: "2026-12-24" },
    ]);
  });

  // 13 AC-5
  it("is rejected with a reason that the rider reads", async () => {
    const page = show(cashoutDetail());
    const dialog = await press("Reject");
    await dialog.findByRole("option", { name: "Suspected fraud" });
    type(dialog.getByLabelText("Reason"), "fraud");
    expect(dialog.getByText("The rider reads: Hand in the cash.")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Reject cash-out" }));
    expect(
      await screen.findByText("Rejected. ₹300.00 is back in the wallet of Asha."),
    ).toBeTruthy();
    expect(page.sent()).toEqual([
      [
        "POST /api/v1/admin/rider-cashouts/cashout-1",
        { decision: "rejected", reasonCode: "fraud", note: "" },
      ],
    ]);
  });

  it("goes to an admin above the limit", async () => {
    const page = show(cashoutDetail({ alone: false, amount: "6000.00" }), {
      act: () => json(receipt),
    });
    expect(await screen.findByText(/^This is more than ₹5,000 within 24 hours/)).toBeTruthy();
    const dialog = await press("Send for approval");
    expect(await dialog.findByText(/^Together/)).toBeTruthy();
    type(dialog.getByRole("textbox"), "Weekly pay");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/^"Pay a cash-out" was sent for approval/)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/rider-cashouts/cashout-1/approval", { reason: "Weekly pay" }],
    ]);
  });

  it("keeps the reason when the request for approval is refused", async () => {
    show(cashoutDetail({ alone: false }), {
      act: () => json({ detail: "The rider changed the bank details." }, 409),
    });
    const dialog = await press("Send for approval");
    type(dialog.getByRole("textbox"), "Weekly pay");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await dialog.findByText("The rider changed the bank details.")).toBeTruthy();
    expect(dialog.getByRole<HTMLTextAreaElement>("textbox").value).toBe("Weekly pay");
  });

  const asks = { approval: receipt };
  it.each([
    ["sent", null, "Transfer failed", {}, /^The transfer failed\. ₹300\.00 is back/],
    ["sent", "approved", "Send for approval", asks, /sent for approval/],
    ["sent", "amount", "Send for approval", asks, /sent for approval/],
    ["paid", "paid", "Send for approval", asks, /sent for approval/],
  ] as const)(
    "returns a %s one, second person: %s",
    async (status, why, confirm, answer, notice) => {
      const page = show(
        cashoutDetail({ status, wasPaid: status === "paid" }, { secondToFail: why }),
        { act: () => json(answer) },
      );
      const dialog = await press(status === "paid" ? "Return the money" : "Transfer failed");
      // The page says why one person is not enough.
      expect(dialog.queryAllByText(/so an admin decides this/)).toHaveLength(why ? 1 : 0);
      await dialog.findByRole("option", { name: "Suspected fraud" });
      type(dialog.getByLabelText("Reason"), "fraud");
      fireEvent.click(dialog.getByRole("button", { name: confirm }));
      expect(await screen.findByText(notice)).toBeTruthy();
      expect(page.sent()[0]![1]).toMatchObject({ decision: "failed" });
    },
  );

  it.each([
    [{ bankHold: "waiting" }, {}, /^The rider changed the bank details\./, ["Show", "Reject"]],
    [{ bankHold: "refused" }, {}, /^These bank details were refused\./, ["Show", "Reject"]],
    [
      { approval: "waiting", approvalId: "r", mine: true },
      {},
      /^An admin must/,
      ["Show", "Reject"],
    ],
    [{ approval: "approved", alone: false }, {}, "Approved", ["Mark as sent", "Reject", "Show"]],
    [{ status: "sent" }, {}, /^Somebody marked/, ["Mark as paid", "Transfer failed", "Show"]],
    [{ status: "paid", wasPaid: true }, { failing: "r" }, /^Somebody asked to return/, ["Show"]],
    [{ status: "sent" }, { failing: "r" }, /^Somebody asked to return/, ["Mark as paid", "Show"]],
    [{ status: "rejected" }, { told: "Hand it in." }, "The rider read: Hand it in.", ["Show"]],
  ] as const)("offers only the next step for %o", async (row, more, text, expected) => {
    show(
      cashoutDetail(row as Partial<CashoutDetail["cashout"]>, {
        ...more,
        steps: [{ step: "approved", at: "2026-12-24T04:00:00Z", by: "Anna" }],
        reason: "Other",
        note: "Called",
      }),
    );
    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.getByText("Other. Called")).toBeTruthy();
    expect(buttons()).toEqual(expect.arrayContaining([...expected]));
    expect(buttons().filter((name) => name !== "")).toHaveLength(expected.length);
  });

  // 13 AC-3
  it("shows who paid, with reference and day", async () => {
    show(
      cashoutDetail(
        { status: "paid", wasPaid: true, reference: "UTR 100200", paidOn: "2026-11-20" },
        { steps: [{ step: "paid", at: "2026-11-20T04:00:00Z", by: "Farah" }] },
      ),
    );
    expect(await screen.findByText("UTR 100200")).toBeTruthy();
    expect(fact("Day at the bank")).toMatch(/20 Nov 2026/);
    expect(screen.getByText("Farah", { exact: false })).toBeTruthy();
  });

  // 13 AC-6
  it("lets a reader only read", async () => {
    show(cashoutDetail({ upiId: null, name: null }), { role: "compliance" });
    expect(await screen.findByText("Cash-out of Rider")).toBeTruthy();
    expect(buttons().filter((name) => /Mark|Reject|Send|Return/.test(name!))).toEqual([]);
  });

  it("names a missing account", async () => {
    show(cashoutDetail({ status: "sent", upiId: null, payoutKind: "bank" }));
    const dialog = await press("Mark as paid");
    expect(dialog.getByText("Asha, ₹300.00. Account: not known")).toBeTruthy();
  });
});
