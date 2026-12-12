import { render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { DashboardPage } from "./DashboardPage";

const emptyLists = {
  byStatus: [] as { label: string; count: number }[],
  byType: [],
  byCity: [],
  byState: [],
  byIndustry: [],
  byRegistration: [],
  byBusinessType: [],
};

function fleet(filled: boolean) {
  const count = filled ? [{ label: "Approved", count: 1 }] : [];
  const rank = filled ? [{ pharmacyId: "p1", name: "Care", value: "10" }] : [];
  return {
    total: 1,
    status: {
      approved: 1,
      blocked: 0,
      complianceReview: 0,
      finalReview: 0,
      incomplete: 0,
      rejected: 0,
    },
    ...emptyLists,
    byStatus: count,
    byType: count,
    byCity: count,
    byState: count,
    byIndustry: count,
    byRegistration: count,
    byBusinessType: count,
    features: {
      pharmacies: 1,
      onlineOrders: 0,
      kiosk: 0,
      eInvoicing: 0,
      looseSelling: 0,
      lowStockAlerts: 0,
    },
    timing: { daysToSubmit: null, daysToDecision: null },
    dormant: {
      total: filled ? 1 : 0,
      pharmacies: filled ? [{ pharmacyId: "p1", name: "Care", approvedAt: "2026-01-01" }] : [],
    },
    support: { open: 0, medianResolveHours: null },
    rankingRange: "30d",
    rankings: {
      sales: rank,
      credit: rank,
      returns: rank,
      expiring: rank,
      tickets: rank,
    },
  };
}

describe("DashboardPage", () => {
  it("shows the fleet heading and the load failure", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Could not load pharmacies")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Pharmacy fleet" })).toBeTruthy();
    vi.unstubAllGlobals();
  });

  it("lists empty and populated fleet sections", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify(fleet(false)), { status: 200 })),
    );
    const empty = render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </Provider>,
    );
    expect((await screen.findAllByText("None yet.")).length).toBeGreaterThan(0);
    empty.unmount();
    vi.unstubAllGlobals();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify(fleet(true)), { status: 200 })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </Provider>,
    );
    expect((await screen.findAllByRole("link", { name: "Care" })).length).toBeGreaterThan(0);
    expect(screen.getByText("10%")).toBeTruthy();
    vi.unstubAllGlobals();
  });
});
