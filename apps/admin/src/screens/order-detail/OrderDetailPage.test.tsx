import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import * as ordersApi from "@/store/slices/orders";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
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
          <Route path="/order-prescriptions/:orderId" element={<div>Queue</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function blob(type: string) {
  return new Response(new Blob(["bytes"], { type }), {
    status: 200,
    headers: { "content-type": type },
  });
}

function stubOrder(
  body: unknown,
  file?: Response | Promise<Response>,
  parcel?: Response | Promise<Response>,
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      if (url.includes("/parcel-photo")) return parcel ?? blob("image/png");
      if (url.includes("/file")) return file ?? blob("image/png");
      if (url.includes("/api/v1/admin/orders/")) return json(body);
      return json({ detail: "Not found" }, 404);
    }),
  );
}

function gate() {
  let release: (response: Response) => void = () => {};
  const promise = new Promise<Response>((resolve) => {
    release = resolve;
  });
  return { promise, release: (response: Response) => release(response) };
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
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
    fireEvent.click(screen.getByRole("link", { name: "← Orders" }));
    expect(screen.getByText("Orders list")).toBeTruthy();
  });

  it("shows the empty order and a load failure", async () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <OrderDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading order")).toBeTruthy();
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load this order" }, 500)),
    );
    renderPage();
    expect(await screen.findByText("Could not load this order")).toBeTruthy();
  });

  it("shows an order with no customer, address, rider, bills, or pharmacies", async () => {
    stubOrder({
      ...detail,
      order: {
        ...detail.order,
        couponCode: null,
        lines: [],
        pharmacies: [],
        address: null,
        deliveryInstructions: null,
        eta: null,
        reward: null,
        customer: null,
        events: [],
        payment: null,
      },
      rider: null,
      bills: [],
      parcelPhoto: null,
    });
    renderPage();
    expect(await screen.findByText("Unknown")).toBeTruthy();
    expect(screen.getByText(/^Placed /)).toBeTruthy();
    expect(screen.getByText("No status events yet.")).toBeTruthy();
    expect(screen.getByText("No prescription file on this order.")).toBeTruthy();
    expect(screen.getByText("No online bills linked yet.")).toBeTruthy();
    expect(screen.getByText("No delivery address on this order.")).toBeTruthy();
    expect(screen.getByText("No rider assigned yet.")).toBeTruthy();
    expect(screen.getByText("No pharmacy split on this order.")).toBeTruthy();
    expect(screen.getByText("No online payment session on this order (Upi).")).toBeTruthy();
    cleanup();

    stubOrder({
      ...detail,
      order: { ...detail.order, eta: null },
    });
    renderPage();
    expect(await screen.findByText("12 MG Road")).toBeTruthy();
    expect(screen.queryByText(/ETA/)).toBeNull();
  });

  it("shows a pending order, files, and the missing optional fields", async () => {
    const pharmacyId = "00000000-0000-4000-8000-0000000000dd";
    stubOrder({
      ...detail,
      order: {
        ...detail.order,
        status: "PRESCRIPTION_PENDING",
        statusNote: "Awaiting a clearer photo",
        couponCode: null,
        payment: null,
        reward: null,
        customer: null,
        prescriptionFileName: "rx.png",
        prescriptionContentType: "image/png",
        lines: [
          {
            pharmacyId: "missing-pharmacy",
            productId: "med-img",
            name: "Ibuprofen",
            image: "https://cdn.example/med.png",
            qty: 1,
            unitPrice: "15.00",
            lineTotal: "15.00",
            requiresPrescription: true,
          },
        ],
        pharmacies: [
          {
            pharmacyId,
            name: null,
            distanceKm: null,
            drugLicenceNo: null,
            pharmacistName: null,
            merchandise: "5.00",
            delivery: "0.00",
            discount: "0.00",
            payable: "5.00",
          },
        ],
        address: {
          label: "",
          line1: "12 MG Road",
          line2: "Floor 2",
          landmark: "Near park",
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Neel",
          receiverPhone: "919811111111",
        },
        deliveryInstructions: null,
        eta: { distanceKm: null, minutesLow: null, minutesHigh: null },
        events: [{ status: "PRESCRIPTION_PENDING", occurredAt: "2026-03-01T10:00:00Z" }],
      },
      rider: { accountId: "rider", phone: null, displayName: null },
      bills: [{ pharmacyId, number: "ONL-2", payable: "5.00", soldAt: "2026-03-01T11:00:00Z" }],
      parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
    });
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    expect(screen.getByRole("img", { name: "seal.png" })).toBeTruthy();
    expect(screen.getByText("Open prescription queue")).toBeTruthy();
    expect(screen.getByText("Awaiting a clearer photo")).toBeTruthy();
    expect(screen.getByText("Rx required")).toBeTruthy();
    expect(screen.getByText("missing-pharmacy")).toBeTruthy();
    expect(screen.getAllByText("Pharmacy").length).toBeGreaterThan(0);
    expect(screen.getByText("Pharmacist unknown")).toBeTruthy();
    expect(screen.getByText("No licence on file")).toBeTruthy();
    expect(screen.getByText(/Floor 2/)).toBeTruthy();
    expect(screen.getByText(/Neel · /)).toBeTruthy();
    expect(screen.getAllByText("919811111111").length).toBeGreaterThan(0);
    expect(document.querySelector("img[src='https://cdn.example/med.png']")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Open prescription queue" }));
    expect(screen.getByText("Queue")).toBeTruthy();
  });

  it("previews a pdf prescription and a non-image parcel photo", async () => {
    stubOrder(
      {
        ...detail,
        order: {
          ...detail.order,
          prescriptionFileName: "rx.pdf",
          prescriptionContentType: "application/pdf",
        },
        parcelPhoto: { fileName: "seal.pdf", contentType: "application/pdf" },
      },
      blob("application/pdf"),
      blob("application/pdf"),
    );
    renderPage();
    expect(await screen.findByTitle("rx.pdf")).toBeTruthy();
    expect(await screen.findByText("This photo cannot be previewed.")).toBeTruthy();
  });

  it("says when a prescription file cannot be previewed", async () => {
    stubOrder({
      ...detail,
      order: {
        ...detail.order,
        prescriptionFileName: "rx.txt",
        prescriptionContentType: "text/plain",
      },
    });
    renderPage();
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
  });

  it("shows file and parcel read failures", async () => {
    stubOrder(
      {
        ...detail,
        order: {
          ...detail.order,
          prescriptionFileName: "rx.png",
          prescriptionContentType: "image/png",
        },
        parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
      },
      json({ detail: "Missing rx" }, 500),
      json({ detail: "Missing photo" }, 500),
    );
    renderPage();
    expect(await screen.findByText("Missing rx")).toBeTruthy();
    expect(screen.getByText("Missing photo")).toBeTruthy();
  });

  it("uses the fallback when a file read rejects with a non-string", async () => {
    vi.spyOn(ordersApi, "readOrderPrescriptionFile").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject({ nope: true }) })) as never,
    );
    vi.spyOn(ordersApi, "readParcelPhoto").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject(12) })) as never,
    );
    stubOrder({
      ...detail,
      order: {
        ...detail.order,
        prescriptionFileName: "rx.png",
        prescriptionContentType: "image/png",
      },
      parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
    });
    renderPage();
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    expect(screen.getByText("Could not open the sealed parcel photo")).toBeTruthy();
  });

  it("ignores a file response that arrives after the page closes", async () => {
    const file = gate();
    const parcel = gate();
    stubOrder(
      {
        ...detail,
        order: {
          ...detail.order,
          prescriptionFileName: "rx.png",
          prescriptionContentType: "image/png",
        },
        parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
      },
      file.promise,
      parcel.promise,
    );
    const view = renderPage();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    view.unmount();
    await act(async () => {
      file.release(blob("image/png"));
      parcel.release(blob("image/png"));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });

    const lateFile = gate();
    const lateParcel = gate();
    stubOrder(
      {
        ...detail,
        order: {
          ...detail.order,
          prescriptionFileName: "rx.png",
          prescriptionContentType: "image/png",
        },
        parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
      },
      lateFile.promise,
      lateParcel.promise,
    );
    const again = renderPage();
    expect(await screen.findByText("Opening photo")).toBeTruthy();
    again.unmount();
    await act(async () => {
      lateFile.release(json({ detail: "too late" }, 500));
      lateParcel.release(json({ detail: "too late" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
  });
});
