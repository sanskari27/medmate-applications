import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { DistributorsPage } from "./DistributorsPage";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "@/components/organisms/PageChrome/PageChromeContext";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const list = {
  distributors: [
    {
      id: "DST-001",
      name: "Bengaluru Pharma Distributors",
      contactPerson: "Ramesh Gupta",
      phone: "+91 80 4123 7788",
      email: "order@bpharma.in",
      gstin: "29ABCDE1234F1Z5",
      drugLicenceNumber: "KA-W-2291",
      address: "12 Industrial Layout",
      city: "Bengaluru",
      state: "Karnataka",
      paymentTerms: "30 days credit",
      openingBalanceRupees: 18400,
      outstandingRupees: 18400,
      active: true,
      showInPurchases: true,
      transactions: [],
    },
    {
      id: "DST-002",
      name: "Apollo Wholesale",
      contactPerson: "Vinod Kumar",
      phone: "+91 80 6677 1234",
      email: "wholesale@apollo.in",
      gstin: "29LMNOP9812K3Z9",
      drugLicenceNumber: "KA-W-3329",
      address: "8 Market Road",
      city: "Bengaluru",
      state: "Karnataka",
      paymentTerms: "Advance",
      openingBalanceRupees: 10000,
      outstandingRupees: 12500,
      active: true,
      showInPurchases: true,
      transactions: [
        {
          id: "TXN-001",
          type: "purchase",
          amountRupees: 5000,
          runningBalanceRupees: 23400,
          reference: "BILL-1",
          note: "Opening stock",
          mode: null,
          recordedAt: "2026-11-01T09:00:00Z",
        },
        {
          id: "TXN-002",
          type: "payment",
          amountRupees: 2000,
          runningBalanceRupees: 21400,
          reference: null,
          note: "Part payment",
          mode: "upi",
          recordedAt: "2026-11-02T09:00:00Z",
        },
        {
          id: "TXN-003",
          type: "return",
          amountRupees: 500,
          runningBalanceRupees: 20900,
          reference: "RET-1",
          note: null,
          mode: null,
          recordedAt: "2026-11-03T09:00:00Z",
        },
      ],
    },
  ],
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(
  role: Session["account"]["pharmacyRole"] = "owner",
  permissions: string[] = [],
) {
  writeSession({
    ...session,
    account: { ...session.account, pharmacyRole: role, permissions },
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/export")) {
        return new Response("name\nNorth\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      return json(list);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Export"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <DistributorsPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("DistributorsPage", () => {
  it("opens Add distributor with the form sections and validation on save", async () => {
    renderPage();
    expect(await screen.findByText("Bengaluru Pharma Distributors")).toBeTruthy();
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:distributors");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.change(screen.getByLabelText("Search distributors"), {
      target: { value: "Bengaluru" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.change(screen.getByLabelText("Search distributors"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole("columnheader", { name: "Products" })).toBeNull();
    expect(screen.queryByText("Supply list")).toBeNull();
    expect(screen.queryByText("Price compare")).toBeNull();
    expect(screen.queryByText("Products sourced")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Add distributor" }));
    const dialog = screen.getByRole("dialog", { name: "Add distributor" });
    const headings = [...dialog.querySelectorAll("h4")].map((heading) => heading.textContent);
    expect(headings).toEqual([
      "Basic information",
      "Legal & registration",
      "Address",
      "Financial information",
      "Status & availability",
    ]);
    fireEvent.click(within(dialog).getByRole("button", { name: "Add distributor" }));
    expect(within(dialog).getByText("Enter the distributor's name.")).toBeTruthy();
  });

  it("shows a settled outstanding and a hidden purchase pill", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          distributors: [
            {
              ...list.distributors[0],
              outstandingRupees: 0,
              showInPurchases: false,
            },
          ],
        }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Export"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <DistributorsPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Hidden")).toBeTruthy();
    expect(screen.getAllByText("₹0.00").length).toBeGreaterThan(0);
  });

  it("hides Add distributor when staff can only read", async () => {
    renderPage("staff", ["distributors:read"]);
    expect(await screen.findByText("Bengaluru Pharma Distributors")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add distributor" })).toBeNull();
  });

  it("disables Inactive when staff can update but not delete", async () => {
    renderPage("staff", ["distributors:read", "distributors:update"]);
    fireEvent.click(
      await screen.findByRole("button", { name: "Edit Bengaluru Pharma Distributors" }),
    );
    const status = within(screen.getByRole("dialog")).getByLabelText(
      "Active status",
    ) as HTMLSelectElement;
    const inactive = [...status.options].find((option) => option.value === "inactive");
    expect(inactive?.disabled).toBe(true);
  });

  it("locks the opening balance once a ledger line exists and lists the statement", async () => {
    renderPage();
    expect(await screen.findByText("Apollo Wholesale")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Bengaluru Pharma Distributors" }));
    expect(screen.getByLabelText("Outstanding payable")).toHaveProperty("disabled", false);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByRole("button", { name: "Edit Apollo Wholesale" }));
    expect(screen.getByLabelText("Outstanding payable")).toHaveProperty("disabled", true);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByText("Apollo Wholesale"));
    const dialog = screen.getByRole("dialog", { name: "Apollo Wholesale transactions" });
    expect(dialog.className).toContain("max-w-[960px]");
    expect(within(dialog).getByText("Purchase bill")).toBeTruthy();
    expect(within(dialog).getByText("Payment")).toBeTruthy();
    expect(within(dialog).getByText("Return")).toBeTruthy();
    expect(within(dialog).getByRole("button", { name: "Record payment" })).toBeTruthy();
  });

  it("opens the last payments page after a payment is recorded", async () => {
    const lines = Array.from({ length: 26 }, (_, index) => ({
      id: `TXN-${index}`,
      type: "payment",
      amountRupees: 1,
      runningBalanceRupees: 1,
      reference: null,
      note: null,
      mode: "cash",
      recordedAt: "2026-11-01T09:00:00Z",
    }));
    const apollo = { ...list.distributors[1], outstandingRupees: 100, transactions: lines };
    writeSession({
      ...session,
      account: { ...session.account, pharmacyRole: "owner", permissions: [] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/payments") && method === "POST") {
          return json({
            distributor: { ...apollo, transactions: [...lines, { ...lines[0], id: "TXN-NEW" }] },
          });
        }
        if (url.includes("/payments")) {
          const page = Number(new URL(url).searchParams.get("page") ?? "1");
          return json({
            payments: lines.slice((page - 1) * 25, page * 25),
            page,
            size: 25,
            total: lines.length,
          });
        }
        return json({ distributors: [apollo] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Transactions Apollo Wholesale" }));
    const dialog = screen.getByRole("dialog", { name: "Apollo Wholesale transactions" });
    expect((within(dialog).getByLabelText("Page") as HTMLInputElement).value).toBe("1");
    fireEvent.change(within(dialog).getByLabelText("Amount"), { target: { value: "1" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Record payment" }));
    expect(((await within(dialog).findByLabelText("Page")) as HTMLInputElement).value).toBe("2");
  });

  it("retries a payment with the same key and reverses a payment with a reason", async () => {
    const keys: Array<string | null> = [];
    const reversals: string[] = [];
    let status = 503;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.includes("/reverse")) {
          reversals.push(`${url} ${String(init?.body)}`);
          if (status !== 200) return json({ detail: "This payment is already reversed" }, status);
          return json({ distributor: list.distributors[1] });
        }
        if (init?.method === "POST") {
          keys.push(new Headers(init.headers).get("Idempotency-Key"));
          return json({ distributor: list.distributors[1], detail: "Down" }, status);
        }
        if (url.includes("/payments")) {
          const payments = list.distributors[1]!.transactions;
          return json({ payments, page: 1, size: 25, total: 3 });
        }
        return json(list);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Transactions Apollo Wholesale" }));
    const statement = within(screen.getByRole("dialog"));
    const record = statement.getByRole("button", { name: "Record payment" }) as HTMLButtonElement;
    fireEvent.change(statement.getByLabelText("Amount"), { target: { value: "1" } });
    fireEvent.click(record);
    expect(await statement.findByText("Down")).toBeTruthy();
    status = 200;
    fireEvent.click(record);
    await waitFor(() => expect(keys).toHaveLength(2));
    await waitFor(() => expect(record.disabled).toBe(false));
    fireEvent.click(record);
    await waitFor(() => expect(keys).toHaveLength(3));
    expect(keys[1]).toBe(keys[0]);
    expect(keys[2]).not.toBe(keys[1]);
    await waitFor(() => expect(record.disabled).toBe(false));

    fireEvent.click(await statement.findByRole("button", { name: "Reverse TXN-002" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(statement.getByRole("button", { name: "Reverse TXN-002" }));
    const dialog = within(screen.getByRole("dialog", { name: "Reverse TXN-002" }));
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Wrong shop" } });
    status = 409;
    fireEvent.click(dialog.getByRole("button", { name: "Reverse payment" }));
    expect(await dialog.findByText("This payment is already reversed")).toBeTruthy();
    status = 200;
    fireEvent.click(dialog.getByRole("button", { name: "Reverse payment" }));
    await waitFor(() =>
      expect(screen.queryByRole("dialog", { name: "Reverse TXN-002" })).toBeNull(),
    );
    expect(reversals[0]).toContain("/pharmacy/distributors/DST-002/payments/TXN-002/reverse");
    expect(reversals[0]).toContain('{"reason":"Wrong shop"}');
  });

  it("hides the record form when staff cannot pay", async () => {
    renderPage("staff", ["distributors:read"]);
    fireEvent.click(await screen.findByRole("button", { name: "Transactions Apollo Wholesale" }));
    const dialog = screen.getByRole("dialog", { name: "Apollo Wholesale transactions" });
    expect(within(dialog).getByText("Purchase bill")).toBeTruthy();
    expect(within(dialog).queryByRole("button", { name: "Record payment" })).toBeNull();
  });

  it("saves, searches, and records a payment error", async () => {
    let reject = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/payments") && method === "POST")
          return json({ detail: "Overpaid" }, 400);
        if (url.includes("/payments")) return json({ payments: [], page: 1, size: 1, total: 1 });
        if (method !== "GET") {
          return reject
            ? json({ detail: "Name is taken" }, 400)
            : json({ distributor: list.distributors[0] });
        }
        return json({
          distributors: [
            {
              ...list.distributors[0],
              transactions: [],
              email: null,
              city: null,
              state: null,
              gstin: null,
              drugLicenceNumber: null,
              paymentTerms: "",
              contactPerson: null,
              outstandingRupees: 100,
            },
            {
              ...list.distributors[1],
              active: false,
              outstandingRupees: -10,
              phone: "",
              email: null,
            },
          ],
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Inactive")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search distributors"), { target: { value: "nobody" } });
    expect(screen.getByText("No distributors match your search.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search distributors"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Add distributor" }));
    const dialog = within(screen.getByRole("dialog", { name: "Add distributor" }));
    fireEvent.change(dialog.getByLabelText("Distributor / firm name"), {
      target: { value: "New Co" },
    });
    fireEvent.change(dialog.getByLabelText("Phone number"), { target: { value: "9886012345" } });
    reject = true;
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    expect(await dialog.findByText("Name is taken")).toBeTruthy();
    reject = false;
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Edit Bengaluru Pharma Distributors" }));
    await waitFor(() =>
      expect(screen.getByLabelText("Outstanding payable")).toHaveProperty("disabled", true),
    );
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save changes" }),
    );
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(
      screen.getByRole("button", { name: "Transactions Bengaluru Pharma Distributors" }),
    );
    const statement = within(screen.getByRole("dialog"));
    fireEvent.click(statement.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-11-30" } });
    fireEvent.change(statement.getByLabelText("Amount"), { target: { value: "1" } });
    fireEvent.click(statement.getByRole("button", { name: "Record payment" }));
    expect(await statement.findByText("Overpaid")).toBeTruthy();
    fireEvent.click(statement.getByRole("button", { name: "Close" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("inactivates without update permission and shows an empty directory", async () => {
    writeSession({
      ...session,
      account: {
        ...session.account,
        pharmacyRole: "staff",
        permissions: ["distributors:read", "distributors:delete"],
      },
    });
    const fetchMock = vi.fn(async (_input: RequestInfo | URL, _init?: RequestInit) =>
      json({ distributors: [{ ...list.distributors[0], transactions: [] }] }),
    );
    vi.stubGlobal("fetch", fetchMock);
    const view = render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(
      await screen.findByRole("button", { name: "Edit Bengaluru Pharma Distributors" }),
    );
    const dialog = within(screen.getByRole("dialog"));
    expect(dialog.getByLabelText("Distributor / firm name")).toHaveProperty("disabled", false);
    fireEvent.change(dialog.getByLabelText("Distributor / firm name"), {
      target: { value: "Edited Wholesale" },
    });
    fireEvent.change(dialog.getByLabelText("Active status"), {
      target: { value: "inactive" },
    });
    fireEvent.click(dialog.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    const patch = fetchMock.mock.calls
      .map((call) => call[1])
      .find((init) => init?.method === "PATCH");
    expect(JSON.parse(String(patch?.body))).toMatchObject({
      name: "Edited Wholesale",
      active: false,
      phone: "8041237788",
    });
    view.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ distributors: [] })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("No distributors added yet.")).toBeTruthy();
  });

  it("shows a failed directory and pays from a ledger without stored lines", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Distributors are down" }, 500)),
    );
    const failed = render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Distributors are down")).toBeTruthy();
    failed.unmount();
    const source = { ...list.distributors[0], outstandingRupees: 100 };
    delete (source as { transactions?: unknown }).transactions;
    let withTotal = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/payments") && method === "POST") {
          return json({ distributor: source });
        }
        if (url.includes("/payments")) {
          const size = new URL(url).searchParams.get("size");
          if (size === "1") return json({ payments: [], page: 1, size: 1, total: 0 });
          return withTotal
            ? json({ payments: [], page: 1, size: 25, total: 4 })
            : json({ page: 1, size: 25 });
        }
        return json({ distributors: [source] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(
      await screen.findByRole("button", { name: "Edit Bengaluru Pharma Distributors" }),
    );
    await waitFor(() =>
      expect(screen.getByLabelText("Outstanding payable")).toHaveProperty("disabled", false),
    );
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Close" }));
    fireEvent.click(
      screen.getByRole("button", { name: "Transactions Bengaluru Pharma Distributors" }),
    );
    const statement = within(screen.getByRole("dialog"));
    fireEvent.change(statement.getByLabelText("Amount"), { target: { value: "1" } });
    withTotal = true;
    fireEvent.click(statement.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-01" } });
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    fireEvent.click(statement.getByRole("button", { name: "Record payment" }));
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
      await Promise.resolve();
    });
    withTotal = false;
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-11-30" } });
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    fireEvent.click(statement.getByRole("button", { name: "Record payment" }));
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
      await Promise.resolve();
    });
  });

  it("falls through when a payment page has no numeric length", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/payments"))
          return json({ payments: { length: null }, page: 1, size: 25 });
        return json(list);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DistributorsPage />
        </MemoryRouter>
      </Provider>,
    );
    const open = await screen.findByRole("button", {
      name: "Transactions Bengaluru Pharma Distributors",
    });
    fireEvent.click(open);
    await expect(
      act(async () => {
        await Promise.resolve();
        await Promise.resolve();
        await Promise.resolve();
        await Promise.resolve();
      }),
    ).rejects.toThrow();
  });
});
