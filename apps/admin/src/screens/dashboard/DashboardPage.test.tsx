import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { createAppStore } from "@/store";
import { sessionStarted } from "@/store/slices/auth";
import { DashboardPage } from "./DashboardPage";
import { rightsOf } from "../../../test-rights";

const session = (accountType: "admin" | "staff", subtypes: string[]): Session => ({
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType,
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: "approved",
    rejection: null,
    subtypes,
    permissions: [],
    rights: rightsOf(...(accountType === "admin" ? ["admin"] : subtypes)),
    pinSetupRequired: false,
  },
});

function fleet(filled: boolean) {
  const count = filled ? [{ label: "Approved", count: 1 }] : [];
  const rank = filled ? [{ pharmacyId: "p1", name: "Care", value: "10" }] : [];
  return {
    outlets: [],
    flagsEnabled: { eInvoicing: 0, looseSelling: 0, note: "note" },
    board: {
      total: 1,
      approved: filled ? 1 : 0,
      pendingCompliance: 0,
      pendingAdmin: 0,
      rejected: 0,
      other: 0,
      onlineOrders: 0,
      kiosk: 0,
      eInvoicing: 0,
      looseSelling: 0,
      lowStockAlerts: 0,
      openSupport: 0,
      dormant: filled ? 1 : 0,
      daysToSubmit: null,
      byStatus: count,
      byType: count,
      byCity: count,
      byRegistration: count,
      payable: rank,
      tickets: rank,
      quiet: filled ? [{ pharmacyId: "p1", name: "Care" }] : [],
    },
  };
}

function renderPage(accountType: "admin" | "staff", subtypes: string[], body: unknown) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => new Response(JSON.stringify(body), { status: 200 })),
  );
  const store = createAppStore();
  store.dispatch(sessionStarted({ session: session(accountType, subtypes), pinReset: false }));
  return render(
    <Provider store={store}>
      <MemoryRouter>
        <DashboardPage />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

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

  it("lists empty and populated fleet sections for an admin", async () => {
    const empty = renderPage("admin", [], fleet(false));
    expect((await screen.findAllByText("None yet.")).length).toBeGreaterThan(0);
    empty.unmount();
    vi.unstubAllGlobals();

    renderPage("admin", [], fleet(true));
    expect((await screen.findAllByRole("link", { name: "Care" })).length).toBeGreaterThan(0);
    expect(screen.getByRole("heading", { name: "Highest payable" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Feature adoption" })).toBeTruthy();
    vi.unstubAllGlobals();
  });

  it("hides money for support staff and shows nothing for an unknown subtype", async () => {
    const support = renderPage("staff", ["support"], fleet(true));
    expect(await screen.findByRole("heading", { name: "Most open tickets" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Highest payable" })).toBeNull();
    expect(screen.queryByRole("heading", { name: "Feature adoption" })).toBeNull();
    support.unmount();
    vi.unstubAllGlobals();

    const compliance = renderPage("staff", ["compliance"], fleet(true));
    expect(await screen.findByRole("heading", { name: "Registration" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Feature adoption" })).toBeNull();
    compliance.unmount();
    vi.unstubAllGlobals();

    const sales = renderPage("staff", ["sales"], fleet(true));
    expect(await screen.findByRole("heading", { name: "City" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Highest payable" })).toBeNull();
    expect(
      screen.queryByRole("heading", { name: "Approved with no sale since approval" }),
    ).toBeNull();
    sales.unmount();
    vi.unstubAllGlobals();

    renderPage("staff", ["other"], fleet(true));
    expect(await screen.findByText("No fleet stats for this role.")).toBeTruthy();
    vi.unstubAllGlobals();
  });
});
