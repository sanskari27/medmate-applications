import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { DashboardPeriod, DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { DashboardPage } from "./DashboardPage";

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
    pharmacyRole: "staff",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function period(filled: boolean): DashboardPeriod {
  return {
    sales: {
      taxable: filled ? "50.00" : "0.00",
      cgst: filled ? "5.00" : "0.00",
      sgst: filled ? "5.00" : "0.00",
      tax: filled ? "10.00" : "0.00",
      inclusive: filled ? "60.00" : "0.00",
      cogs: filled ? "20.00" : "0.00",
      qty: filled ? 2 : 0,
    },
    purchases: {
      taxable: filled ? "70.00" : "0.00",
      cgst: filled ? "5.00" : "0.00",
      sgst: filled ? "5.00" : "0.00",
      tax: filled ? "10.00" : "0.00",
      total: filled ? "80.00" : "0.00",
      qty: filled ? 4 : 0,
    },
    expenses: filled ? "15.00" : "0.00",
  };
}

function snapshot(filled: boolean): DashboardSnapshot {
  return {
    worksheet: true,
    disclaimer: filled ? "Figures follow the worksheet." : "",
    range: "7d",
    from: "2026-11-07",
    to: "2026-11-13",
    today: {
      ...period(filled),
      ...(filled
        ? {
            cash: "50.00",
            udhaar: "10.00",
            averageBill: "30.00",
            returns: "1.00",
            netSales: "59.00",
            counterSales: "41.00",
            onlineSales: "18.00",
          }
        : {}),
    },
    window: {
      ...period(filled),
      collected: filled
        ? {
            cash: "10.00",
            upi: "4.00",
            card: "0.00",
            other: "0.00",
            udhaar: "20.00",
          }
        : { cash: "0.00", upi: "0.00", card: "0.00", other: "0.00", udhaar: "0.00" },
      ...(filled
        ? {
            buckets: [
              {
                label: "Mon",
                cash: "40.00",
                udhaar: "20.00",
                cashBills: 1,
                udhaarBills: 1,
                sales: "60.00",
                purchases: "80.00",
              },
              {
                label: "Tue",
                cash: "10.00",
                udhaar: "0.00",
                cashBills: 1,
                udhaarBills: 0,
                sales: "10.00",
                purchases: "0.00",
              },
            ],
            returns: "2.00",
            profit: { gross: "40.00", net: "25.00", margin: "66.67" },
            expenseLines: [{ category: "Rent", amount: "15.00" }],
          }
        : {}),
    },
    ...(filled ? { month: { netSales: "90.00", purchases: "40.00", expenses: "8.00" } } : {}),
    dues: {
      patients: filled ? "20.00" : "0.00",
      hospitals: filled ? "15.00" : "0.00",
      distributors: filled ? 3 : 0,
    },
    stock: {
      low: filled ? 1 : 0,
      out: filled ? 2 : 0,
      expiring: filled ? 3 : 0,
      expired: filled ? 4 : 0,
    },
    ...(filled
      ? {
          recent: [
            { number: "INV-9", patient: "Ada", tender: "cash", payable: "12.00" },
            { number: "INV-8", patient: "Bea", tender: "udhaar", payable: "8.00" },
            { number: "INV-7", patient: "Cara", tender: "credit", payable: "7.00" },
            { number: "INV-6", patient: "Dev", tender: "upi", payable: "6.00" },
            { number: "INV-5", patient: "Eve", tender: "card", payable: "5.00" },
            { number: "INV-4", patient: "Fay", tender: "wallet", payable: "4.00" },
          ],
          topSellers: [{ name: "Crocin", qty: 3, amount: "30.00" }],
        }
      : {}),
  };
}

function renderPage(body: DashboardSnapshot) {
  writeSession(session);
  const requested: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const request = input instanceof Request ? input : new Request(input, init);
      requested.push(`${request.method} ${request.url}`);
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <DashboardPage />
      </MemoryRouter>
    </Provider>,
  );
  return requested;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  sessionStorage.clear();
});

describe("DashboardPage", () => {
  it("hides cost and profit when the server does not send them", async () => {
    const body = snapshot(true);
    body.window.sales.cogs = null;
    body.window.profit = null;
    renderPage(body);
    expect(await screen.findByText("Purchase tax")).toBeTruthy();
    expect(screen.queryByText("COGS")).toBeNull();
    expect(screen.queryByText("Gross profit")).toBeNull();
    expect(screen.queryByText("Net after expenses")).toBeNull();
  });

  it("shows today's sales, dues, and stock, then reloads the range", async () => {
    const requested = renderPage(snapshot(true));
    expect(await screen.findByText(/Good (morning|afternoon|evening), Ada/)).toBeTruthy();
    expect(screen.queryByText("Figures follow the worksheet.")).toBeNull();
    expect(screen.queryByText("2026-11-07 to 2026-11-13")).toBeNull();
    expect(screen.getAllByText("₹60.00").length).toBeGreaterThan(0);
    expect(screen.getAllByText("₹80.00").length).toBeGreaterThan(0);
    expect(screen.getAllByText("₹20.00").length).toBeGreaterThan(0);
    expect(screen.getByText("Customer dues")).toBeTruthy();
    expect(screen.getByText("Hospital dues")).toBeTruthy();
    expect(screen.getByText("Distributor dues")).toBeTruthy();
    expect(screen.getByText("Low stock")).toBeTruthy();
    expect(screen.getByText("Out of stock")).toBeTruthy();
    expect(screen.getByText("Expiring")).toBeTruthy();
    expect(screen.getByText("Expired")).toBeTruthy();
    expect(screen.getByText("INV-9")).toBeTruthy();
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getAllByText("Cash").length).toBeGreaterThan(0);
    expect(screen.getByText("₹59.00")).toBeTruthy();
    expect(screen.getByText("Net Sales")).toBeTruthy();
    expect(screen.getByText("Counter Sales")).toBeTruthy();
    expect(screen.getByText("Online Sales")).toBeTruthy();
    expect(screen.getByText("₹41.00")).toBeTruthy();
    expect(screen.getByText("₹18.00")).toBeTruthy();
    expect(screen.getAllByText("Returns").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Udhaar").length).toBeGreaterThan(0);
    expect(screen.queryByText("Taxable sales")).toBeNull();
    expect(screen.queryByText("Collected today")).toBeNull();
    expect(screen.getAllByText("Collected").length).toBeGreaterThan(0);
    expect(screen.getByText("Purchase tax")).toBeTruthy();
    expect(screen.getByText("Cash ₹10.00")).toBeTruthy();
    expect(screen.getByText("Sold 2 units")).toBeTruthy();
    expect(screen.getByText("4 units purchased · tax ₹10.00")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Dashboard period" })).toBeTruthy();
    expect(screen.getByText("Crocin")).toBeTruthy();
    expect(screen.getByText("3 units")).toBeTruthy();
    expect(screen.getByText("Rent")).toBeTruthy();
    expect(screen.getByText("Gross profit")).toBeTruthy();
    expect(screen.getByText("Payment modes")).toBeTruthy();
    expect(screen.queryByText("Cash and udhaar")).toBeNull();
    expect(screen.queryByText("Collections")).toBeNull();
    expect(screen.getByText("Udhaar given")).toBeTruthy();
    expect(screen.getByText("₹4.00", { selector: "span" })).toBeTruthy();
    // Cash share leaves UPI out: 10 of 14 collected. The split bar shows the same share.
    expect(screen.getAllByText("71.43%")).toHaveLength(2);
    expect(screen.getByText("Purchases ahead by ₹10.00")).toBeTruthy();
    expect(screen.getByText("This month")).toBeTruthy();
    expect(screen.getByText("4")).toBeTruthy();
    await waitFor(() => expect(requested.some((url) => url.includes("range=month"))).toBe(true));
    expect(screen.getByRole("button", { name: "Dashboard period" }).textContent).toContain(
      "This Month",
    );
    fireEvent.click(screen.getByRole("button", { name: "Dashboard period" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    await waitFor(() =>
      expect(
        requested.some(
          (url) => url.includes("range=today") && url.includes("from=") && url.includes("to="),
        ),
      ).toBe(true),
    );
    fireEvent.click(screen.getByRole("button", { name: "Dashboard period" }));
    fireEvent.click(screen.getByRole("button", { name: "Last 30 Days" }));
    await waitFor(() => expect(requested.some((url) => url.includes("range=30d"))).toBe(true));
    fireEvent.click(screen.getByRole("button", { name: "Dashboard period" }));
    fireEvent.click(screen.getByRole("button", { name: "Last 12 Months" }));
    await waitFor(() => expect(requested.some((url) => url.includes("range=12m"))).toBe(true));
    fireEvent.click(screen.getByRole("button", { name: "Dashboard period" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    expect(screen.getByText("Pick a start and end date")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-10" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-11-01" } });
    expect(screen.getByText("Pick a start and end date")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-11-10" } });
    await waitFor(() =>
      expect(
        requested.some(
          (url) =>
            url.includes("range=custom") &&
            url.includes("from=2026-11-01") &&
            url.includes("to=2026-11-10"),
        ),
      ).toBe(true),
    );
  });

  it("marks a negative net in rose", async () => {
    const body = snapshot(true);
    body.window.profit = { gross: "40.00", net: "-5.00", margin: "66.67" };
    renderPage(body);
    expect(await screen.findByText("-₹5.00")).toBeTruthy();
  });

  it("shows zeros when nothing has been posted", async () => {
    session.account.displayName = null as unknown as string;
    renderPage(snapshot(false));
    expect(await screen.findByText(/there/)).toBeTruthy();
    session.account.displayName = "Ada";
    expect(screen.getByText("Customer dues")).toBeTruthy();
    expect(screen.getByText("Hospital dues")).toBeTruthy();
    expect(screen.getAllByText("₹0.00").length).toBeGreaterThan(0);
    expect(screen.getAllByText("0").length).toBeGreaterThan(0);
    expect(screen.getByText("No bills yet")).toBeTruthy();
    expect(screen.getByText("No sellers in this range")).toBeTruthy();
    expect(screen.getByText("No expenses in this range")).toBeTruthy();
  });

  it("shows a load error", async () => {
    writeSession({
      ...session,
      account: { ...session.account, displayName: null as unknown as string },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ detail: "Down" }), { status: 500 })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("alert")).toBeTruthy();
  });
});
