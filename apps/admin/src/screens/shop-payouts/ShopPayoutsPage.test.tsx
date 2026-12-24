import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Movement, ShopDetail } from "@/libs/types/payouts";
import { file, json, openPage, reasonCodes, reconnect, serve } from "../../../test-page";
import {
  account,
  bankChange,
  dueShop,
  hold,
  orderRow,
  parts,
  payment,
  shop,
  upi,
} from "../../../test-payouts";
import { RequestError } from "@/services/api";
import { payoutsService } from "@/services/payouts";
import { ShopPayoutsPage } from "./ShopPayoutsPage";

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:x");
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const receipt = { id: "r", title: "Bank", expiresAt: "2026-12-27T04:00:00Z", runsAt: null };

const movement = (more: Partial<Movement>): Movement => ({
  id: "m-1",
  at: "2026-12-10T04:00:00Z",
  kind: "order",
  orderId: "abcdef00-0000-4000-8000-000000000001",
  paymentId: null,
  parts: parts("300.00"),
  balance: "1100.00",
  reference: null,
  paidOn: null,
  reason: null,
  ...more,
});

const statement = {
  pharmacyId: "a",
  pharmacy: "Shop a",
  from: "2026-12-01",
  to: "2026-12-24",
  opening: "800.00",
  movements: [
    movement({ paymentId: "pay-1" }),
    movement({ id: "m-2", kind: "manual", reason: "Typed wrong", balance: "1050.00" }),
    movement({
      id: "m-3",
      kind: "payment",
      orderId: null,
      paymentId: "pay-1",
      reference: "UTR 1",
      parts: parts("-1050.00"),
      balance: "0.00",
    }),
    movement({ id: "m-4", kind: "payment_failed", orderId: null, paymentId: "pay-1" }),
  ],
  taxes: [
    { name: "GST TCS", amount: null },
    { name: "Income tax TDS", amount: "1.00" },
  ],
  closing: "0.00",
};

type Options = {
  role?: string;
  tab?: string;
  act?: () => Response;
  /** Why the server refuses new bank details. */
  refuse?: string;
  csv?: () => Response;
  orders?: object[];
  report?: object;
};

const text = (body = "id") => new Response(body, { headers: { "content-type": "text/csv" } });

function show(
  data: ShopDetail,
  {
    role = "finance",
    tab = "",
    act,
    refuse,
    csv = text,
    orders = [],
    report = statement,
  }: Options = {},
) {
  // `serve` reads each body as JSON, and a form is none.
  const forms: FormData[] = [];
  const calls = serve((url, request) => {
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    if (url.pathname.endsWith("/export")) return csv();
    if (url.pathname.endsWith("/proof")) return file("image/png");
    if (request.method === "POST") return act?.() ?? json(null);
    if (url.pathname.endsWith("/orders")) {
      return json({ rows: orders, page: 1, size: 25, total: orders.length });
    }
    return json(url.pathname.endsWith("/statement") ? report : data);
  });
  vi.spyOn(payoutsService, "recordBank").mockImplementation(async (_id, body) => {
    forms.push(body);
    if (refuse) throw new RequestError(409, refuse);
    return null;
  });
  const page = openPage(
    `/payouts/shops/a${tab && `?tab=${tab}`}`,
    { "/payouts/shops/:pharmacyId": <ShopPayoutsPage /> },
    role,
  );
  return { ...page, calls, forms, sent: () => calls.filter(([line]) => line.startsWith("POST")) };
}

async function press(name: string | RegExp) {
  fireEvent.click(await screen.findByRole("button", { name }));
  return within(await screen.findByRole("dialog"));
}

const type = (field: HTMLElement, value: string) => fireEvent.change(field, { target: { value } });

describe("the money of one pharmacy", () => {
  it("shows what is open, the payments on their way and the holds", async () => {
    show(
      shop({
        live: [payment({ status: "sent" })],
        balance: "-15.00",
        locked: true,
        // On hold, so nothing is payable, and 5 rupees still wait.
        due: dueShop("a", {
          toPay: "0.00",
          held: "-20.00",
          waiting: "5.00",
          owesSince: "2026-12-01T04:00:00Z",
          owes: "15.00",
        }),
        holds: [
          hold({
            payoutId: null,
            orderId: null,
            source: "lock",
            reason: "The pharmacy was locked",
          }),
          hold({ id: "h-2", request: "r", setBy: null }),
          hold({
            id: "h-3",
            releasedAt: "2026-12-21T04:00:00Z",
            releasedBy: "Ravi",
            releaseReason: "Settled",
          }),
          hold({ id: "h-4", releasedAt: "2026-12-21T04:00:00Z" }),
        ],
      }),
      { role: "admin" },
    );
    expect(await screen.findByText(/owes MedMate ₹15\.00 since/)).toBeTruthy();
    expect(screen.getByText("This pharmacy owes MedMate")).toBeTruthy();
    expect(screen.queryByText("MedMate owes this pharmacy")).toBeNull();
    expect(screen.getByText(/^This pharmacy is on hold/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Shop a" }).getAttribute("href")).toBe(
      "/payouts/payments/pay-1",
    );
    expect(screen.getByRole("link", { name: "All payments" }).getAttribute("href")).toBe(
      "/payouts/payments?pharmacyId=a",
    );
    expect(screen.getByText("Settled")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open request" }).getAttribute("href")).toBe(
      "/approvals/r",
    );
    // The server refuses it while the pharmacy is locked.
    expect(screen.getByText("Unlock the pharmacy first")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /^Release hold: The whole/ })).toBeNull();
    // A block and a hold by finance are two holds.
    expect(screen.getByRole("button", { name: "Put pharmacy on hold" })).toBeTruthy();
  });

  it("does not call an amount below zero payable", async () => {
    show(
      shop({
        balance: "-150.00",
        due: dueShop("a", {
          toPay: "-200.00",
          waiting: "50.00",
          owesSince: "2026-12-01T04:00:00Z",
          owes: "150.00",
        }),
      }),
    );
    expect(await screen.findByText("Must be covered first")).toBeTruthy();
    expect(screen.queryByText("Can be paid now")).toBeNull();
    expect(screen.getByText("-₹200.00")).toBeTruthy();
    cleanup();
    show(shop());
    expect(await screen.findByText("Can be paid now")).toBeTruthy();
    expect(screen.getByText("₹1,150.00")).toBeTruthy();
    cleanup();
    show(shop({ due: dueShop("a", { bank: "waiting" }) }));
    expect(await screen.findByText("Waits for bank details")).toBeTruthy();
    expect(screen.queryByText("Can be paid now")).toBeNull();
  });

  // The person who asked reads the state. Only an admin can open the request.
  it("shows no words for a link that finance cannot use", async () => {
    show(shop({ holds: [hold({ request: "r" })] }));
    expect(await screen.findByText(/^Waits for an admin\./)).toBeTruthy();
    expect(screen.queryByText("Open request")).toBeNull();
  });

  it("lets an admin replace a hold that one person can release", async () => {
    const weak = hold({ payoutId: null, orderId: null });
    show(shop({ holds: [weak] }), { role: "admin" });
    const dialog = await press("Put pharmacy on hold");
    expect(dialog.getByText(/^It is on hold already, but one person can release/)).toBeTruthy();
    cleanup();
    for (const [role, open] of [
      ["finance", weak],
      ["admin", { ...weak, strict: true }],
    ] as const) {
      show(shop({ holds: [open] }), { role });
      expect(await screen.findByText(/^This pharmacy is on hold/)).toBeTruthy();
      expect(screen.queryByRole("button", { name: "Put pharmacy on hold" })).toBeNull();
      cleanup();
    }
  });

  it("says that nothing is open, and lets a reader change nothing", async () => {
    show(shop({ due: null, holds: [hold()], balance: "0.00" }), { role: "compliance" });
    expect(await screen.findByText("No payment is open.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /hold/ })).toBeNull();
    expect(screen.getByRole("link", { name: "Open pharmacy" }).getAttribute("href")).toBe(
      "/pharmacies/a",
    );
  });

  // 12 PAY-6 and PAY-7
  it("puts the whole pharmacy on hold", async () => {
    const page = show(shop());
    expect(await screen.findByText("Nothing was put on hold.")).toBeTruthy();
    const dialog = await press("Put pharmacy on hold");
    await dialog.findByRole("option", { name: "Suspected fraud" });
    type(dialog.getByLabelText("Reason"), "fraud");
    fireEvent.click(dialog.getByRole("button", { name: "Put on hold" }));
    expect(await screen.findByText("Shop a is on hold.")).toBeTruthy();
    expect(page.sent()).toEqual([
      [
        "POST /api/v1/admin/payouts/shops/a/holds",
        { payoutId: null, reasonCode: "fraud", note: "" },
      ],
    ]);
  });

  it.each([
    [false, "Release hold", null, "The hold is released."],
    [true, "Send for approval", receipt, /was sent for approval/],
  ])("releases a hold, strict: %s", async (strict, confirm, answer, notice) => {
    const whole = hold({ payoutId: null, orderId: null, strict });
    const page = show(shop({ holds: [whole] }), { act: () => json(answer) });
    const dialog = await press(/^Release hold: The whole pharmacy/);
    expect(screen.queryByRole("button", { name: "Put pharmacy on hold" })).toBeNull();
    type(dialog.getByLabelText("Reason"), "Settled");
    fireEvent.click(dialog.getByRole("button", { name: confirm }));
    expect(await screen.findByText(notice)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/payouts/holds/hold-1/release", { reason: "Settled" }],
    ]);
  });
});

describe("the bank details of a pharmacy", () => {
  // 12 PAY-1: with proof, and the number stays out of the store and out of every address.
  it("records an account with its proof", async () => {
    const page = show(shop({ bank: [], due: null }), { tab: "bank" });
    expect(await screen.findByText(/^Bank details missing\. Record them/)).toBeTruthy();
    const dialog = await press("Record bank details");
    const save = dialog.getByRole("button", { name: "Record bank details" });
    type(dialog.getByLabelText("Account holder"), " Shop A ");
    type(dialog.getByLabelText("Account number"), "123456789012");
    type(dialog.getByLabelText("IFSC"), "HDFC0001234");
    fireEvent.click(save);
    expect(await dialog.findByText("Add the proof file.")).toBeTruthy();
    const proof = dialog.getByLabelText("Proof");
    const large = new File(["x"], "c.png", { type: "image/png" });
    Object.defineProperty(large, "size", { value: 7 * 1024 * 1024 });
    fireEvent.change(proof, { target: { files: [large] } });
    fireEvent.click(save);
    expect(await dialog.findByText("The file can be up to 6 MB.")).toBeTruthy();
    fireEvent.change(proof, { target: { files: [] } });
    fireEvent.change(proof, { target: { files: [new File(["x"], "c.png")] } });
    fireEvent.click(save);
    expect(await screen.findByText(/recorded and on hold\. Call the owner now/)).toBeTruthy();
    const fields = Object.fromEntries(page.forms[0]!.entries());
    expect(fields).toMatchObject({
      kind: "bank",
      holder: "Shop A",
      number: "123456789012",
      ifsc: "HDFC0001234",
    });
    expect(page.address()).toBe("/payouts/shops/a?tab=bank");
    expect(JSON.stringify(page.store.getState())).not.toContain("123456789012");
  });

  it("records a UPI id, and keeps the form after a refusal", async () => {
    const page = show(shop(), {
      tab: "bank",
      refuse: "These details are in use already.",
    });
    const dialog = await press("Record bank details");
    type(dialog.getByLabelText("Pay to"), "upi");
    expect(dialog.queryByLabelText("IFSC")).toBeNull();
    type(dialog.getByLabelText("UPI id"), "shop@okaxis");
    fireEvent.change(dialog.getByLabelText("Proof"), {
      target: { files: [new File(["x"], "c.png")] },
    });
    fireEvent.click(dialog.getByRole("button", { name: "Record bank details" }));
    expect(await dialog.findByText(/in use already/)).toBeTruthy();
    expect([...page.forms[0]!.keys()].sort()).toEqual(["kind", "number", "proof"]);
  });

  // 03 APR-6 and APR-7: the phone number is the one from before the change.
  it.each([
    ["Confirm bank details", "Send for approval", "confirm", receipt, /was sent for approval/, 1],
    ["Refuse bank details", "Refuse bank details", "refuse", null, /are refused/, 1],
    ["Refuse bank details", "Refuse bank details", "refuse", null, /are refused/, 0],
  ] as const)("%s after the call", async (button, confirm, path, answer, notice, used) => {
    const bank = [bankChange({ state: "waiting", account: upi }), bankChange()];
    const page = show(shop({ bank: used ? bank : bank.slice(0, 1) }), {
      tab: "bank",
      act: () => json(answer),
    });
    expect(await screen.findByText("+919800011122")).toBeTruthy();
    const dialog = await press(button);
    expect(
      dialog.getByText(
        path === "confirm"
          ? /said on \+919800011122 that UPI sh•••@okaxis is right/
          : used
            ? /The details in use stay/
            : /then has no bank details/,
      ),
    ).toBeTruthy();
    type(dialog.getByLabelText("Result of the call"), "Called at 14:30");
    fireEvent.click(dialog.getByRole("button", { name: confirm }));
    expect(await screen.findByText(notice)).toBeTruthy();
    expect(page.sent()).toEqual([
      [`POST /api/v1/admin/payouts/shops/a/bank/bank-2/${path}`, { reason: "Called at 14:30" }],
    ]);
  });

  it("works without a stored phone number", async () => {
    show(shop({ bank: [bankChange({ state: "waiting", phone: null, recordedBy: null })] }), {
      tab: "bank",
    });
    expect(await screen.findByText("no stored number")).toBeTruthy();
    expect((await press("Confirm bank details")).getByText(/said on the phone that/)).toBeTruthy();
  });

  it("waits for the admin after the call, and lists the earlier details", async () => {
    const page = show(
      shop({
        bank: [
          bankChange({ state: "waiting", account: upi, request: "r" }),
          bankChange(),
          bankChange({ state: "refused", account: { ...account, id: "b-3" }, recordedBy: null }),
          bankChange({ state: "replaced", account: { ...account, id: "b-4" } }),
        ],
      }),
      { tab: "bank", role: "admin" },
    );
    expect((await screen.findByRole("link", { name: "Open request" })).getAttribute("href")).toBe(
      "/approvals/r",
    );
    expect(screen.queryByRole("button", { name: "Confirm bank details" })).toBeNull();
    const old = within(screen.getByRole("table", { name: "Earlier bank details" }));
    expect(old.getByText("Refused")).toBeTruthy();
    expect(old.getByText("Replaced before the call")).toBeTruthy();
    // The server writes down each view, so the proof loads only on a press.
    expect(page.calls.some(([line]) => line.endsWith("/proof"))).toBe(false);
    fireEvent.click(screen.getAllByRole("button", { name: "Show proof" })[0]!);
    expect(await screen.findByRole("img", { name: /^Proof of the bank details/ })).toBeTruthy();
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/admin/payouts/shops/a/bank/bank-2/proof"]);
  });

  // Somebody must never compare the proof of one account with the number of another one.
  it("does not keep the open proof for details that replace the ones on the page", async () => {
    const data = shop({ bank: [bankChange({ state: "waiting" })] });
    const page = show(data, { tab: "bank" });
    fireEvent.click(await screen.findByRole("button", { name: "Show proof" }));
    expect(await screen.findByRole("img", { name: /^Proof of the bank details/ })).toBeTruthy();
    data.bank = [bankChange({ state: "waiting", account: upi })];
    reconnect();
    expect(await screen.findByRole("button", { name: "Show proof" })).toBeTruthy();
    expect(screen.queryByRole("img", { name: /^Proof of the bank details/ })).toBeNull();
    expect(page.calls.filter(([line]) => line.endsWith("/proof"))).toHaveLength(1);
  });

  it("only shows them to a reader", async () => {
    show(shop({ bank: [bankChange({ state: "waiting" }), bankChange({ account: upi })] }), {
      tab: "bank",
      role: "compliance",
    });
    expect(await screen.findByText("Bank details in use")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /(Record|Confirm|Refuse) bank/ })).toBeNull();
  });
});

describe("the orders of a pharmacy", () => {
  it("shows the state of each order, and exports the same list", async () => {
    const page = show(shop(), {
      tab: "orders",
      orders: [
        orderRow({ state: "waiting" }),
        orderRow({ id: "p-2", state: "paid", paymentId: "pay-1", later: "-15.00" }),
      ],
    });
    expect(await screen.findByText(/^Can be paid from 17 Dec 2026/)).toBeTruthy();
    expect(screen.getByText("-₹15.00 is settled in another payment")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open payment" })).toBeTruthy();
    expect(screen.getAllByRole("link", { name: "ABCDEF" })[0]!.getAttribute("href")).toBe(
      "/payouts/shops/a/orders/payout-1",
    );
    type(screen.getByLabelText("Status"), "due");
    expect(
      within(screen.getByLabelText("Status"))
        .getAllByRole("option")
        .map((option) => option.textContent),
    ).toEqual(["Any status", "Can be paid or waits", "Not paid", "Paid"]);
    type(screen.getByLabelText("From"), "2026-12-01");
    await waitFor(() =>
      expect(page.address()).toBe("/payouts/shops/a?tab=orders&status=due&from=2026-12-01"),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(page.calls.at(-1)).toEqual([
      "GET /api/v1/admin/payouts/export?pharmacyId=a&status=due&from=2026-12-01",
    ]);
  });

  it("says when the file cannot be made", async () => {
    for (const tab of ["orders", "statement"]) {
      show(shop(), { tab, csv: () => json({ detail: "x" }, 500) });
      fireEvent.click(await screen.findByRole("button", { name: "Export CSV" }));
      expect((await screen.findByRole("alert")).textContent).toBeTruthy();
      cleanup();
    }
  });
});

describe("the statement of a pharmacy", () => {
  // 12, "Screens and data": opening balance, movements, closing balance, print and CSV.
  it("shows every movement with the balance after it", async () => {
    const print = vi.fn();
    vi.stubGlobal("print", print);
    const page = show(shop(), { tab: "statement" });
    const table = within(await screen.findByRole("table", { name: "Movements" }));
    expect(screen.getByText("Statement of Shop a, 01 Dec 2026 to 24 Dec 2026")).toBeTruthy();
    expect(table.getByText("Typed wrong")).toBeTruthy();
    expect(table.getByText("-₹1,050.00")).toBeTruthy();
    expect(table.getByRole("link", { name: "UTR 1" }).getAttribute("href")).toBe(
      "/payouts/payments/pay-1",
    );
    // An order in a payment is one link, to the order.
    expect(within(table.getAllByRole("row")[1]!).getAllByRole("link")).toHaveLength(1);
    expect(screen.getByText("Not calculated")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print" }));
    expect(print).toHaveBeenCalled();
    type(screen.getByLabelText("From"), "2026-11-01");
    await waitFor(() => expect(page.calls.at(-1)![0]).toContain("/statement?from=2026-11-01"));
    fireEvent.click(await screen.findByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(page.calls.at(-1)).toEqual([
      "GET /api/v1/admin/payouts/shops/a/statement/export?from=2026-11-01",
    ]);
  });

  it("says that nothing moved", async () => {
    show(shop(), { tab: "statement", report: { ...statement, movements: [] } });
    expect(await screen.findByText("Nothing moved in this period.")).toBeTruthy();
  });
});
