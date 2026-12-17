import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { act } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { OnlineOrdersPage } from "./OnlineOrdersPage";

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

function order(patch: Partial<OnlineOrder> = {}): OnlineOrder {
  return {
    id: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
    status: "CONFIRMATION_PENDING",
    statusNote: null,
    paymentMethod: "CASH",
    deliveryType: "HOME_DELIVERY",
    lines: [
      {
        pharmacyId: "pharmacy-1",
        productId: "p1",
        name: "Crocin",
        image: null,
        qty: 1,
        unitPrice: "10.00",
        lineTotal: "10.00",
        requiresPrescription: false,
      },
    ],
    address: {
      label: "Home",
      line1: "12 Market",
      line2: null,
      landmark: null,
      city: "Bengaluru",
      pincode: "560001",
      receiverName: "Ada",
      receiverPhone: "9886012345",
    },
    merchandise: "10.00",
    deliveryFee: "0.00",
    discount: "0.00",
    payable: "10.00",
    createdAt: "2026-11-13T09:00:00Z",
    updatedAt: "2026-11-13T09:00:00Z",
    ...patch,
  };
}

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function renderPage(body: unknown, status = 200) {
  const payload =
    status < 400 && Array.isArray(body)
      ? {
          success: true,
          data: {
            orders: body,
            stats: {
              orders: body.length,
              active: body.length,
              spentOnDelivered: "0.00",
            },
          },
        }
      : body;
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = (input instanceof Request ? input.method : init?.method) ?? "GET";
      if (url.includes("online-accept")) {
        return new Response(
          JSON.stringify({ success: true, data: { accept: method.toUpperCase() !== "POST" } }),
          {
            status: 200,
            headers: { "content-type": "application/json" },
          },
        );
      }
      return new Response(JSON.stringify(payload), {
        status,
        headers: { "content-type": "application/json" },
      });
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <OnlineOrdersPage />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OnlineOrdersPage", () => {
  it("lists one named order and an unknown customer", async () => {
    renderPage([
      order(),
      order({
        id: "bbbbbbbb-bbbb-cccc-dddd-eeeeeeeeeeee",
        address: { receiverPhone: "9999999999", receiverName: "Bea" } as OnlineOrder["address"],
        payable: "",
      }),
      order({
        id: "cccccccc-bbbb-cccc-dddd-eeeeeeeeeeee",
        address: null,
      }),
    ]);
    expect(await screen.findByText("Ada")).toBeTruthy();
    expect(screen.getByText("9999999999")).toBeTruthy();
    expect(screen.getByText("Bea")).toBeTruthy();
    expect(screen.getByText("Unknown customer")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
  });

  it("shows the empty queue and a load error", async () => {
    renderPage([order()]);
    expect(await screen.findByText("1 order in queue")).toBeTruthy();
    cleanup();
    renderPage([]);
    expect(await screen.findByText("No online orders waiting")).toBeTruthy();
    cleanup();
    renderPage({ detail: "Down" }, 500);
    expect(await screen.findByText("Down")).toBeTruthy();
  });

  it("reloads the queue on a timer", async () => {
    vi.useFakeTimers();
    renderPage([]);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    vi.useRealTimers();
    expect(screen.getByText("No online orders waiting")).toBeTruthy();
  });

  it("closes the shop for new online orders", async () => {
    renderPage([]);
    const box = await screen.findByLabelText("Closed for online orders");
    await waitFor(() => expect(box).toHaveProperty("disabled", false));
    fireEvent.click(box);
    await waitFor(() => expect(box).toHaveProperty("checked", true));
  });

  it("shows a store-status load error", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("online-accept")) {
          return new Response(JSON.stringify({ detail: "Desk is down" }), {
            status: 500,
            headers: { "content-type": "application/json" },
          });
        }
        return new Response(
          JSON.stringify({
            success: true,
            data: { orders: [], stats: { orders: 0, active: 0, spentOnDelivered: "0.00" } },
          }),
          { status: 200, headers: { "content-type": "application/json" } },
        );
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <OnlineOrdersPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Desk is down")).toBeTruthy();
  });

  it("shows a store-status save error", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = (input instanceof Request ? input.method : init?.method) ?? "GET";
        if (url.includes("online-accept") && method.toUpperCase() === "POST") {
          return new Response(JSON.stringify({ detail: "Cannot close" }), {
            status: 400,
            headers: { "content-type": "application/json" },
          });
        }
        if (url.includes("online-accept")) {
          return new Response(JSON.stringify({ success: true, data: { accept: true } }), {
            status: 200,
            headers: { "content-type": "application/json" },
          });
        }
        return new Response(
          JSON.stringify({
            success: true,
            data: { orders: [], stats: { orders: 0, active: 0, spentOnDelivered: "0.00" } },
          }),
          { status: 200, headers: { "content-type": "application/json" } },
        );
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <OnlineOrdersPage />
        </MemoryRouter>
      </Provider>,
    );
    const box = await screen.findByLabelText("Closed for online orders");
    await waitFor(() => expect(box).toHaveProperty("disabled", false));
    fireEvent.click(box);
    expect(await screen.findByText("Cannot close")).toBeTruthy();
  });
});
