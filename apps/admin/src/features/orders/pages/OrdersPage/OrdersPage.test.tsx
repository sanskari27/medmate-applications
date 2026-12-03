import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { SESSION_STORAGE_KEY } from "@/constants";
import type { Session } from "@/types";
import { OrdersPage } from "./OrdersPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const order = {
  id: "00000000-0000-4000-8000-0000000000aa",
  status: "DELIVERED",
  statusNote: null,
  createdAt: "2026-03-01T10:00:00Z",
  updatedAt: "2026-03-01T12:00:00Z",
  customerPhone: "919800000000",
  customerName: "Ria",
  city: "Bengaluru",
  pincode: "560001",
  pharmacyNames: ["Care Pharmacy"],
  lineCount: 2,
  requiresPrescription: true,
  deliveryType: "INSTANT",
  paymentMethod: "UPI",
  paymentStatus: "PAID",
  couponCode: "SAVE10",
  riderAssigned: true,
  merchandise: "100.00",
  discount: "10.00",
  payable: "90.00",
  currency: "INR",
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/orders"]}>
        <Routes>
          <Route path="/orders" element={<OrdersPage />} />
          <Route path="/orders/:orderId" element={<div>Opened detail</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OrdersPage", () => {
  it("lists order rows and opens detail", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      if (url.includes("/api/v1/admin/orders")) {
        return json({
          orders: [order],
          page: 1,
          size: 25,
          total: 1,
          counts: { DELIVERED: 1 },
        });
      }
      return json({ detail: "Not found" }, 404);
    });
    vi.stubGlobal("fetch", fetchMock);

    renderPage();
    expect(await screen.findByRole("link", { name: "00000000" })).toBeTruthy();
    expect(screen.getByText("919800000000")).toBeTruthy();
    expect(screen.getByText("Care Pharmacy")).toBeTruthy();
    expect(screen.getByText("₹90.00")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "00000000" }));
    expect(await screen.findByText("Opened detail")).toBeTruthy();
  });

  it("sends status filter when a count chip is pressed", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      if (url.includes("/api/v1/admin/orders")) {
        return json({
          orders: [],
          page: 1,
          size: 25,
          total: 0,
          counts: { CONFIRMATION_PENDING: 3 },
        });
      }
      return json({ detail: "Not found" }, 404);
    });
    vi.stubGlobal("fetch", fetchMock);

    renderPage();
    expect(await screen.findByText("No orders match these filters.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Confirmation Pending/i }));
    await waitFor(() => {
      const urls = fetchMock.mock.calls.map((call) => requestUrl(call[0] as RequestInfo));
      expect(urls.some((url) => url.includes("status=CONFIRMATION_PENDING"))).toBe(true);
    });
  });

  it("shows a problem detail when the list fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/admin/orders")) {
          return json({ detail: "Orders are unavailable" }, 500);
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByText("Orders are unavailable")).toBeTruthy();
  });
});
