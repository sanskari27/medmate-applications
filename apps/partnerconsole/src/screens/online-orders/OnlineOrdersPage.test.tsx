import { cleanup, fireEvent, render, screen } from "@testing-library/react";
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
    vi.fn(
      async () =>
        new Response(JSON.stringify(payload), {
          status,
          headers: { "content-type": "application/json" },
        }),
    ),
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
    expect(screen.getByText("+91 99999 99999")).toBeTruthy();
    expect(screen.getByText("Bea")).toBeTruthy();
    expect(screen.getByText("Unknown customer")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
    fireEvent.click(screen.getAllByText("Home Delivery")[0]!);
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
});
