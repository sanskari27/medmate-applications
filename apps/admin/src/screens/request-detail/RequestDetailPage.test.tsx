import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { LOOK_EVERY } from "@/libs/hooks/useReloadAt/useReloadAt";
import type { ApprovalDetail, ApprovalRequest } from "@/libs/types/approvals";
import { file, json, openPage, reconnect, serve, totalWhy } from "../../../test-page";
import { signInAs } from "../../../test-rights";
import { RequestDetailPage } from "./RequestDetailPage";

const request: ApprovalRequest = {
  id: "request-1",
  type: "payout.pay",
  title: "Pay a pharmacy",
  state: "waiting",
  targetType: "payment",
  targetId: "pay-1",
  amount: "6000.00",
  receiverType: "pharmacy",
  receiverId: "shop-1",
  receiver: "Care Pharmacy",
  reason: "Weekly payout",
  askedById: "somebody-else",
  askedBy: "Asha",
  askedAt: "2026-12-24T04:00:00Z",
  decidedBy: null,
  decidedAt: null,
  note: null,
  singleAdmin: false,
  runsAt: null,
  expiresAt: "2026-12-27T04:00:00Z",
};
const sheet: ApprovalDetail["sheet"] = {
  facts: [{ label: "Paid to this pharmacy so far", kind: "money", value: "1200.00" }],
  changes: [],
  items: [
    {
      recordType: "order",
      recordId: "00000000-0000-4000-8000-0000000000aa",
      at: "2026-12-23T04:00:00Z",
      amount: "6000.00",
    },
  ],
  warnings: [
    { text: "The bank details changed.", at: "2026-12-22T04:00:00Z" },
    { text: "This is the first payment.", at: null },
  ],
};
const decided = { decidedBy: "Ravi", decidedAt: "2026-12-24T05:00:00Z" };

type Options = {
  role?: string;
  more?: Partial<ApprovalDetail>;
  decide?: () => Response;
  queue?: string[];
  /** The file behind bank details. */
  proof?: () => Response;
};

function show(
  row: Partial<ApprovalRequest> = {},
  {
    role = "admin",
    more = {},
    decide = () => json({}),
    queue = [],
    proof = () => file("image/png"),
  }: Options = {},
) {
  const state = { row: { ...request, ...row } };
  const calls = serve((url, sent) => {
    if (url.pathname.endsWith("/number")) return json({ value: "ravi.k@okaxis" });
    if (url.pathname.endsWith("/proof")) return proof();
    if (sent.method === "POST") return decide();
    if (url.pathname.endsWith("/approvals")) {
      return json({
        rows: queue.map((id) => ({ ...request, id, askedById: id })),
        page: 1,
        size: 25,
        total: queue.length,
      });
    }
    return json({ request: state.row, why: totalWhy, sheet, earlier: [], ...more });
  });
  const page = openPage(
    "/approvals/request-1",
    { "/approvals/:requestId": <RequestDetailPage /> },
    role,
  );
  return { ...page, state, calls, sent: () => calls.filter(([line]) => line.startsWith("POST")) };
}

/** The account that `openPage` signs in. */
function myId(role = "admin") {
  signInAs(role);
  const stored = JSON.parse(Object.values(sessionStorage)[0] as string);
  return stored.session.account.id as string;
}

const press = async (name: string) => fireEvent.click(await screen.findByRole("button", { name }));
const inDialog = async (name: string) => within(await screen.findByRole("dialog", { name }));

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("RequestDetailPage", () => {
  it("shows an admin everything needed to decide, with dated warnings", async () => {
    show({}, { more: { earlier: [{ ...request, id: "old", state: "rejected", ...decided }] } });
    expect(await screen.findByRole("heading", { name: "Pay a pharmacy" })).toBeTruthy();
    expect(screen.getByText("Weekly payout")).toBeTruthy();
    expect(screen.getByText("₹1,200.00")).toBeTruthy();
    expect(screen.getByText(/The bank details changed\. Date: .*2026/)).toBeTruthy();
    expect(screen.getByText("This is the first payment.")).toBeTruthy();
    expect(screen.getByText(/^It expires on .+ if nobody decides it\.$/)).toBeTruthy();
    expect(
      within(screen.getByRole("table", { name: "Orders in this payment" }))
        .getByRole("link")
        .getAttribute("href"),
    ).toBe("/orders/00000000-0000-4000-8000-0000000000aa");
    expect(
      within(screen.getByRole("table", { name: "Earlier requests" })).getByText("Rejected"),
    ).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Withdraw request" })).toBeNull();
    expect(screen.getByRole("link", { name: "Approvals" })).toBeTruthy();
  });

  // 01 AC-9
  it("says why it cannot be approved yet, and still lets an admin reject", async () => {
    const why =
      "You added this account less than 24 hours ago. You can approve this after 25 December 2026, 09:30.";
    show({}, { more: { held: { until: "2026-12-25T04:00:00Z", why } } });
    expect(await screen.findByText(why)).toBeTruthy();
    expect((screen.getByRole("button", { name: "Approve" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect((screen.getByRole("button", { name: "Reject" }) as HTMLButtonElement).disabled).toBe(
      false,
    );
  });

  it("shows the number of a new admin in full from the request", async () => {
    const facts = [{ label: "Mobile", kind: "number" as const, value: "••••••0001" }];
    const page = show(
      { type: "admin.create", receiver: null },
      { more: { sheet: { ...sheet, facts } } },
    );
    await press("Show mobile of the new admin");
    const dialog = await inDialog("Show mobile of the new admin?");
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Compare" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    await waitFor(() =>
      expect(page.sent()).toEqual([
        ["POST /staff/requests/request-1/phone", { reason: "Compare" }],
      ]),
    );
  });

  // fix round 1, I1
  it("shows the number of an admin who shall come back from the account", async () => {
    const facts = [{ label: "Mobile", kind: "number" as const, value: "••••••0001" }];
    const page = show(
      { type: "admin.enable", targetId: "admin-7", receiver: null },
      { more: { sheet: { ...sheet, facts } } },
    );
    await press("Show mobile of the admin");
    const dialog = await inDialog("Show mobile of the admin?");
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Compare" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    await waitFor(() =>
      expect(page.sent()).toEqual([["POST /staff/admin-7/phone", { reason: "Compare" }]]),
    );
  });

  // fix round 1, web minor 3
  it("can be approved by itself when the wait is over", async () => {
    vi.useFakeTimers({ now: Date.parse("2026-12-24T04:00:00Z"), shouldAdvanceTime: true });
    const more: Partial<ApprovalDetail> = { held: { until: "2026-12-24T05:00:00Z", why: "Wait." } };
    show({ expiresAt: "2026-12-26T04:00:00Z" }, { more });
    const approve = () => screen.getByRole("button", { name: "Approve" }) as HTMLButtonElement;
    await screen.findByText(/^Wait\./);
    expect(approve().disabled).toBe(true);
    more.held = null;
    await act(() => vi.advanceTimersByTimeAsync(3_600_000 + LOOK_EVERY));
    await waitFor(() => expect(approve().disabled).toBe(false));
  });

  // 03 AC-2
  it("says why a second person is needed, with the payments that count", async () => {
    show();
    const why = (
      await screen.findByRole("heading", { name: "Why a second person is needed" })
    ).closest("section")!;
    expect(within(why).getAllByRole("listitem")).toHaveLength(2);
    expect(why.textContent).toContain("₹3,000.00 Paid by Nia");
    expect(why.textContent).toContain("with this payment ₹9,500.00.");
    // fix round 2: the list is the one of the moment when somebody asked.
    expect(why.querySelector(`time[datetime="${request.askedAt}"]`)).toBeTruthy();
  });

  // 02 AC-6
  it("shows an account so that it can be recognised, and in full only with a reason", async () => {
    const facts = [
      { label: "UPI id", kind: "number" as const, value: "ra•••@okaxis" },
      { label: "Account number", kind: "number" as const, value: "•••• 7890" },
    ];
    const page = show(
      { type: "cashout.pay", targetId: "cashout-1" },
      { more: { sheet: { ...sheet, facts } } },
    );
    expect(await screen.findByText("ra•••@okaxis")).toBeTruthy();
    expect(screen.getByText("Ends in 7890")).toBeTruthy();
    expect(
      screen.getByRole("button", { name: "Show account number of Care Pharmacy" }),
    ).toBeTruthy();
    await press("Show UPI id of Care Pharmacy");
    const dialog = await inDialog("Show UPI id of Care Pharmacy?");
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Compare" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("ravi.k@okaxis")).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/rider-cashouts/cashout-1/number", { reason: "Compare" }],
    ]);
    cleanup();
    show({ type: "cashout.pay", receiver: null }, { more: { sheet: { ...sheet, facts } } });
    expect(await screen.findByRole("button", { name: "Show UPI id of the receiver" })).toBeTruthy();
    cleanup();
    // fix round 2: a type without a route for its number shows no button.
    show({ type: "pharmacy.other" }, { more: { sheet: { ...sheet, facts } } });
    expect(await screen.findByText("ra•••@okaxis")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /^Show/ })).toBeNull();
  });

  it("opens the pharmacy, its orders, and the number that the payment uses", async () => {
    const facts = [
      { label: "Pharmacy", kind: "pharmacy" as const, value: "Care", recordId: "shop-1" },
      { label: "Pharmacy", kind: "pharmacy" as const, value: null, recordId: "shop-2" },
      { label: "Account", kind: "number" as const, value: "•••• 9012", recordId: "bank-1" },
    ];
    const page = show(
      { type: "payout.pay", receiverId: "shop-1" },
      { more: { sheet: { ...sheet, facts } } },
    );
    expect((await screen.findByRole("link", { name: "Care" })).getAttribute("href")).toBe(
      "/payouts/shops/shop-1",
    );
    expect(screen.getByRole("link", { name: "Open pharmacy" }).getAttribute("href")).toBe(
      "/payouts/shops/shop-2",
    );
    await press("Show account of Care Pharmacy");
    const dialog = within(await screen.findByRole("dialog"));
    fireEvent.change(dialog.getByRole("textbox"), { target: { value: "Compare" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("ravi.k@okaxis")).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/shops/shop-1/bank/bank-1/number", { reason: "Compare" }],
    ]);
  });

  describe("new bank details of a pharmacy", () => {
    const bank = {
      row: { type: "pharmacy.bank", title: "Confirm the bank details", amount: null },
      more: {
        sheet: {
          ...sheet,
          items: [],
          facts: [
            { label: "Pharmacy", kind: "pharmacy" as const, value: "Care", recordId: "shop-1" },
            {
              label: "Account number",
              kind: "number" as const,
              value: "•••• 9012",
              recordId: "bank-1",
            },
            { label: "Recorded by", kind: "text" as const, value: "Asha" },
          ],
        },
      },
    };
    const none = { receiverType: null, receiverId: null, receiver: null };
    const approve = () => screen.getByRole<HTMLButtonElement>("button", { name: "Approve" });

    // 12 PAY-1 and 03 APR-6: all later money goes to this account.
    it("are approved only after a look at the proof, beside the full number", async () => {
      const page = show({ ...bank.row, ...none }, { more: bank.more });
      expect(await screen.findByText(/^Open the proof and compare it/)).toBeTruthy();
      expect(approve().disabled).toBe(true);
      await press("Show account number of the pharmacy");
      const dialog = within(await screen.findByRole("dialog"));
      fireEvent.change(dialog.getByRole("textbox"), { target: { value: "Compare" } });
      fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
      expect(await screen.findByText("ravi.k@okaxis")).toBeTruthy();
      expect(page.sent()).toEqual([
        ["POST /api/v1/admin/payouts/shops/shop-1/bank/bank-1/number", { reason: "Compare" }],
      ]);
      expect(approve().disabled).toBe(true);
      await press("Show proof");
      expect(
        await screen.findByRole("img", { name: "Proof of the bank details of Care" }),
      ).toBeTruthy();
      expect(page.calls.map(([line]) => line)).toContain(
        "GET /api/v1/admin/payouts/shops/shop-1/bank/bank-1/proof",
      );
      await waitFor(() => expect(approve().disabled).toBe(false));
      expect(screen.queryByText(/^Open the proof and compare it/)).toBeNull();
      await press("Approve");
      expect(await inDialog("Approve this request?")).toBeTruthy();
    });

    it("cannot be approved before the proof has opened, and the file can be asked for again", async () => {
      let broken = true;
      const page = show(
        { ...bank.row, ...none },
        {
          more: bank.more,
          proof: () =>
            broken ? json({ detail: "Document was not found" }, 404) : file("image/png"),
        },
      );
      const views = () => page.calls.filter(([line]) => line.endsWith("/proof")).length;
      await press("Show proof");
      expect(await screen.findByRole("alert")).toBeTruthy();
      expect(approve().disabled).toBe(true);
      expect(screen.getByRole("button", { name: "Reject" })).toBeTruthy();
      await press("Try again");
      await waitFor(() => expect(views()).toBe(2));
      expect(await screen.findByRole("alert")).toBeTruthy();
      expect(approve().disabled).toBe(true);
      broken = false;
      await press("Try again");
      expect(
        await screen.findByRole("img", { name: "Proof of the bank details of Care" }),
      ).toBeTruthy();
      await waitFor(() => expect(approve().disabled).toBe(false));
      expect(screen.queryByRole("button", { name: "Try again" })).toBeNull();
      expect(views()).toBe(3);
    });

    // The server says it, because it knows who typed the number.
    it("cannot be approved by the admin who recorded them", async () => {
      const why = "You recorded these bank details, so another admin must confirm them.";
      show({ ...bank.row, ...none }, { more: { ...bank.more, held: { until: null, why } } });
      expect(await screen.findByText(why)).toBeTruthy();
      expect(screen.queryByText(/^Open the proof and compare it/)).toBeNull();
      expect(approve().disabled).toBe(true);
    });
  });

  it("approves a payment and says that the money can be sent now", async () => {
    const page = show(
      {},
      {
        decide: () => {
          page.state.row = { ...page.state.row, state: "approved", ...decided };
          return json({});
        },
      },
    );
    await press("Approve");
    const dialog = await inDialog("Approve this request?");
    expect(
      dialog.getByText(
        "Pay a pharmacy: ₹6,000.00 to Care Pharmacy. Finance can then send the money.",
      ),
    ).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Approve request" }));
    // Nothing else waits, so the list opens. Then the same request once more.
    await vi.waitFor(() => expect(page.address()).toBe("/approvals"));
    await page.go("/approvals/request-1");
    expect(await screen.findByText(/The payment can be sent now/)).toBeTruthy();
    expect(page.sent()).toEqual([["POST /api/v1/admin/approvals/request-1/approve"]]);
    expect(screen.getByRole("link", { name: "Pharmacy payments" }).getAttribute("href")).toBe(
      "/payouts/payments/pay-1",
    );
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
    expect(screen.getByText(/Closed by Ravi on/)).toBeTruthy();
  });

  it("rejects with a reason, and opens the next request that this admin can decide", async () => {
    const mine = myId();
    const page = show({ askedBy: null, receiver: null }, { queue: [mine, "request-2"] });
    await press("Reject");
    const dialog = await inDialog("Reject this request?");
    expect(dialog.getByText(/^The person who asked reads your reason\./)).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Reject request" }));
    expect(dialog.getByText("Write the reason first.")).toBeTruthy();
    expect(page.sent()).toEqual([]);
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Wrong week" } });
    fireEvent.click(dialog.getByRole("button", { name: "Reject request" }));
    await vi.waitFor(() => expect(page.address()).toBe("/approvals/request-2"));
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/approvals/request-1/reject", { reason: "Wrong week" }],
    ]);
  });

  // 03 AC-1: the server refuses it too.
  it("offers the person who asked no approval, also an admin, but a way to withdraw", async () => {
    const page = show(
      { askedById: myId() },
      {
        decide: () => {
          page.state.row = { ...page.state.row, state: "withdrawn", ...decided };
          return json({});
        },
      },
    );
    expect(await screen.findByText(/Another admin must decide this/)).toBeTruthy();
    expect(screen.getByText(/^Asked by you on/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Reject" })).toBeNull();
    await press("Withdraw request");
    const dialog = await inDialog("Withdraw this request?");
    fireEvent.click(dialog.getByRole("button", { name: "Go back" }));
    await press("Withdraw request");
    fireEvent.click(
      (await inDialog("Withdraw this request?")).getByRole("button", { name: "Withdraw request" }),
    );
    expect(await screen.findByText("The request is withdrawn.")).toBeTruthy();
    expect(page.sent()).toEqual([["POST /api/v1/admin/approvals/request-1/withdraw"]]);
    expect(page.address()).toBe("/approvals/request-1");
  });

  // 03 AC-8 and "One admin only"
  it("says when the action of the only admin runs by itself", async () => {
    show({ askedById: myId(), runsAt: "2026-12-25T04:00:00Z", singleAdmin: true });
    expect(
      await screen.findByText(/^You are the only active admin.+runs by itself on/),
    ).toBeTruthy();
    cleanup();
    show({ runsAt: "2026-12-25T04:00:00Z", singleAdmin: true });
    expect(
      await screen.findByText(/^There was only one active admin when.+decide it now/),
    ).toBeTruthy();
    expect(screen.queryByText(/nobody else can approve/)).toBeNull();
    expect(screen.getByRole("button", { name: "Approve" })).toBeTruthy();
  });

  it("keeps a typed reason while a live fact changes, but never an approval", async () => {
    const live = { sheet: { ...sheet } };
    const page = show({}, { more: live });
    async function reload(next: Partial<ApprovalDetail["sheet"]>) {
      const loads = page.calls.length;
      live.sheet = { ...live.sheet, ...next };
      reconnect();
      await vi.waitFor(() => expect(page.calls.length).toBeGreaterThan(loads));
    }
    const cash = (value: string) => ({
      facts: [{ label: "Cash that the rider still holds", kind: "money" as const, value }],
    });
    await press("Reject");
    const typed = (await inDialog("Reject this request?")).getByRole("textbox");
    fireEvent.change(typed, { target: { value: "Wrong amount" } });
    await reload(cash("120.00"));
    expect(await screen.findByText("₹120.00")).toBeTruthy();
    expect((typed as HTMLTextAreaElement).value).toBe("Wrong amount");
    expect(screen.getByRole("dialog")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Go back" }));

    const closed = /^This changed while the question was open/;
    await press("Approve");
    await reload(cash("130.00"));
    expect(await screen.findByText(closed)).toBeTruthy();
    // Something new that the approver did not read yet.
    await press("Approve");
    expect(screen.queryByText(closed)).toBeNull();
    await reload({ warnings: [{ text: "The same account belongs to another rider.", at: null }] });
    expect(await screen.findByText(closed)).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("names the rider of a request about missing cash", async () => {
    const riderFact = (value: string | null) => ({
      sheet: {
        ...sheet,
        facts: [{ label: "Rider", kind: "rider" as const, value, recordId: "r-1" }],
      },
    });
    show({ type: "cash.shortage", receiver: null }, { more: riderFact("Farhan Ali") });
    const link = await screen.findByRole("link", { name: "Farhan Ali" });
    expect(link.getAttribute("href")).toBe("/rider-cash/r-1");
    cleanup();
    show({ type: "cash.shortage", receiver: null }, { more: riderFact(null) });
    expect(await screen.findByRole("link", { name: "Open rider" })).toBeTruthy();
  });

  it("shows new rates beside the ones of now, and why the change failed", async () => {
    const change = {
      amount: null,
      receiverType: null,
      receiverId: null,
      receiver: null,
      title: "Change the rider rates",
    };
    const more = {
      sheet: {
        facts: [],
        changes: [{ label: "Per order", kind: "money" as const, before: null, after: "30.00" }],
        items: [],
        warnings: [],
      },
    };
    const page = show(change, {
      more,
      decide: () => {
        page.state.row = {
          ...page.state.row,
          state: "failed",
          note: "This changed. Prepare it again.",
          decidedAt: decided.decidedAt,
        };
        return json({ success: false, data: null, message: "It failed", code: "X" }, 409);
      },
    });
    const table = within(await screen.findByRole("table", { name: "What changes" }));
    expect(table.getByText("₹30.00")).toBeTruthy();
    expect(table.getByRole("columnheader", { name: "Now" })).toBeTruthy();
    expect(screen.getByText("Nobody asked for this before.")).toBeTruthy();
    await press("Approve");
    const dialog = await inDialog("Approve this request?");
    expect(dialog.getByText("Change the rider rates. This happens at once.")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Approve request" }));
    // The refusal stays after the dialog is gone, because the request is closed now.
    expect(await screen.findByText("It failed")).toBeTruthy();
    const news = await screen.findByText("This changed. Prepare it again.");
    expect(news.closest('[role="alert"]')).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText(/Closed on/)).toBeTruthy();
    // The rates of today can be others by now.
    expect(screen.getByRole("columnheader", { name: "Before" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Now" })).toBeNull();
    cleanup();
    show({ ...change, state: "approved", ...decided }, { more });
    expect(await screen.findByText("Approved")).toBeTruthy();
    expect(screen.queryByText(/payment can be sent/)).toBeNull();
    cleanup();
    show({ receiver: null, askedBy: null });
    await press("Approve");
    expect(await screen.findByText(/₹6,000\.00 to this receiver\./)).toBeTruthy();
    expect(screen.getByText(/^Asked by a member of staff/)).toBeTruthy();
  });

  it("explains an expired and a withdrawn request to the person who asked", async () => {
    show({ state: "expired", decidedAt: decided.decidedAt }, { role: "finance" });
    expect(await screen.findByText(/^Nobody decided this before .*27 Dec 2026/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "My requests" })).toBeTruthy();
    expect(screen.getByText("Nothing else was asked for Care Pharmacy.")).toBeTruthy();
    cleanup();
    show({}, { role: "finance" });
    expect(await screen.findByText("Waiting")).toBeTruthy();
    expect(screen.queryByRole("button")).toBeNull();
    cleanup();
    // Finance is no admin, so "another admin" would be wrong.
    show({ askedById: myId("finance") }, { role: "finance" });
    expect(await screen.findByText(/^An admin must decide this/)).toBeTruthy();
  });

  it("says why a request did not open", async () => {
    serve(() => json({ success: false, data: null, message: "No such request", code: "X" }, 404));
    openPage("/approvals/none", { "/approvals/:requestId": <RequestDetailPage /> }, "finance");
    expect(await screen.findByText("No such request")).toBeTruthy();
    cleanup();
    openPage("/", { "/": <RequestDetailPage /> });
    expect(await screen.findByText("No such request")).toBeTruthy();
  });
});
