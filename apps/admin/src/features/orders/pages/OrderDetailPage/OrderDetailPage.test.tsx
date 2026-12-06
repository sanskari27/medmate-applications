import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { SESSION_STORAGE_KEY } from "@/constants";
import type { Session } from "@/types";
import { OrderDetailPage } from "./OrderDetailPage";

const orderId = "00000000-0000-4000-8000-0000000000aa";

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

const detail = {
  order: {
    id: orderId,
    status: "DELIVERED",
    statusNote: null,
    riderAccountId: "00000000-0000-4000-8000-0000000000bb",
    paymentMethod: "UPI",
    deliveryType: "INSTANT",
    couponCode: "SAVE10",
    prescriptionUploadId: null,
    prescriptionFileName: null,
    prescriptionContentType: null,
    lines: [
      {
        pharmacyId: "00000000-0000-4000-8000-0000000000dd",
        productId: "med-a",
        name: "Paracetamol",
        image: null,
        qty: 2,
        unitPrice: "20.00",
        lineTotal: "40.00",
        requiresPrescription: false,
      },
    ],
    pharmacies: [
      {
        pharmacyId: "00000000-0000-4000-8000-0000000000dd",
        name: "Care Pharmacy",
        distanceKm: 1.2,
        drugLicenceNo: "DL-1",
        pharmacistName: "Dr Kim",
        merchandise: "40.00",
        delivery: "10.00",
        discount: "0.00",
        payable: "50.00",
      },
    ],
    address: {
      label: "home",
      line1: "12 MG Road",
      line2: null,
      landmark: null,
      city: "Bengaluru",
      pincode: "560001",
      receiverName: "Ria",
      receiverPhone: "919800000000",
    },
    deliveryInstructions: "Call on arrival",
    eta: { distanceKm: 1.2, minutesLow: 20, minutesHigh: 35 },
    reward: { earned: 5, walletBalance: 20 },
    customer: {
      accountId: "00000000-0000-4000-8000-0000000000cc",
      phone: "919800000000",
      displayName: "Ria",
    },
    currency: "INR",
    merchandise: "40.00",
    delivery: "10.00",
    discount: "0.00",
    taxTotal: "0.00",
    platformFee: "2.00",
    handlingFee: "1.00",
    codFee: "0.00",
    instantFee: "5.00",
    payable: "58.00",
    createdAt: "2026-03-01T10:00:00Z",
    updatedAt: "2026-03-01T12:00:00Z",
    events: [
      { status: "CONFIRMATION_PENDING", occurredAt: "2026-03-01T10:00:00Z" },
      { status: "DELIVERED", occurredAt: "2026-03-01T12:00:00Z" },
    ],
    payment: {
      provider: "cashfree",
      status: "PAID",
      environment: "sandbox",
      orderId: "cf-1",
      sessionId: null,
    },
    deliveryOtp: "4821",
  },
  rider: {
    accountId: "00000000-0000-4000-8000-0000000000bb",
    phone: "919800000001",
    displayName: "Rider One",
  },
  bills: [
    {
      pharmacyId: "00000000-0000-4000-8000-0000000000dd",
      number: "ONL-1",
      payable: "50.00",
      soldAt: "2026-03-01T11:00:00Z",
    },
  ],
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
      <MemoryRouter initialEntries={[`/orders/${orderId}`]}>
        <Routes>
          <Route path="/orders/:orderId" element={<OrderDetailPage />} />
          <Route path="/orders" element={<div>Orders list</div>} />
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

describe("OrderDetailPage", () => {
  it("renders timeline, fees, pharmacies, rider, and bills", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes(`/api/v1/admin/orders/${orderId}`)) return json(detail);
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByText("Timeline")).toBeTruthy();
    expect(screen.getAllByText("Delivered").length).toBeGreaterThan(0);
    expect(screen.getByText("Platform fee")).toBeTruthy();
    expect(screen.getByText("₹2.00")).toBeTruthy();
    expect(screen.getAllByText("Care Pharmacy").length).toBeGreaterThan(0);
    expect(screen.getByText("Dr Kim")).toBeTruthy();
    expect(screen.getByText("Paracetamol")).toBeTruthy();
    expect(screen.getByText("Rider One")).toBeTruthy();
    expect(screen.getByText("919800000001")).toBeTruthy();
    expect(screen.getByText("ONL-1")).toBeTruthy();
    expect(screen.getByText("cf-1")).toBeTruthy();
    expect(screen.getByText("Call on arrival")).toBeTruthy();
    expect(screen.getByText("Delivery OTP")).toBeTruthy();
    expect(screen.getByText("4821")).toBeTruthy();
    expect(screen.getByText("No sealed parcel photo on this order.")).toBeTruthy();
  });
});
