import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { DueShop, Prepared } from "@/libs/types/payouts";
import { json, openPage, serve } from "../../../test-page";
import { dueShop } from "../../../test-payouts";
import { PayoutsPage } from "./PayoutsPage";

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:csv");
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

type Options = {
  role?: string;
  address?: string;
  prepare?: () => Response;
  csv?: () => Response;
  list?: () => Response;
};

function show(
  rows: DueShop[],
  { role = "finance", address = "/payouts", ...answers }: Options = {},
) {
  const state = { rows };
  const calls = serve((url, request) => {
    if (request.method === "POST") return answers.prepare!();
    if (url.pathname.endsWith("/export")) return answers.csv!();
    if (answers.list) return answers.list();
    return json({
      rows: state.rows,
      page: 1,
      size: 25,
      total: state.rows.length,
      toPay: "300.00",
      waitDays: 7,
      onePerson: { amount: "5000.00", hours: 24 },
    });
  });
  return { state, calls, ...openPage(address, { "/payouts": <PayoutsPage /> }, role) };
}

const made = (id: string, more: Partial<Prepared> = {}): Prepared => ({
  pharmacyId: id,
  pharmacy: `Shop ${id}`,
  paymentId: `pay-${id}`,
  total: "100.00",
  problem: null,
  approval: null,
  ...more,
});

const box = (name: RegExp) => screen.findByRole<HTMLInputElement>("checkbox", { name });

describe("PayoutsPage", () => {
  it("shows what each pharmacy gets and why it cannot be paid", async () => {
    show([
      dueShop("a", { parts: { ...dueShop("a").parts, commission: "5.00", correction: "-2.00" } }),
      dueShop("b", { bank: "missing" }),
      dueShop("c", { onHold: true, pharmacy: null }),
      dueShop("d", { toPay: "-20.00", owesSince: "2026-12-01T04:00:00Z", owes: "20.00" }),
      // On hold, so nothing is payable, and the debt is there all the same.
      dueShop("e", {
        toPay: "0.00",
        onHold: true,
        owesSince: "2026-12-02T04:00:00Z",
        owes: "35.50",
      }),
    ]);
    const row = (await screen.findByRole("link", { name: "Shop a" })).closest("tr")!;
    expect(within(row).getByRole("link").getAttribute("href")).toBe("/payouts/shops/a");
    expect(within(row).getByText("-₹5.00")).toBeTruthy();
    expect(within(row).getByText("-₹2.00")).toBeTruthy();
    // 12 AC-5
    expect(screen.getByText("Bank details missing")).toBeTruthy();
    // An amount that nobody can pay now never looks payable.
    const amounts = (name: string) =>
      within(screen.getByRole("link", { name }).closest("tr")!).queryAllByText(
        /^(Must be covered first|Not before the bank details)$/,
      );
    expect(amounts("Shop a")).toHaveLength(0);
    expect(amounts("Shop b")[0]!.textContent).toBe("Not before the bank details");
    expect(amounts("Shop d")[0]!.textContent).toBe("Must be covered first");
    expect(screen.getAllByText("Pharmacy on hold")).toHaveLength(2);
    expect(screen.getByText(/^Owes ₹20\.00 since 01 Dec 2026/)).toBeTruthy();
    expect(screen.getByText(/^Owes ₹35\.50 since 02 Dec 2026/)).toBeTruthy();
    expect(screen.getByText(/An order can be paid 7 days after its delivery\./)).toBeTruthy();
    expect((await box(/^Choose all/)).disabled).toBe(false);
    for (const name of [/^Choose Shop b/, /^Choose Pharmacy without a name/, /^Choose Shop d/]) {
      expect((await box(name)).disabled).toBe(true);
    }
  });

  // 12 AC-1: one payment for each pharmacy, and a problem with one does not stop the others.
  it("prepares the chosen pharmacies and shows what came of each", async () => {
    const page = show([dueShop("a"), dueShop("b", { toPay: "200.50" }), dueShop("c")], {
      prepare: () => {
        page.state.rows = [dueShop("c")];
        return json([
          made("a"),
          made("b", {
            approval: { id: "r", title: "Pay", expiresAt: "2026-12-27T04:00:00Z", runsAt: null },
          }),
          made("c", { paymentId: null, total: null, problem: "Nothing is due now." }),
        ]);
      },
    });
    fireEvent.click(await box(/^Choose all/));
    expect(screen.getByText("3 chosen · ₹400.50")).toBeTruthy();
    fireEvent.click(await box(/^Choose all/));
    expect(screen.queryByText(/chosen/)).toBeNull();
    for (const name of [/^Choose Shop a/, /^Choose Shop b/, /^Choose Shop c/]) {
      fireEvent.click(await box(name));
    }
    fireEvent.click(await box(/^Choose Shop c/));
    expect(screen.getByText("2 chosen · ₹300.50")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Prepare payments" }));
    const dialog = within(await screen.findByRole("dialog"));
    expect(dialog.getByText("Prepare 2 payments?")).toBeTruthy();
    expect(
      dialog.getByText(/more than ₹5,000 within 24 hours goes to an admin first/),
    ).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Prepare payments" }));
    expect(await screen.findByText("2 payments prepared.")).toBeTruthy();
    expect(page.calls.filter(([line]) => line.startsWith("POST"))).toEqual([
      [
        "POST /api/v1/admin/payouts/payments",
        // The amounts that the question showed. The server refuses another one.
        { pharmacyIds: ["a", "b"], amounts: { a: "100.00", b: "200.50" } },
      ],
    ]);
    const result = within(screen.getByRole("table", { name: "Prepared just now" }));
    expect(result.getAllByRole("link").map((link) => link.getAttribute("href"))).toEqual([
      "/payouts/payments/pay-a",
      "/payouts/payments/pay-b",
    ]);
    expect(result.getByText(/An admin must approve it/)).toBeTruthy();
    expect(result.getByText("Nothing is due now.")).toBeTruthy();
    await waitFor(() => expect(screen.queryByRole("link", { name: "Shop a" })).toBeNull());
  });

  it("does not call it a success when nothing was prepared", async () => {
    show([dueShop("a")], {
      prepare: () =>
        json([made("a", { paymentId: null, total: null, problem: "The amount is ₹90.00 now." })]),
      csv: () => json({ detail: "This file has too many lines." }, 400),
    });
    fireEvent.click(await box(/^Choose Shop a/));
    fireEvent.click(screen.getByRole("button", { name: "Prepare payments" }));
    const dialog = within(await screen.findByRole("dialog"));
    fireEvent.click(dialog.getByRole("button", { name: "Prepare payments" }));
    expect(await screen.findByText(/^No payment was prepared\. The table says why/)).toBeTruthy();
    expect(screen.getByText("The amount is ₹90.00 now.")).toBeTruthy();
    expect(screen.queryByText(/payments prepared\./)).toBeNull();
    // Another action: its problem must be seen too.
    fireEvent.click(screen.getByRole("button", { name: /^Export orders/ }));
    expect((await screen.findByText(/This file has too many lines\./)).textContent).toMatch(
      /^No payment was prepared\./,
    );
  });

  it("keeps the question open after a refusal, and loads the list again", async () => {
    const page = show([dueShop("a")], {
      prepare: () => json({ detail: "The server is busy." }, 503),
    });
    fireEvent.click(await box(/^Choose Shop a/));
    fireEvent.click(screen.getByRole("button", { name: "Prepare payments" }));
    const dialog = within(await screen.findByRole("dialog"));
    expect(dialog.getByText("Prepare 1 payment?")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Prepare payments" }));
    expect((await dialog.findByRole("alert")).textContent).toBeTruthy();
    expect(page.calls.filter(([line]) => line.startsWith("GET"))).toHaveLength(2);
  });

  it("keeps the filters in the address, and the choice does not survive them", async () => {
    const page = show([dueShop("a")]);
    fireEvent.click(await box(/^Choose Shop a/));
    fireEvent.click(screen.getByRole("button", { name: "Owe MedMate" }));
    await waitFor(() => expect(page.address()).toBe("/payouts?show=owes"));
    expect(await screen.findByRole("link", { name: "Shop a" })).toBeTruthy();
    expect(screen.queryByText(/chosen/)).toBeNull();
    const search = screen.getByRole("searchbox", { name: "Search pharmacies" });
    fireEvent.change(search, { target: { value: "care" } });
    fireEvent.submit(search.closest("form")!);
    await waitFor(() => expect(page.address()).toBe("/payouts?show=owes&q=care"));
    await waitFor(() => expect(page.calls.at(-1)![0]).toContain("q=care&show=owes&page=1"));
  });

  // Somebody can make transfers from this file, so its name and its button say what is in it.
  it("only shows the list to a reader, and exports it", async () => {
    const names: string[] = [];
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      names.push(this.download);
    });
    const page = show([dueShop("a")], {
      role: "compliance",
      csv: () => new Response("id", { headers: { "content-type": "text/csv" } }),
    });
    expect(await screen.findByRole("link", { name: "Shop a" })).toBeTruthy();
    expect(screen.queryByRole("checkbox")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Export orders that can be paid or wait" }));
    await waitFor(() => expect(names).toEqual(["payout-orders-can-be-paid-or-waits.csv"]));
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/admin/payouts/export?status=due"]);
  });

  it("says that the list cannot be loaded, and that nothing is open", async () => {
    show([], { list: () => json({ detail: "x" }, 500) });
    expect(await screen.findByRole("alert")).toBeTruthy();
    cleanup();
    show([]);
    expect(await screen.findByText("Nothing is open")).toBeTruthy();
    expect(screen.queryByRole("checkbox")).toBeNull();
  });
});
