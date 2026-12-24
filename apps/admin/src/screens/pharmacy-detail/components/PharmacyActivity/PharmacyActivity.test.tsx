import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { PharmacyInsights } from "@/libs/types/pharmacy";
import { PharmacyActivity } from "./PharmacyActivity";

function insights(partial: {
  position: string;
  expenses: PharmacyInsights["commercial"]["window"]["topExpenses"];
  members: PharmacyInsights["people"]["staff"]["members"];
  cases: PharmacyInsights["cases"];
  lastSale: string | null;
  lastPurchase: string | null;
  rating: string | null;
  nps: string | null;
}): PharmacyInsights {
  return {
    range: "30d",
    from: "2026-11-01",
    to: "2026-11-30",
    commercial: {
      today: {
        netSales: "10",
        bills: 1,
        averageBill: "10",
        units: 2,
        cash: "8",
        credit: "2",
        returns: "0",
        returnCount: 0,
      },
      month: { netSales: "40", purchases: "20", expenses: "5", netProfit: "15" },
      window: {
        netSales: "40",
        bills: 3,
        averageBill: "13",
        units: 6,
        cash: "20",
        creditSales: "20",
        collected: { cash: "10", upi: "8", card: "2" },
        taxable: "36",
        cogs: "18",
        gross: "18",
        margin: "45",
        expenses: "5",
        netProfit: "13",
        returns: "1",
        returnCount: 1,
        returnRate: "2",
        topExpenses: partial.expenses,
        gst: { outward: "4", inward: "2", position: partial.position, amount: "2" },
        dues: { bills: 1, outstanding: "9", buckets: [{ bucket: "0-30", bills: 1, amount: "9" }] },
        distributorOutstanding: "3",
        lastSale: partial.lastSale,
        lastPurchase: partial.lastPurchase,
      },
    },
    stock: {
      products: 4,
      batches: 5,
      cost: "100",
      retail: "140",
      low: 1,
      out: 0,
      expiring: 1,
      expiredQty: 0,
      expiredValue: "0",
      expiringValue: "12",
      prescriptionShare: "50",
      racksInUse: 2,
      emptyRacks: 1,
      attention: [],
      expiringSoon: [],
    },
    people: {
      staff: { count: partial.members.length, disabled: 1, members: partial.members },
      employees: { active: 2, inactive: 1, fullTime: 1, partTime: 1, contract: 0 },
      patients: { buyers: 8, repeat: 3, consented: 2 },
      crm: {
        reminders: [{ kind: "refill", count: 2 }],
        pointsRedeemed: 4,
        campaigns: 1,
        reach: 20,
        rating: partial.rating,
        nps: partial.nps,
      },
      offers: { percent: 2, flat: 1, stampedLines: 3 },
    },
    cases: partial.cases,
  };
}

const full = insights({
  position: "credit",
  expenses: [{ category: "Rent", amount: "5" }],
  members: [
    { name: "Nia", disabled: false, permissions: 3 },
    { name: "Bo", disabled: true, permissions: 1 },
  ],
  cases: [
    {
      ticketNumber: 12,
      category: "billing",
      status: "open",
      assignee: "Ada",
      createdAt: "2026-11-01T00:00:00Z",
      resolvedAt: "2026-11-02T00:00:00Z",
    },
    {
      ticketNumber: 13,
      category: "stock",
      status: "open",
      assignee: " ",
      createdAt: "2026-11-03T00:00:00Z",
      resolvedAt: null,
    },
  ],
  lastSale: "2026-11-20",
  lastPurchase: null,
  rating: "4.5",
  nps: null,
});

const empty = insights({
  position: "payable",
  expenses: [],
  members: [],
  cases: [],
  lastSale: null,
  lastPurchase: "2026-11-18",
  rating: null,
  nps: "40",
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function renderActivity() {
  return render(
    <Provider store={createAppStore()}>
      <PharmacyActivity pharmacyId="pharm-1" />
    </Provider>,
  );
}

describe("PharmacyActivity", () => {
  it("shows the period choice and the load error", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    renderActivity();
    expect(screen.getByRole("group", { name: "Activity period" })).toBeTruthy();
    expect(await screen.findByText("Could not load pharmacy activity")).toBeTruthy();
  });

  it("shows the period, then the empty period after the range changes", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = input instanceof Request ? input.url : String(input);
        const body = url.includes("range=7d") ? empty : full;
        return Response.json(body);
      }),
    );
    renderActivity();
    expect(await screen.findByText("Net GST credit")).toBeTruthy();
    expect(screen.getByText("Rent")).toBeTruthy();
    expect(screen.getByText("Nia")).toBeTruthy();
    expect(screen.getByText(/disabled/)).toBeTruthy();
    expect(screen.getByText("#12 · billing · open")).toBeTruthy();
    expect(screen.getByText(/Unassigned/)).toBeTruthy();
    expect(screen.getByText("4.5")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "7 days" }));
    expect(await screen.findByText("Net GST payable")).toBeTruthy();
    expect(screen.getByText("None in this period.")).toBeTruthy();
    expect(screen.getByText("No login staff.")).toBeTruthy();
    expect(screen.getByText("No cases for this pharmacy.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "12 months" }));
    expect(await screen.findByText("Net GST credit")).toBeTruthy();
  });
});
