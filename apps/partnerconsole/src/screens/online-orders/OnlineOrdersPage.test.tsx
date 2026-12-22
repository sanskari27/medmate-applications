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

function renderPage(body: unknown, status = 200, path = "/") {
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
      <MemoryRouter initialEntries={[path]}>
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
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
    fireEvent.click(screen.getByRole("button", { name: "Assigning" }));
    fireEvent.change(screen.getByLabelText("Search orders"), { target: { value: "Ada" } });
    fireEvent.click(screen.getByRole("button", { name: "More filters" }));
    fireEvent.change(screen.getByLabelText("Delivery"), { target: { value: "INSTANT" } });
    fireEvent.change(screen.getByLabelText("Payment method"), { target: { value: "UPI" } });
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "PAID" } });
    fireEvent.change(screen.getByLabelText("Prescription"), { target: { value: "required" } });
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("option", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-12-31" } });
    fireEvent.change(screen.getByLabelText("City or pincode"), { target: { value: "560001" } });
    fireEvent.change(screen.getByLabelText("Min payable"), { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Max payable"), { target: { value: "50" } });
    fireEvent.click(screen.getByRole("button", { name: "Clear all" }));
    fireEvent.click(screen.getByRole("button", { name: "Assigning" }));
    fireEvent.change(screen.getByLabelText("Delivery"), { target: { value: "INSTANT" } });
    fireEvent.change(screen.getByLabelText("Payment method"), { target: { value: "UPI" } });
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "PAID" } });
    fireEvent.change(screen.getByLabelText("Prescription"), { target: { value: "required" } });
    fireEvent.change(screen.getByLabelText("City or pincode"), { target: { value: "560001" } });
    fireEvent.change(screen.getByLabelText("Min payable"), { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Max payable"), { target: { value: "50" } });
    fireEvent.click(screen.getByRole("button", { name: "AssigningRemove" }));
    fireEvent.click(screen.getByRole("button", { name: "INSTANTRemove" }));
    fireEvent.click(screen.getByRole("button", { name: "UPIRemove" }));
    fireEvent.click(screen.getByRole("button", { name: "PAIDRemove" }));
    fireEvent.click(screen.getByRole("button", { name: "requiredRemove" }));
    fireEvent.click(screen.getByRole("button", { name: "560001Remove" }));
    fireEvent.click(screen.getByText("Amount 1–50"));
    fireEvent.change(screen.getByLabelText("Min payable"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Max payable"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Max payable"), { target: { value: "50" } });
    expect(await screen.findByText("Amount …–50")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Max payable"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Delivery"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Payment method"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Prescription"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("City or pincode"), { target: { value: "" } });
  }, 15_000);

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
    renderPage([], 200, "/?status=WEIRD");
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    vi.useRealTimers();
    expect(screen.getByText("No online orders waiting")).toBeTruthy();
  });
});
