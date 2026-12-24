import { cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Cashout } from "@/libs/types/riderCash";
import { cashout } from "../../../test-cash";
import { json, openPage, serve } from "../../../test-page";
import { CashoutsPage } from "./CashoutsPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function show(rows: Cashout[], address = "/cash-outs", total = rows.length) {
  const calls = serve(() =>
    json({ cashouts: rows, page: 1, size: 25, total, onePerson: { amount: "5000", hours: 24 } }),
  );
  return { calls, ...openPage(address, { "/cash-outs": <CashoutsPage /> }, "finance") };
}

describe("CashoutsPage", () => {
  it("lists the waiting ones first, each with what must happen next", async () => {
    const { calls } = show([
      cashout(),
      cashout({ id: "b", alone: false }),
      cashout({ id: "c", approval: "waiting" }),
      cashout({ id: "d", approval: "approved", alone: false }),
      cashout({ id: "e", bankHold: "waiting" }),
      cashout({ id: "f", bankHold: "refused", name: null }),
    ]);
    expect((await screen.findAllByRole("link", { name: "Asha" }))[0]!.getAttribute("href")).toBe(
      "/cash-outs/cashout-1",
    );
    expect(screen.getAllByText("Ready to pay")).toHaveLength(2);
    for (const state of [
      "Needs approval",
      "Waits for approval",
      "New bank details",
      "Bank details refused",
    ]) {
      expect(screen.getByText(state)).toBeTruthy();
    }
    expect(calls[0]).toEqual(["GET /api/v1/admin/rider-cashouts?status=requested&page=1&size=25"]);
  });

  // 13 AC-3
  it("finds a paid one of last month by its reference, with person and day", async () => {
    const page = show([
      cashout({
        status: "paid",
        wasPaid: true,
        reference: "UTR 100200",
        paidOn: "2026-11-20",
        by: "Farah",
      }),
      cashout({ id: "old", status: "paid", wasPaid: true, by: "Farah" }),
      cashout({ id: "back", status: "failed", wasPaid: true, reference: "UTR 7", by: "Farah" }),
      cashout({ id: "never", status: "failed", by: "Farah" }),
    ]);
    fireEvent.click(await screen.findByRole("button", { name: "All" }));
    expect(await screen.findByText("UTR 100200")).toBeTruthy();
    expect(screen.getByText("20 Nov 2026")).toBeTruthy();
    expect(screen.getAllByText("Farah")).toHaveLength(4);
    expect(screen.getByText("No reference was stored")).toBeTruthy();
    expect(screen.getByText("Paid, then returned")).toBeTruthy();
    expect(screen.getByText("Transfer failed")).toBeTruthy();
    const search = screen.getByRole("searchbox");
    fireEvent.change(search, { target: { value: "100200" } });
    fireEvent.submit(search.closest("form")!);
    await vi.waitFor(() =>
      expect(page.calls.at(-1)).toEqual([
        "GET /api/v1/admin/rider-cashouts?q=100200&page=1&size=25",
      ]),
    );
    // What was searched can name a person.
    expect(page.address()).toBe("/cash-outs?status=");
  });

  it("says why a list is empty, and clears a search", async () => {
    const { calls } = show([]);
    expect(await screen.findByText("No cash-out is waiting")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Paid" }));
    expect(await screen.findByText("No cash-out here")).toBeTruthy();
    const search = screen.getByRole("searchbox");
    fireEvent.change(search, { target: { value: "nobody" } });
    fireEvent.submit(search.closest("form")!);
    fireEvent.click((await screen.findAllByRole("button", { name: "Clear filters" }))[0]!);
    await vi.waitFor(() =>
      expect(calls.at(-1)).toEqual(["GET /api/v1/admin/rider-cashouts?status=paid&page=1&size=25"]),
    );
  });

  it("opens the cash-out on a press on its row", async () => {
    const page = show([cashout()]);
    fireEvent.click(await screen.findByText("₹300.00"));
    expect(page.address()).toBe("/cash-outs/cashout-1");
  });

  it("says when the list did not load, and tries again", async () => {
    let broken = true;
    const calls = serve(() =>
      broken
        ? json({ detail: "Down" }, 503)
        : json({
            cashouts: [cashout()],
            page: 1,
            size: 25,
            total: 1,
            onePerson: { amount: "5000", hours: 24 },
          }),
    );
    openPage("/cash-outs", { "/cash-outs": <CashoutsPage /> }, "finance");
    const again = await screen.findByRole("button", { name: /again/i });
    broken = false;
    fireEvent.click(again);
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    expect(calls).toHaveLength(2);
  });
});
