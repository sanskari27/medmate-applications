import { cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { CashHolding } from "@/libs/types/riderCash";
import { holding } from "../../../test-cash";
import { json, openPage, serve } from "../../../test-page";
import { RiderCashPage } from "./RiderCashPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function show(riders: CashHolding[]) {
  const calls = serve(() =>
    json({
      riders,
      page: 1,
      size: 25,
      total: riders.length,
      held: "4000.00",
      owed: "50.00",
      late: 1,
      lateHours: 24,
    }),
  );
  return { calls, ...openPage("/rider-cash", { "/rider-cash": <RiderCashPage /> }, "finance") };
}

describe("RiderCashPage", () => {
  it("shows what each rider holds and owes, and since when", async () => {
    show([
      holding({ late: true, lastDepositAt: "2026-12-20T04:00:00Z" }),
      holding({ accountId: "b", name: null }),
      holding({ accountId: "c", name: "Zoya", held: "0.00", owed: "50.00", oldestAt: null }),
    ]);
    expect((await screen.findByRole("link", { name: "Asha" })).getAttribute("href")).toBe(
      "/rider-cash/rider-1",
    );
    expect(screen.getByRole("link", { name: "+919800000001" })).toBeTruthy();
    expect(screen.getByText("Late deposit")).toBeTruthy();
    expect(screen.getByText("Holds cash")).toBeTruthy();
    expect(screen.getByText("Owes money")).toBeTruthy();
    expect(screen.getByText("₹4,000.00")).toBeTruthy();
    expect(screen.getByText(/more than 24 hours/)).toBeTruthy();
    expect(screen.getAllByText("Never")).toHaveLength(2);
  });

  // 13 AC-7
  it("has a tab with the late deposits", async () => {
    const page = show([]);
    expect(await screen.findByText("No rider holds cash")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Late deposits 1" }));
    expect(await screen.findByText("No deposit is late")).toBeTruthy();
    expect(page.address()).toBe("/rider-cash?show=late");
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/admin/rider-cash?show=late&page=1&size=25"]);
  });

  it("searches by name, outside of the page address", async () => {
    const page = show([holding()]);
    fireEvent.click(await screen.findByText("+919800000001"));
    expect(page.address()).toBe("/rider-cash/rider-1");
    cleanup();
    const next = show([]);
    const search = await screen.findByRole("searchbox");
    fireEvent.change(search, { target: { value: "asha" } });
    fireEvent.submit(search.closest("form")!);
    await vi.waitFor(() =>
      expect(next.calls.at(-1)).toEqual(["GET /api/v1/admin/rider-cash?q=asha&page=1&size=25"]),
    );
    expect(next.address()).toBe("/rider-cash");
    fireEvent.click((await screen.findAllByRole("button", { name: "Clear filters" }))[0]!);
    await vi.waitFor(() =>
      expect(next.calls.at(-1)).toEqual(["GET /api/v1/admin/rider-cash?page=1&size=25"]),
    );
  });

  it("says when the list did not load, and tries again", async () => {
    let broken = true;
    const calls = serve(() =>
      broken
        ? json({ detail: "Down" }, 503)
        : json({
            riders: [holding()],
            page: 1,
            size: 25,
            total: 1,
            held: "1.00",
            owed: "0.00",
            late: 0,
            lateHours: 24,
          }),
    );
    openPage("/rider-cash", { "/rider-cash": <RiderCashPage /> }, "finance");
    const again = await screen.findByRole("button", { name: /again/i });
    broken = false;
    fireEvent.click(again);
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    expect(calls).toHaveLength(2);
  });
});
