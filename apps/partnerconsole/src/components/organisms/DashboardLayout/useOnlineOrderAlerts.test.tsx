import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import { loadOnlineOrders } from "@/store/slices/onlineOrders";
import type { Session } from "@/libs/types";
import type { NavEntry } from "../Sidebar";
import { useOnlineOrderAlerts, withOnlineBadge } from "./useOnlineOrderAlerts";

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

const online: NavEntry = {
  path: "/online-orders",
  label: "Online Orders",
  title: "Online Orders",
  sub: "Queue",
  icon: <span>O</span>,
};

function Probe({ items }: { items: NavEntry[] }) {
  const next = useOnlineOrderAlerts(items);
  const badge = next.find((item) => item.path === "/online-orders")?.badge;
  return <div>{badge ?? "none"}</div>;
}

function json(body: unknown) {
  return new Response(JSON.stringify(body), {
    status: 200,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("useOnlineOrderAlerts", () => {
  it("leaves nav alone when online orders are hidden", () => {
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <Probe items={[{ ...online, path: "/dashboard" }]} />
      </Provider>,
    );
    expect(screen.getByText("none")).toBeTruthy();
  });

  it("badges confirmation-pending orders", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          success: true,
          data: {
            orders: [{ id: "1", status: "CONFIRMATION_PENDING", lines: [] }],
            stats: { orders: 1, active: 1, spentOnDelivered: "0.00" },
          },
        }),
      ),
    );
    const store = createAppStore();
    render(
      <Provider store={store}>
        <Probe items={[online, { ...online, path: "/dashboard" }]} />
      </Provider>,
    );
    void store.dispatch(loadOnlineOrders());
    expect(await screen.findByText("1")).toBeTruthy();
  });

  it("shows no badge when the queue is empty", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          success: true,
          data: { orders: [], stats: { orders: 0, active: 0, spentOnDelivered: "0.00" } },
        }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <Probe items={[online]} />
      </Provider>,
    );
    expect(await screen.findByText("none")).toBeTruthy();
  });

  it("stamps a badge only on the online-orders item", () => {
    const home = { ...online, path: "/dashboard" };
    expect(withOnlineBadge([online, home], 0)).toEqual([online, home]);
    expect(withOnlineBadge([online, home], 4)[0]?.badge).toBe(4);
    expect(withOnlineBadge([online, home], 4)[1]?.badge).toBeUndefined();
  });
});
