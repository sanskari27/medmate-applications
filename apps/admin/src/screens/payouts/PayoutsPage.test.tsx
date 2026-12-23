import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { Payout } from "@/libs/types/payouts";
import { PayoutsPage } from "./PayoutsPage";

function payout(id: string, net: string, overrides: Partial<Payout> = {}): Payout {
  return {
    id,
    orderId: `${id}00000-order`,
    pharmacyId: "shop-1",
    pharmacy: "Care Pharmacy",
    deliveredAt: "2026-12-20T10:00:00Z",
    gross: "100.00",
    returned: "0.00",
    commission: "5.00",
    net,
    status: "due",
    paidAt: null,
    reference: null,
    ...overrides,
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

type Server = {
  payouts?: Payout[];
  total?: number;
  pay?: () => Response;
  list?: () => Response;
  csv?: () => Response;
  shops?: (page: number) => Response;
};

function serve(state: Server) {
  const seen: { gets: string[]; posts: unknown[] } = { gets: [], posts: [] };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const request = input as Request;
      const url = new URL(request.url);
      if (request.method === "POST") {
        seen.posts.push(await request.json());
        return state.pay!();
      }
      if (url.pathname === "/pharmacy-owners") {
        const page = Number(url.searchParams.get("page"));
        if (state.shops) return state.shops(page);
        return json({
          owners: [{ pharmacyId: "shop-1", name: "Care Pharmacy", phone: "+919800000000" }],
          page,
          size: 100,
          total: 1,
        });
      }
      seen.gets.push(url.pathname + url.search);
      if (url.pathname.endsWith("/export")) {
        if (state.csv) return state.csv();
        return new Response("id,net", { headers: { "content-type": "text/csv" } });
      }
      if (state.list) return state.list();
      const payouts = state.payouts ?? [];
      return json({
        payouts,
        due: "145.10",
        page: Number(url.searchParams.get("page")),
        size: 25,
        total: state.total ?? payouts.length,
      });
    }),
  );
  return seen;
}

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PayoutsPage />
      </MemoryRouter>
    </Provider>,
  );
}

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:csv");
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(URL, "createObjectURL");
  Reflect.deleteProperty(URL, "revokeObjectURL");
});

describe("PayoutsPage", () => {
  it("shows an empty list and a load failure", async () => {
    serve({});
    renderPage();
    expect(screen.getByText("Loading payouts")).toBeTruthy();
    expect(await screen.findByText("No payouts match.")).toBeTruthy();
    expect(screen.getByText("₹145.10")).toBeTruthy();
    cleanup();
    serve({
      list: () =>
        json({ success: false, data: null, message: "Payouts are not allowed", code: "X" }, 403),
    });
    renderPage();
    expect(await screen.findByText("Payouts are not allowed")).toBeTruthy();
  });

  it("filters by pharmacy, status and dates, and exports the same filters", async () => {
    const seen = serve({ payouts: [payout("a", "95.00")] });
    renderPage();
    await screen.findByRole("option", { name: "Care Pharmacy" });
    fireEvent.change(screen.getByLabelText("Pharmacy"), { target: { value: "shop-1" } });
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "due" } });
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-12-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-12-22" } });
    const query = "pharmacyId=shop-1&status=due&from=2026-12-01&to=2026-12-22";
    await waitFor(() =>
      expect(seen.gets.at(-1)).toBe(`/api/v1/admin/payouts?${query}&page=1&size=25`),
    );
    expect(await screen.findByText("Due to this pharmacy")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(seen.gets.at(-1)).toBe(`/api/v1/admin/payouts/export?${query}`);
  });

  it("shows why an export failed", async () => {
    serve({
      csv: () => json({ success: false, data: null, message: "Date is not valid", code: "X" }, 400),
    });
    renderPage();
    await screen.findByText("No payouts match.");
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    expect(await screen.findByText("Date is not valid")).toBeTruthy();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });

  it("marks the chosen payouts as paid once, with the count, the total and the reference", async () => {
    const state: Server = {
      payouts: [
        payout("a", "95.05"),
        payout("b", "50.05", { pharmacy: "" }),
        payout("c", "10.00", {
          status: "paid",
          paidAt: "2026-12-21T10:00:00Z",
          reference: "UTR-0",
        }),
      ],
    };
    state.pay = () => {
      state.payouts = [];
      return json({ count: 2, total: "145.10" });
    };
    const seen = serve(state);
    renderPage();
    expect(await screen.findByText("UTR-0")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Mark as paid" })).toBeNull();
    const boxes = screen.getAllByRole("checkbox", { name: /^Choose payout/ });
    expect(boxes).toHaveLength(2);
    fireEvent.click(boxes[0]!);
    expect(screen.getByText("1 chosen · ₹95.05")).toBeTruthy();
    fireEvent.click(boxes[0]!);
    expect(screen.queryByText(/chosen/)).toBeNull();
    fireEvent.click(screen.getByRole("checkbox", { name: "Choose all due payouts" }));
    expect(screen.getByText("2 chosen · ₹145.10")).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "Choose all due payouts" }));
    expect(screen.queryByText(/chosen/)).toBeNull();
    fireEvent.click(screen.getByRole("checkbox", { name: "Choose all due payouts" }));

    const open = screen.getByRole("button", { name: "Mark as paid" }) as HTMLButtonElement;
    expect(open.disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Payment reference"), { target: { value: " UTR-9 " } });
    fireEvent.click(open);
    let dialog = screen.getByRole("dialog", { name: "Mark 2 payouts as paid?" });
    expect(within(dialog).getByText(/^Total ₹145\.10, reference UTR-9\./)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Go back" }));
    fireEvent.click(open);
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(seen.posts).toEqual([]);
    fireEvent.click(open);
    dialog = screen.getByRole("dialog");
    const yes = within(dialog).getByRole("button", { name: "Mark as paid" });
    fireEvent.click(yes);
    fireEvent.click(yes);
    expect(await screen.findByText("2 payouts marked as paid. Total ₹145.10.")).toBeTruthy();
    expect(seen.posts).toEqual([{ ids: ["a", "b"], reference: "UTR-9" }]);
    expect(await screen.findByText("No payouts match.")).toBeTruthy();
  });

  it("shows the server's refusal and loads the list again", async () => {
    const seen = serve({
      payouts: [payout("a", "95.00")],
      pay: () =>
        json(
          {
            success: false,
            data: null,
            message: "A payout is already paid. Refresh the list.",
            code: "X",
          },
          409,
        ),
    });
    renderPage();
    fireEvent.click(await screen.findByRole("checkbox", { name: /^Choose payout/ }));
    fireEvent.change(screen.getByLabelText("Payment reference"), { target: { value: "UTR-9" } });
    const before = seen.gets.length;
    fireEvent.click(screen.getByRole("button", { name: "Mark as paid" }));
    const dialog = screen.getByRole("dialog", { name: "Mark 1 payout as paid?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Mark as paid" }));
    expect(await screen.findByText("A payout is already paid. Refresh the list.")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(seen.gets.length).toBeGreaterThan(before);
  });

  it("clears the choice on another page and lists every pharmacy", async () => {
    const seen = serve({
      payouts: [payout("a", "95.00")],
      total: 60,
      shops: (page) =>
        json({
          owners: [
            { pharmacyId: `shop-${page}`, name: page === 1 ? "First" : null, phone: "+9198" },
          ],
          page,
          size: 100,
          total: 101,
        }),
    });
    renderPage();
    expect(await screen.findByRole("option", { name: "+9198" })).toBeTruthy();
    fireEvent.click(await screen.findByRole("checkbox", { name: /^Choose payout/ }));
    expect(screen.getByText(/1 chosen/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(screen.queryByText(/chosen/)).toBeNull();
    await waitFor(() => expect(seen.gets.at(-1)).toContain("page=2"));
  });

  it("still works when the pharmacy names cannot be loaded", async () => {
    serve({ payouts: [payout("a", "95.00")], shops: () => json({}, 500) });
    renderPage();
    expect(await screen.findByText("Pharmacy names could not be loaded")).toBeTruthy();
    expect(screen.getByRole("checkbox", { name: /^Choose payout/ })).toBeTruthy();
  });
});
