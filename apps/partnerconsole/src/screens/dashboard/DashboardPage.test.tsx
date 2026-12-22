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
      ...(filled ? { cash: "50.00", udhaar: "10.00", averageBill: "30.00", returns: "1.00" } : {}),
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
          recent: [{ number: "INV-9", patient: "Ada", tender: "cash", payable: "12.00" }],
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
  it("shows today's sales, dues, and stock, then reloads the range", async () => {
    const requested = renderPage(snapshot(true));
    expect(await screen.findByText("Figures follow the worksheet.")).toBeTruthy();
    expect(screen.getByText(/Good (morning|afternoon|evening), Ada/)).toBeTruthy();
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
    expect(screen.getByText("Ada · cash")).toBeTruthy();
    expect(screen.getByText("Crocin")).toBeTruthy();
    expect(screen.getByText("3 units")).toBeTruthy();
    expect(screen.getByText("Rent")).toBeTruthy();
    expect(screen.getByText("Gross profit")).toBeTruthy();
    expect(screen.getByText("Payment modes")).toBeTruthy();
    expect(screen.queryByText("Cash and udhaar")).toBeNull();
    expect(screen.queryByText("Collections")).toBeNull();
    expect(screen.getByText("Udhaar · ₹20.00")).toBeTruthy();
    expect(screen.getByText("UPI · ₹4.00")).toBeTruthy();
    expect(screen.getByText("This month")).toBeTruthy();
    expect(screen.getByText("4")).toBeTruthy();
    await waitFor(() =>
      expect(requested.some((url) => url.includes("range=this-month"))).toBe(true),
    );
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("option", { name: /Last 30 Days/ }));
    await waitFor(() => expect(requested.some((url) => url.includes("range=last-30"))).toBe(true));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("option", { name: /Last 365 Days/ }));
    await waitFor(() => expect(requested.some((url) => url.includes("range=last-365"))).toBe(true));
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
