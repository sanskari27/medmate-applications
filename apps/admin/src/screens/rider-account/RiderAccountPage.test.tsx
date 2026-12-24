import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { CashAccount } from "@/libs/types/riderCash";
import { riderCashService } from "@/services/riderCash";
import { cashAccount, cashLine, cashout, riderStatement } from "../../../test-cash";
import { file, json, openPage, reasonCodes, serve } from "../../../test-page";
import { RiderAccountPage } from "./RiderAccountPage";

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:x");
  URL.revokeObjectURL = vi.fn();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const receipt = {
  id: "r",
  title: "Record missing cash of a rider",
  expiresAt: "2026-12-27T04:00:00Z",
  runsAt: null,
};

function show(
  first: CashAccount,
  {
    role = "finance",
    search = "",
    act,
    after = first,
    day = riderStatement(),
  }: {
    role?: string;
    search?: string;
    act?: () => Response;
    after?: CashAccount;
    day?: object;
  } = {},
) {
  const state = { data: first };
  const calls = serve((url, sent) => {
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    if (url.pathname.endsWith("/photo")) return file("image/png");
    if (url.pathname.endsWith("/statement")) return json(day);
    if (sent.method === "POST") {
      const answer = act?.() ?? json(null);
      if (answer.ok) state.data = after;
      return answer;
    }
    return json(state.data);
  });
  // `serve` reads each body as JSON, and a form is none.
  const forms: [string, string, string, Record<string, unknown>][] = [];
  vi.spyOn(riderCashService, "handIn").mockImplementation(async (id, what, key, form) => {
    forms.push([id, what, key, Object.fromEntries(form.entries())]);
    state.data = after;
    return {
      accountId: id,
      entryId: "e",
      receipt: "BBBBBBBB",
      amount: form.get("amount") as string,
      held: after.rider.held,
      owed: after.rider.owed,
    };
  });
  const page = openPage(
    `/rider-cash/rider-1${search}`,
    { "/rider-cash/:accountId": <RiderAccountPage /> },
    role,
  );
  return { ...page, calls, forms, state, sent: () => calls.filter(([line]) => /^POST/.test(line)) };
}

async function press(name: string | RegExp) {
  fireEvent.click(await screen.findByRole("button", { name }));
  return within(await screen.findByRole("dialog"));
}

const type = (field: HTMLElement, value: string) => fireEvent.change(field, { target: { value } });

describe("the cash of one rider", () => {
  // 13 AC-4: both entries stay visible, with the running balance.
  it("lists every entry with both sums after it", async () => {
    show(
      cashAccount({ late: true }, [
        cashLine({
          id: "bbbbbbbb-1",
          receipt: "BBBBBBBB",
          kind: "correction",
          method: null,
          amount: "4050.00",
          heldAfter: "7500.00",
          correctsId: "aaaaaaaa-0000-4000-8000-000000000001",
          reason: "The amount was typed wrong",
          note: "One zero",
          approvalId: "req-1",
        }),
        cashLine({ left: "450.00", method: "upi", reference: "UPI 77" }),
        cashLine({
          id: "c",
          receipt: "CCCCCCCC",
          kind: "shortage",
          method: null,
          amount: "-200.00",
          owed: "200.00",
          left: "0.00",
          note: "Lost bag",
        }),
        cashLine({
          id: "d",
          receipt: "DDDDDDDD",
          kind: "collected",
          method: null,
          amount: "8150.00",
          left: null,
          orderId: "abcdef00-0000-4000-8000-000000000001",
        }),
      ]),
      { role: "admin" },
    );
    const table = within(await screen.findByRole("table"));
    expect(table.getByText("Receipt BBBBBBBB corrects AAAAAAAA, by Farah")).toBeTruthy();
    expect(table.getByText("The amount was typed wrong. One zero")).toBeTruthy();
    expect(table.getByText("+₹4,050.00")).toBeTruthy();
    expect(table.getByText("₹7,500.00")).toBeTruthy();
    expect(table.getByText("Deposit by UPI")).toBeTruthy();
    expect(table.getByText("Receipt AAAAAAAA, reference UPI 77, by Farah")).toBeTruthy();
    expect(table.getByText("Missing cash")).toBeTruthy();
    expect(table.getByRole("link", { name: "ABCDEF" }).getAttribute("href")).toMatch(/^\/orders\//);
    expect(table.getByRole("link", { name: "Open request" }).getAttribute("href")).toBe(
      "/approvals/req-1",
    );
    expect(table.getAllByRole("button").map((item) => item.getAttribute("aria-label"))).toEqual([
      "Correct receipt BBBBBBBB",
      "Correct receipt AAAAAAAA",
    ]);
    expect(screen.getByText(/^The oldest cash that was not handed in is from/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open rider" }).getAttribute("href")).toBe(
      "/riders/rider-1",
    );
  });

  // 13 AC-1
  it("records a deposit and shows the receipt", async () => {
    const page = show(cashAccount(), {
      after: cashAccount({ held: "0.00", oldestAt: null, lastDepositAt: "2026-12-24T05:00:00Z" }),
    });
    const dialog = await press("Record deposit");
    fireEvent.click(dialog.getByRole("button", { name: "Record deposit" }));
    expect(await dialog.findByText("Enter an amount in rupees")).toBeTruthy();
    type(dialog.getByLabelText("Amount"), "3450.01");
    fireEvent.click(dialog.getByRole("button", { name: "Record deposit" }));
    expect(await dialog.findByText("Amount is more than the cash the rider holds")).toBeTruthy();
    type(dialog.getByLabelText("Amount"), "3450");
    expect(dialog.getByText("₹0.00")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Record deposit" }));
    expect(
      await screen.findByText(
        "Receipt BBBBBBBB: ₹3,450 from Asha is recorded. The rider holds ₹0.00 now.",
      ),
    ).toBeTruthy();
    expect(page.forms).toEqual([
      ["rider-1", "deposits", expect.any(String), { amount: "3450", method: "cash" }],
    ]);
    expect(screen.queryByRole("button", { name: "Record deposit" })).toBeNull();
  });

  it("needs the reference of a transfer, and takes a photo", async () => {
    const page = show(cashAccount());
    const dialog = await press("Record deposit");
    const save = dialog.getByRole("button", { name: "Record deposit" });
    type(dialog.getByLabelText("Amount"), "100");
    type(dialog.getByLabelText("How the money came"), "bank");
    fireEvent.click(save);
    expect(await dialog.findByText("Type the reference of the transfer.")).toBeTruthy();
    type(dialog.getByLabelText("Reference of the transfer"), " UTR 9 ");
    const large = new File(["x"], "big.png", { type: "image/png" });
    Object.defineProperty(large, "size", { value: 7 * 1024 * 1024 });
    const photo = dialog.getByLabelText("Photo of the slip (not needed)");
    fireEvent.change(photo, { target: { files: [large] } });
    fireEvent.click(save);
    expect(await dialog.findByText("The photo can be up to 6 MB.")).toBeTruthy();
    fireEvent.change(photo, { target: { files: [] } });
    fireEvent.change(photo, { target: { files: [new File(["x"], "slip.png")] } });
    fireEvent.click(save);
    await vi.waitFor(() => expect(page.forms).toHaveLength(1));
    expect(page.forms[0]![3]).toMatchObject({
      amount: "100",
      method: "bank",
      reference: "UTR 9",
      photo: expect.any(File),
    });
    // The page address and the store hold no reference that was only typed.
    expect(page.address()).toBe("/rider-cash/rider-1");
  });

  it("keeps the key of the form for a second try", async () => {
    const page = show(cashAccount());
    vi.mocked(riderCashService.handIn).mockImplementationOnce(async (id, what, key, form) => {
      page.forms.push([id, what, key, Object.fromEntries(form.entries())]);
      throw new Error("offline");
    });
    const dialog = await press("Record deposit");
    type(dialog.getByLabelText("Amount"), "100");
    fireEvent.click(dialog.getByRole("button", { name: "Record deposit" }));
    expect(await dialog.findByText(/^No answer came/)).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Record deposit" }));
    await vi.waitFor(() => expect(page.forms).toHaveLength(2));
    expect(page.forms[0]![2]).toBe(page.forms[1]![2]);
  });

  // The server keeps one entry for one key. With the key of the last form nothing would be saved,
  // and the answer would still look like a receipt.
  it.each(["deposit", "repayment", "correction"] as const)(
    "has a new key for each opened form of a %s",
    async (what) => {
      const owes = { owed: "3000.00" };
      const page = show(cashAccount(owes), { after: cashAccount(owes) });
      const correct = vi.spyOn(riderCashService, "correct").mockResolvedValue(null);
      const keys: string[] = [];
      for (let at = 1; at <= 3; at++) {
        if (what === "correction") {
          const dialog = await press("Correct receipt AAAAAAAA");
          await dialog.findByRole("option", { name: "Suspected fraud" });
          type(dialog.getByLabelText("Reason"), "fraud");
          type(dialog.getByLabelText("Amount to take back"), "10");
          fireEvent.click(dialog.getByRole("button", { name: "Record correction" }));
        } else {
          const dialog = await press(`Record ${what}`);
          type(dialog.getByLabelText("Amount"), "10");
          fireEvent.click(dialog.getByRole("button", { name: `Record ${what}` }));
        }
        await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        keys.push(what === "correction" ? correct.mock.calls[at - 1]![2] : page.forms[at - 1]![2]);
      }
      expect(new Set(keys).size).toBe(3);
    },
  );

  it("keeps the key of a correction for a second try", async () => {
    show(cashAccount());
    const correct = vi
      .spyOn(riderCashService, "correct")
      .mockRejectedValueOnce(new Error("offline"))
      .mockResolvedValue(null);
    const dialog = await press("Correct receipt AAAAAAAA");
    await dialog.findByRole("option", { name: "Suspected fraud" });
    type(dialog.getByLabelText("Reason"), "fraud");
    type(dialog.getByLabelText("Amount to take back"), "10");
    fireEvent.click(dialog.getByRole("button", { name: "Record correction" }));
    expect(await dialog.findByText(/^No answer came/)).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Record correction" }));
    expect(await screen.findByText("₹10 of receipt AAAAAAAA is taken back.")).toBeTruthy();
    expect(correct.mock.calls[0]![2]).toBe(correct.mock.calls[1]![2]);
  });

  // Missing cash has no key. The server refuses a second request while one waits, and the page
  // shows the first one.
  it("shows missing cash that waits after a lost answer", async () => {
    const page = show(cashAccount(), {
      act: () => {
        page.state.data = cashAccount({}, undefined, {
          waiting: [{ id: "req-9", kind: "shortage", amount: "200.00", mine: true }],
        });
        throw new Error("offline");
      },
    });
    const dialog = await press("Record missing cash");
    type(dialog.getByLabelText("What happened"), "Lost bag");
    type(dialog.getByLabelText("Missing amount"), "200");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/^Missing cash of ₹200\.00 waits for an admin\./)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open request" }).getAttribute("href")).toBe(
      "/approvals/req-9",
    );
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(page.sent()).toHaveLength(1);
  });

  it("shows a correction that waits, and links it only for who can open it", async () => {
    show(
      cashAccount({}, undefined, {
        waiting: [{ id: "req-9", kind: "correction", amount: "7000.00", mine: false }],
      }),
    );
    expect(
      await screen.findByText(/^A correction of ₹7,000\.00 waits for an admin\./),
    ).toBeTruthy();
    expect(screen.queryByText("Open request")).toBeNull();
  });

  it("links the request of an entry for the person who asked", async () => {
    show(cashAccount({}, [cashLine({ approvalId: "req-1", mine: true })]));
    expect((await screen.findByRole("link", { name: "Open request" })).getAttribute("href")).toBe(
      "/approvals/req-1",
    );
    cleanup();
    show(cashAccount({}, [cashLine({ approvalId: "req-1" })]));
    expect(await screen.findByRole("table")).toBeTruthy();
    expect(screen.queryByText("Open request")).toBeNull();
  });

  it("shows the two columns about a debt only when there was one", async () => {
    show(cashAccount());
    expect(await screen.findByRole("columnheader", { name: "Holds after" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Owes after" })).toBeNull();
    cleanup();
    show(cashAccount({ owed: "10.00" }, [cashLine({ owedAfter: "10.00" })]));
    expect(await screen.findByRole("columnheader", { name: "Owes after" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Debt" })).toBeTruthy();
  });

  it("names the phone, because two riders can have one name", async () => {
    show(cashAccount());
    expect((await press("Record deposit")).getByText("+919800000001")).toBeTruthy();
    cleanup();
    show(cashAccount({ name: null }));
    const dialog = await press("Record deposit");
    expect(dialog.getByText(/^Record a deposit from \+919800000001\?/)).toBeTruthy();
    expect(dialog.queryByText("Phone of the rider:", { exact: false })).toBeNull();
  });

  // 13, failure case 1
  it("warns about a repayment of a minute ago", async () => {
    const now = new Date(Date.now() - 2 * 60_000).toISOString();
    show(
      cashAccount({ owed: "300.00", lastRepaymentAt: now }, [
        cashLine({ at: now, kind: "repaid", amount: "0.00", owed: "-100.00" }),
      ]),
    );
    const dialog = await press("Record repayment");
    expect(dialog.getByText(/^A repayment of ₹100\.00 was recorded 2 min ago\./)).toBeTruthy();
  });

  it("warns about a deposit of a minute ago", async () => {
    const now = new Date(Date.now() - 2 * 60_000).toISOString();
    show(cashAccount({ lastDepositAt: now }, [cashLine({ at: now, amount: "-3450.00" })]));
    const dialog = await press("Record deposit");
    expect(
      dialog.getByText(/^A deposit of ₹3,450\.00 was recorded 2 min ago\. Record another one only/),
    ).toBeTruthy();
  });

  it("closes the form when somebody else recorded a deposit in the meantime", async () => {
    const page = show(cashAccount());
    await screen.findByRole("button", { name: "Record deposit" });
    page.state.data = cashAccount({ lastDepositAt: new Date().toISOString() });
    fireEvent.click(screen.getByRole("button", { name: "Record deposit" }));
    expect(
      await screen.findByText("This changed while the question was open, so check it again."),
    ).toBeTruthy();
    // A new collection does not close it. The page loads again when the form opens.
    page.state.data = cashAccount(
      { held: "9000.00", lastDepositAt: page.state.data.rider.lastDepositAt },
      [cashLine({ id: "new", kind: "collected", amount: "5550.00", left: null }), cashLine()],
    );
    const dialog = await press("Record deposit");
    type(dialog.getByLabelText("Amount"), "10");
    expect(await dialog.findByText(/^Asha holds ₹9,000\.00\./)).toBeTruthy();
    expect(screen.getByRole("dialog")).toBeTruthy();
    expect(dialog.getByLabelText<HTMLInputElement>("Amount").value).toBe("10");
  });

  // 13 AC-11
  it("records a repayment of the debt", async () => {
    const page = show(cashAccount({ owed: "3000.00" }), {
      after: cashAccount({ owed: "2000.00" }),
    });
    const dialog = await press("Record repayment");
    type(dialog.getByLabelText("Amount"), "3001");
    fireEvent.click(dialog.getByRole("button", { name: "Record repayment" }));
    expect(await dialog.findByText("Amount is more than the rider owes")).toBeTruthy();
    type(dialog.getByLabelText("Amount"), "1000.00");
    fireEvent.click(dialog.getByRole("button", { name: "Record repayment" }));
    expect(
      await screen.findByText(
        "Receipt BBBBBBBB: ₹1,000.00 from Asha is recorded. The rider holds ₹3,450.00 and owes ₹2,000.00 now.",
      ),
    ).toBeTruthy();
    expect(page.forms[0]![1]).toBe("repayments");
    expect(screen.getByText("Owes money")).toBeTruthy();
  });

  it.each([
    [null, "₹4,050 of receipt AAAAAAAA is taken back."],
    [receipt, /was sent for approval/],
  ])("corrects an entry, with the answer %s", async (answer, notice) => {
    const page = show(cashAccount(), { act: () => json(answer) });
    const dialog = await press("Correct receipt AAAAAAAA");
    await dialog.findByRole("option", { name: "Suspected fraud" });
    type(dialog.getByLabelText("Reason"), "fraud");
    type(dialog.getByLabelText("Amount to take back"), "4501");
    fireEvent.click(dialog.getByRole("button", { name: "Record correction" }));
    expect(
      await dialog.findByText("You can take back at most ₹4,500.00 of this entry."),
    ).toBeTruthy();
    type(dialog.getByLabelText("Amount to take back"), "4050");
    expect(dialog.getByText("₹450.00")).toBeTruthy();
    expect(dialog.getByText("₹7,500.00").parentElement!.textContent).toBe(
      "₹450.00 of this entry stays. Asha then holds ₹7,500.00 and owes ₹0.00.",
    );
    fireEvent.click(dialog.getByRole("button", { name: "Record correction" }));
    expect(await screen.findByText(notice)).toBeTruthy();
    expect(page.sent()).toEqual([
      [
        "POST /api/v1/admin/riders/rider-1/cash/aaaaaaaa-0000-4000-8000-000000000001/corrections",
        { amount: "4050", reasonCode: "fraud", note: "" },
      ],
    ]);
  });

  // 13 AC-9: it is only asked for here.
  it("asks a second person about missing cash", async () => {
    const page = show(cashAccount(), { act: () => json(receipt) });
    const dialog = await press("Record missing cash");
    type(dialog.getByLabelText("What happened"), "Lost bag");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await dialog.findByText("Enter an amount in rupees")).toBeTruthy();
    type(dialog.getByLabelText("Missing amount"), " 200 ");
    fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/was sent for approval/)).toBeTruthy();
    expect(page.sent()).toEqual([
      ["POST /api/v1/admin/riders/rider-1/cash-shortages", { amount: "200", reason: "Lost bag" }],
    ]);
  });

  it("opens the photo of a receipt only on a press", async () => {
    const page = show(cashAccount({}, [cashLine({ photo: true })]));
    const button = await screen.findByRole("button", { name: "Show photo of receipt AAAAAAAA" });
    expect(page.calls.some(([line]) => line.endsWith("/photo"))).toBe(false);
    fireEvent.click(button);
    expect(await screen.findByRole("img", { name: "Photo of receipt AAAAAAAA" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("offers a repayment, but no deposit, for a rider who only owes money", async () => {
    show(cashAccount({ held: "0.00", oldestAt: null, owed: "200.00" }));
    expect(await screen.findByRole("button", { name: "Record repayment" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Record (deposit|missing cash)/ })).toBeNull();
  });

  // 13 AC-6
  it("lets a reader change nothing", async () => {
    show(cashAccount({ owed: "10.00", lastDepositAt: "2026-12-20T04:00:00Z" }), {
      role: "compliance",
    });
    expect(await screen.findByRole("table")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Record|Correct/ })).toBeNull();
  });

  it("says when there is nothing", async () => {
    const none = { held: "0.00", oldestAt: null };
    show(cashAccount(none, []));
    expect(await screen.findByText("This rider has never held cash for MedMate.")).toBeTruthy();
    cleanup();
    const page = show(cashAccount(none, [], { page: 2, total: 26 }), { search: "?page=2" });
    expect(await screen.findByText(/^This page is empty/)).toBeTruthy();
    expect(page.calls[0]).toEqual(["GET /api/v1/admin/riders/rider-1/cash?page=2&size=25"]);
    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    expect(page.address()).toBe("/rider-cash/rider-1");
  });
});

// 13 AC-8
describe("the daily statement", () => {
  it("counts only what was paid", async () => {
    const page = show(cashAccount(), {
      search: "?tab=day&day=2026-12-23",
      day: riderStatement({
        credits: [
          { at: "2026-12-23T04:00:00Z", kind: "earn", amount: "300.00", orderId: "abcdef00-1" },
          { at: "2026-12-23T04:00:00Z", kind: "bonus", amount: "50.00", orderId: "abcdef00-1" },
        ],
        cashouts: [cashout({ status: "rejected", amount: "200.00" })],
        cash: [cashLine()],
        correctedHeld: "150.50",
        correctedOwed: "-20.00",
      }),
    });
    expect(await screen.findByText("Pay for the delivery")).toBeTruthy();
    expect(screen.getByText("Bonus with the delivery")).toBeTruthy();
    const paidOut = screen.getByText("Paid out").parentElement!;
    expect(paidOut.textContent).toBe("Paid out₹0.00");
    expect(screen.getByText("Corrections of the cash").parentElement!.textContent).toMatch(
      /\+₹150\.50$/,
    );
    expect(screen.getByText("Corrections of the debt").parentElement!.textContent).toMatch(
      /-₹20\.00$/,
    );
    expect(
      within(screen.getByRole("table", { name: "Cash-outs" })).getByText("Rejected"),
    ).toBeTruthy();
    expect(screen.getByRole("table", { name: "Cash entries" })).toBeTruthy();
    expect(page.calls.at(-1)).toEqual([
      "GET /api/v1/admin/riders/rider-1/cash/statement?day=2026-12-23",
    ]);
    type(screen.getByLabelText("Day"), "2026-12-22");
    await vi.waitFor(() => expect(page.calls.at(-1)![0]).toMatch(/statement\?day=2026-12-22$/));
  });

  it("says when nothing moved", async () => {
    show(cashAccount(), { search: "?tab=day" });
    expect(await screen.findByText("Nothing moved on this day.")).toBeTruthy();
  });
});
