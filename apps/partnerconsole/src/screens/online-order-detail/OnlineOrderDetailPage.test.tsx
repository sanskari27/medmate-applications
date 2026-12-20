import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { OnlineOrderDetailPage } from "./OnlineOrderDetailPage";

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

const settings = {
  template: "classic",
  accent: "#1B3D29",
  title: "TAX INVOICE",
  prefix: "INV-",
  signatory: "Asha Rao",
  bankLine: "",
  showBank: false,
  terms: "",
  showLogo: false,
  showStamp: false,
  logo: null,
  signature: null,
  pharmacy: {
    name: "Care Pharmacy",
    address: "12 Market Road",
    phone: "+919876543210",
    email: "owner@example.com",
    gstin: "29ABCDE1234F1Z5",
    drugLicenceNo: "DL-1",
    pharmacistName: "Asha Rao",
  },
};

function order(patch: Partial<OnlineOrder> = {}): OnlineOrder {
  return {
    id: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
    status: "CONFIRMATION_PENDING",
    statusNote: "Out of one pack",
    paymentMethod: "CASH_ON_DELIVERY",
    paymentStatus: "PENDING",
    deliveryType: "HOME_DELIVERY",
    taxTotal: "1.00",
    prescriptionFileName: "rx.pdf",
    deliveryInstructions: "Leave at the door",
    lines: [
      {
        pharmacyId: "pharmacy-1",
        productId: "p1",
        name: "Crocin",
        image: null,
        qty: 1,
        unitPrice: "10.00",
        lineTotal: "10.00",
        requiresPrescription: true,
      },
      {
        pharmacyId: "pharmacy-1",
        productId: "p2",
        name: "Bandage",
        image: null,
        qty: 1,
        unitPrice: "5.00",
        lineTotal: "5.00",
        requiresPrescription: false,
      },
    ],
    address: {
      label: "Home",
      line1: "12 Market",
      line2: "Near park",
      landmark: "Temple",
      city: "Bengaluru",
      pincode: "560001",
      receiverName: "Ada",
      receiverPhone: "9886012345",
    },
    merchandise: "15.00",
    deliveryFee: "10.00",
    discount: "5.00",
    payable: "20.00",
    createdAt: "2026-11-13T09:00:00Z",
    updatedAt: "2026-11-13T09:00:00Z",
    ...patch,
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderAt(
  path: string,
  body: unknown,
  options?: { status?: number; role?: Session["account"]["pharmacyRole"]; permissions?: string[] },
) {
  writeSession({
    ...session,
    account: {
      ...session.account,
      pharmacyRole: options?.role ?? "owner",
      permissions: options?.permissions ?? [],
    },
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? "GET";
      if (url.includes("/pharmacy/invoice-settings")) {
        return json({ success: true, data: settings });
      }
      if (method === "POST" && url.includes("/decision")) {
        if (options?.status === 400) return json({ detail: "Declined" }, 400);
        return json({ success: true, data: body });
      }
      if (options?.status === 500) return json(body, 500);
      if (url.endsWith("/online-orders") || url.includes("/online-orders?")) {
        return json({
          success: true,
          data: { orders: [body], stats: { orders: 1, active: 1, spentOnDelivered: "0.00" } },
        });
      }
      return json({ success: true, data: body });
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/plain" element={<OnlineOrderDetailPage />} />
          <Route path="/online-orders/:orderId" element={<OnlineOrderDetailPage />} />
          <Route path="/online-orders" element={<p>Order list</p>} />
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

describe("OnlineOrderDetailPage", () => {
  it("accepts a pending order and rejects with a reason", async () => {
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order());
    expect((await screen.findAllByText(/Ada/)).length).toBeGreaterThan(0);
    expect(screen.getByText("Rx required")).toBeTruthy();
    expect(screen.getByText("Out of one pack")).toBeTruthy();
    expect(screen.getByText("Leave at the door")).toBeTruthy();
    fireEvent.keyDown(window, { key: "Enter" });
    expect(screen.queryByText("Status history")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Accept order" }));
    expect(await screen.findByRole("dialog")).toBeTruthy();
    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order(), { status: 400 });
    fireEvent.click(await screen.findByRole("button", { name: "Accept order" }));
    expect(await screen.findByText("Declined")).toBeTruthy();

    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order(), { status: 400 });
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "  No stock  " },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject order" }));
    expect(await screen.findByText("Declined")).toBeTruthy();
    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order());
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "No stock" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject order" }));
    expect(await screen.findByRole("dialog")).toBeTruthy();
  });

  it("hides the decision when the order is not pending or the user cannot decide", async () => {
    renderAt("/plain", order());
    expect(screen.getByText("Loading online orders")).toBeTruthy();
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      { detail: "Missing" },
      { status: 500 },
    );
    expect((await screen.findAllByText("Missing")).length).toBeGreaterThan(0);
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      order({
        status: "ASSIGNING_RIDER",
        statusNote: null,
        discount: "0",
        address: {
          label: "",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Bea",
          receiverPhone: "9999999999",
        },
      }),
      { role: "staff", permissions: [] },
    );
    expect((await screen.findAllByText(/\+91 99999 99999/)).length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Accept order" })).toBeNull();
    fireEvent.click(screen.getByRole("tab", { name: "Invoice" }));
    expect(await screen.findByText("TAX INVOICE")).toBeTruthy();
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      order({
        address: null,
        discount: "0.00",
      }),
      { role: "staff", permissions: ["online-orders:decide"] },
    );
    expect((await screen.findAllByText(/Unknown customer/)).length).toBeGreaterThan(0);
    expect(screen.getByRole("button", { name: "Accept order" })).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Reject order" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });
});
