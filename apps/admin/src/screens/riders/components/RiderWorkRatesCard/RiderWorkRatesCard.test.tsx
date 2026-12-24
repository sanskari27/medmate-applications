import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { ratesInvalid } from "@/libs/utils/riders/workRatesForm";
import { fetchWorkRates } from "@/store/slices/riders";
import { RiderWorkRatesCard } from "./RiderWorkRatesCard";
import { held, totalWhy } from "../../../../../test-page";
import { signInAs } from "../../../../../test-rights";

const rates = {
  perOrderRupees: "10.00",
  perKmRupees: null,
  approvalId: null as string | null,
  mine: false,
  dailyBonuses: [
    { orderCount: 4, bonusRupees: "8.00" },
    { orderCount: 2, bonusRupees: "5.00" },
  ],
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("RiderWorkRatesCard", () => {
  // 01 AC-1
  it("shows compliance the rates and lets it change none", async () => {
    signInAs("compliance");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json(rates)),
    );
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(await screen.findByLabelText("Orders for stage 1")).toBeTruthy();
    expect(screen.getByLabelText("Per order rupees").matches(":disabled")).toBe(true);
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("renders the rates heading", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(screen.getByRole("heading", { name: "Partner pay rates" })).toBeTruthy();
    expect(await screen.findByText("Rates could not be loaded")).toBeTruthy();
  });

  it("edits stages and reports a save failure", async () => {
    signInAs("finance");
    let puts = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const method = input instanceof Request ? input.method : "GET";
        if ((input as Request).url.includes("/approvals/why")) {
          return Response.json({ ...totalWhy, reason: "always", counted: [] });
        }
        if (method === "POST") {
          puts += 1;
          if (puts === 1) return new Response(JSON.stringify({ detail: "nope" }), { status: 500 });
          return Response.json({
            id: "r",
            title: "Rates",
            expiresAt: "2026-12-23T10:00:00Z",
            runsAt: null,
          });
        }
        return new Response(JSON.stringify({ ...rates, dailyBonuses: [] }), { status: 200 });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(await screen.findByText("No stages. A rider earns no daily bonus.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Per order rupees"), { target: { value: "nope" } });
    fireEvent.click(screen.getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(ratesInvalid)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Per order rupees"), { target: { value: "12" } });
    fireEvent.change(screen.getByLabelText("Per kilometre rupees"), { target: { value: "3" } });
    fireEvent.click(screen.getByRole("button", { name: "Add stage" }));
    fireEvent.change(screen.getByLabelText("Orders for stage 1"), { target: { value: "3" } });
    fireEvent.change(screen.getByLabelText("Bonus rupees for stage 1"), { target: { value: "9" } });
    fireEvent.click(screen.getByRole("button", { name: "Send for approval" }));
    expect(puts).toBe(0);
    const confirm = async () => {
      const dialog = within(await screen.findByRole("dialog"));
      expect(await dialog.findByText("This action needs a second person.")).toBeTruthy();
      fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "New year" } });
      fireEvent.click(dialog.getByRole("button", { name: "Send for approval" }));
    };
    await confirm();
    // The refusal stays in the open dialog, so that the person can try again or go back.
    expect(await within(await screen.findByRole("dialog")).findByText("nope")).toBeTruthy();
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Go back" }),
    );
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Remove stage 1" }));
    fireEvent.click(screen.getByRole("button", { name: "Send for approval" }));
    expect(within(await screen.findByRole("dialog")).getByText(/New No stages\.$/)).toBeTruthy();
    await confirm();
    expect(await screen.findByText(/was sent for approval/)).toBeTruthy();
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it.each([
    ["admin", false, true],
    ["finance", true, true],
    ["finance", false, false],
  ])("links the request that waits for %s, asked by them: %s", async (role, mine, linked) => {
    signInAs(role);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({ ...rates, approvalId: "request-1", mine })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <RiderWorkRatesCard />
        </MemoryRouter>
      </Provider>,
    );
    expect((await screen.findByLabelText("Per order rupees")).matches(":disabled")).toBe(true);
    expect(screen.queryByRole("link", { name: "Open request" })?.getAttribute("href")).toBe(
      linked ? "/approvals/request-1" : undefined,
    );
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("keeps typed rates when the rates load again after the connection was lost", async () => {
    signInAs("finance");
    const load = vi.fn(async () => Response.json(rates));
    vi.stubGlobal("fetch", load);
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    fireEvent.change(await screen.findByLabelText("Per order rupees"), { target: { value: "31" } });
    const online = vi.spyOn(navigator, "onLine", "get");
    for (const next of [false, true]) {
      online.mockReturnValue(next);
      fireEvent(window, new Event(next ? "online" : "offline"));
    }
    online.mockRestore();
    await waitFor(() => expect(load).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.queryByText(/You are offline/)).toBeNull());
    expect(screen.getByLabelText("Per order rupees")).toHaveProperty("value", "31");
  });

  it("waits for the server when the card is opened again", async () => {
    signInAs("finance");
    const later = held();
    const store = createAppStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json(rates)),
    );
    await store.dispatch(fetchWorkRates());
    vi.stubGlobal("fetch", later.ask);
    render(
      <Provider store={store}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(screen.queryByLabelText("Per order rupees")).toBeNull();
    later.send(Response.json({ ...rates, perOrderRupees: "44.00" }));
    expect(await screen.findByLabelText("Per order rupees")).toHaveProperty("value", "44");
  });
});
