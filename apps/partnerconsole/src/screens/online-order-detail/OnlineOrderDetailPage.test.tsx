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

function order(patch: Partial<OnlineOrder> = {}): OnlineOrder {
  return {
    id: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
    status: "CONFIRMATION_PENDING",
    statusNote: "Out of one pack",
    paymentMethod: "CASH_ON_DELIVERY",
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
    deliveryInstructions: "Ring the bell",
    customer: { accountId: "c1", phone: "9886012345", displayName: "Ada Lovelace" },
    merchandise: "15.00",
    delivery: "10.00",
    discount: "5.00",
    payable: "20.00",
    createdAt: "2026-11-13T09:00:00Z",
    updatedAt: "2026-11-13T09:00:00Z",
    ...patch,
  };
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
      if (method === "POST" && url.includes("/decision")) {
        if (options?.status === 400)
          return new Response(JSON.stringify({ detail: "Declined" }), { status: 400 });
        return new Response(JSON.stringify(body), {
          status: 200,
          headers: { "content-type": "application/json" },
        });
      }
      return new Response(JSON.stringify(body), {
        status: options?.status === 500 ? 500 : 200,
        headers: { "content-type": "application/json" },
      });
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
    expect(await screen.findByText(/Ada Lovelace/)).toBeTruthy();
    expect(screen.getByText("Rx required")).toBeTruthy();
    expect(screen.getByText("Ring the bell")).toBeTruthy();
    expect(screen.getByText("Home")).toBeTruthy();
    expect(screen.getByText("Out of one pack")).toBeTruthy();
    expect(screen.getByText(/Discount/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Accept order" }));
    expect(await screen.findByRole("link", { name: "← Online orders" })).toBeTruthy();
    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order(), { status: 400 });
    fireEvent.click(await screen.findByRole("button", { name: "Accept order" }));
    expect(await screen.findByText("Declined")).toBeTruthy();

    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order(), { status: 400 });
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "  No stock  " },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Declined")).toBeTruthy();
    cleanup();
    renderAt("/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", order());
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "No stock" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByRole("link", { name: "← Online orders" })).toBeTruthy();
  });

  it("hides the decision when the order is not pending or the user cannot decide", async () => {
    renderAt("/plain", order());
    expect(screen.getByText("Loading online order")).toBeTruthy();
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      { detail: "Missing" },
      { status: 500 },
    );
    expect(await screen.findByText("Missing")).toBeTruthy();
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      order({
        status: "DELIVERED",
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
        deliveryInstructions: null,
        customer: null,
      }),
      { role: "staff", permissions: [] },
    );
    expect((await screen.findAllByText("9999999999")).length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Accept order" })).toBeNull();
    expect(screen.queryByText("Discount")).toBeNull();
    cleanup();
    renderAt(
      "/online-orders/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
      order({
        customer: null,
        address: null,
        discount: "0.00",
      }),
      { role: "staff", permissions: ["online-orders:decide"] },
    );
    expect(await screen.findByText("Unknown")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Accept order" })).toBeTruthy();
    expect((screen.getByRole("button", { name: "Reject" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
  });
});
