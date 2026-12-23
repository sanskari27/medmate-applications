import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { Cashout, CashHolding } from "@/libs/types/riderCash";
import { RiderCashPage } from "./RiderCashPage";

const holding: CashHolding = {
  accountId: "rider-1",
  name: "Asha",
  phone: "+919811111111",
  held: "700.00",
};

const bank: Cashout = {
  id: "cashout-1",
  accountId: "rider-1",
  name: "Asha",
  amount: "300.00",
  status: "requested",
  payoutKind: "bank",
  accountHolder: "Asha K",
  accountNumber: "1234567890",
  ifsc: "HDFC0001234",
  upiId: null,
  createdAt: "2026-12-20T10:00:00Z",
};

const upi: Cashout = {
  ...bank,
  id: "cashout-2",
  amount: "50.00",
  payoutKind: "upi",
  accountHolder: null,
  accountNumber: null,
  ifsc: null,
  upiId: "asha@upi",
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

let keys: (string | null)[] = [];

function server(
  state: { riders: CashHolding[]; cashouts: Cashout[] },
  post: (path: string, body: unknown) => Response | Promise<Response> = () => json({}),
) {
  const posts: unknown[] = [];
  keys = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const request = input as Request;
      const path = new URL(request.url).pathname;
      if (request.method === "POST") {
        const body: unknown = await request.json();
        posts.push([path, body]);
        if (path.endsWith("/cash-deposits")) keys.push(request.headers.get("Idempotency-Key"));
        return post(path, body);
      }
      if (path.endsWith("/rider-cash")) return json({ riders: state.riders });
      return json({ cashouts: state.cashouts });
    }),
  );
  return posts;
}

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/rider-cash"]}>
        <Routes>
          <Route path="/rider-cash" element={<RiderCashPage />} />
          <Route path="/riders/:accountId" element={<div>Rider profile</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

async function confirmDeposit() {
  fireEvent.click(await screen.findByRole("button", { name: "Continue", hidden: true }));
  const dialog = screen.getByRole("dialog", { name: "Record this deposit?" });
  fireEvent.click(within(dialog).getByRole("button", { name: "Record deposit" }));
}

async function openDeposit(amount: string) {
  fireEvent.click(await screen.findByRole("button", { name: "Record deposit" }));
  fireEvent.change(await screen.findByLabelText("Amount handed in"), {
    target: { value: amount },
  });
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("RiderCashPage", () => {
  it("shows empty lists", async () => {
    server({ riders: [], cashouts: [] });
    renderPage();
    expect(screen.getByText("Loading cash held")).toBeTruthy();
    expect(screen.getByText("Loading cash-outs")).toBeTruthy();
    expect(await screen.findByText("No rider holds cash.")).toBeTruthy();
    expect(await screen.findByText("No cash-outs are waiting.")).toBeTruthy();
  });

  it("shows why each list could not be loaded", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        json(
          {
            success: false,
            data: null,
            message: (input as Request).url.includes("cashouts") ? "No cash-outs" : "No cash",
            code: "X",
          },
          403,
        ),
      ),
    );
    renderPage();
    expect(await screen.findByText("No cash")).toBeTruthy();
    expect(await screen.findByText("No cash-outs")).toBeTruthy();
  });

  it("records a deposit once, after a confirmation, and loads the cash again", async () => {
    const state = { riders: [holding], cashouts: [] };
    const posts = server(state, () => {
      state.riders = [{ ...holding, held: "200.00" }];
      return json({ accountId: "rider-1", amount: "500.00", held: "200.00" });
    });
    renderPage();
    await openDeposit("900");
    expect(screen.getByText("Amount is more than the cash the rider holds")).toBeTruthy();
    const next = screen.getByRole("button", { name: "Continue", hidden: true });
    expect((next as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Amount handed in"), { target: { value: "500" } });
    fireEvent.click(next);
    const dialog = screen.getByRole("dialog", { name: "Record this deposit?" });
    expect(within(dialog).getByText(/Asha handed in ₹500\.00/)).toBeTruthy();
    expect(posts).toEqual([]);
    const save = within(dialog).getByRole("button", { name: "Record deposit" });
    fireEvent.click(save);
    fireEvent.click(save);
    expect(await screen.findByText("Deposit of ₹500.00 recorded for Asha.")).toBeTruthy();
    expect(posts).toEqual([["/api/v1/admin/riders/rider-1/cash-deposits", { amount: "500.00" }]]);
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText("₹200.00")).toBeTruthy();
  });

  it("keeps the form and its key when the answer is lost, and trusts the saved amount", async () => {
    const state = { riders: [{ ...holding, name: null }], cashouts: [] as Cashout[] };
    let lost = true;
    const posts = server(state, () => {
      state.riders = [];
      if (lost) throw new Error("offline");
      return json({ accountId: "rider-1", amount: "700.00", held: "0.00" });
    });
    renderPage();
    await openDeposit("700");
    await confirmDeposit();
    expect(await screen.findByText(/^We do not know if the deposit was saved\./)).toBeTruthy();
    expect(screen.queryByRole("dialog", { name: "Record this deposit?" })).toBeNull();
    expect((screen.getByLabelText("Amount handed in") as HTMLInputElement).value).toBe("700");
    expect(screen.getByText("This rider holds ₹0.00.")).toBeTruthy();

    lost = false;
    fireEvent.change(screen.getByLabelText("Amount handed in"), { target: { value: "300" } });
    await confirmDeposit();
    expect(
      await screen.findByText(
        "Your earlier try was saved. Deposit of ₹700.00 recorded for +919811111111.",
      ),
    ).toBeTruthy();
    expect(posts).toHaveLength(2);
    expect(keys[0]).toMatch(/^.{1,64}$/);
    expect(keys[1]).toBe(keys[0]);
  });

  it("uses a new key for each opened form and shows the server's refusal in it", async () => {
    server({ riders: [holding], cashouts: [] }, () =>
      json({ success: false, data: null, message: "Rider was not found", code: "X" }, 404),
    );
    renderPage();
    await openDeposit("100");
    await confirmDeposit();
    expect(await screen.findByText("Rider was not found")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true }));
    await openDeposit("100");
    expect(screen.queryByText("Rider was not found")).toBeNull();
    await confirmDeposit();
    expect(await screen.findByText("Rider was not found")).toBeTruthy();
    expect(keys).toHaveLength(2);
    expect(keys[1]).not.toBe(keys[0]);
  });

  it("goes back from the confirmation and closes the form", async () => {
    const posts = server({ riders: [{ ...holding, name: null, phone: null }], cashouts: [] });
    renderPage();
    await openDeposit("100");
    expect(screen.getByRole("heading", { name: "Deposit from Rider", hidden: true })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Continue", hidden: true }));
    fireEvent.click(screen.getByRole("button", { name: "Go back" }));
    const input = (await screen.findByLabelText("Amount handed in")) as HTMLInputElement;
    expect(input.value).toBe("100");
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true }));
    await waitFor(() => expect(screen.queryByLabelText("Amount handed in")).toBeNull());

    await openDeposit("100");
    fireEvent.click(screen.getByRole("button", { name: "Continue", hidden: true }));
    fireEvent.keyDown(document, { key: "Escape" });
    const form = (await screen.findByLabelText("Amount handed in")).closest("dialog")!;
    fireEvent(form, new Event("close"));
    expect(screen.queryByLabelText("Amount handed in")).toBeNull();
    expect(posts).toEqual([]);
  });

  it("marks a cash-out as paid and rejects another", async () => {
    const state = { riders: [], cashouts: [bank, upi] };
    const posts = server(state, (path) => {
      state.cashouts = state.cashouts.filter((row) => !path.endsWith(row.id));
      return json({});
    });
    renderPage();
    expect(await screen.findByText("Asha K · 1234567890 · HDFC0001234")).toBeTruthy();
    expect(screen.getByText("asha@upi")).toBeTruthy();
    const first = screen.getByText("Asha K · 1234567890 · HDFC0001234").closest("tr")!;
    fireEvent.click(within(first).getByRole("button", { name: "Paid" }));
    let dialog = screen.getByRole("dialog", { name: "Mark this cash-out as paid?" });
    expect(within(dialog).getByText(/₹300\.00 to Asha K · 1234567890/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(within(first).getByRole("button", { name: "Paid" }));
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(posts).toEqual([]);
    fireEvent.click(within(first).getByRole("button", { name: "Paid" }));
    const paid = within(screen.getByRole("dialog")).getByRole("button", { name: "Mark as paid" });
    fireEvent.click(paid);
    fireEvent.click(paid);
    expect(await screen.findByText("Cash-out of ₹300.00 marked as paid.")).toBeTruthy();
    expect(posts).toEqual([["/api/v1/admin/rider-cashouts/cashout-1", { decision: "paid" }]]);

    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    dialog = screen.getByRole("dialog", { name: "Reject this cash-out?" });
    expect(within(dialog).getByText(/₹50\.00 goes back to the rider's wallet/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Reject cash-out" }));
    expect(await screen.findByText("Cash-out of ₹50.00 rejected.")).toBeTruthy();
    expect(posts[1]).toEqual(["/api/v1/admin/rider-cashouts/cashout-2", { decision: "rejected" }]);
    expect(await screen.findByText("No cash-outs are waiting.")).toBeTruthy();
  });

  it("shows the server's refusal and opens the rider", async () => {
    server({ riders: [], cashouts: [bank, { ...upi, name: null, upiId: null }] }, () =>
      json({ success: false, data: null, message: "Cash-out is not waiting", code: "X" }, 409),
    );
    renderPage();
    expect(await screen.findByText("No payout details")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Asha" })).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Paid" })[1]!);
    fireEvent.click(screen.getByRole("button", { name: "Mark as paid" }));
    expect(await screen.findByText("Cash-out is not waiting")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("link", { name: "Open rider" }));
    expect(screen.getByText("Rider profile")).toBeTruthy();
  });
});
