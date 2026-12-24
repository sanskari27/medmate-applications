import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { file, json, openPage, reasonCodes, serve } from "../../../test-page";
import { OrderDetailPage } from "./OrderDetailPage";

const orderId = "00000000-0000-4000-8000-0000000000aa";
const pharmacyId = "00000000-0000-4000-8000-0000000000dd";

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
        pharmacyId: pharmacyId,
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
        pharmacyId: pharmacyId,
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
    reward: { earned: 0, walletBalance: 20 },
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
      pharmacyId: pharmacyId,
      number: "ONL-1",
      payable: "50.00",
      soldAt: "2026-03-01T11:00:00Z",
    },
  ],
};

type Files = { rx?: () => Response; parcel?: () => Response };

function show(
  body: unknown | (() => unknown),
  {
    role = "admin",
    tab = "",
    act,
    rx = () => file("image/png"),
    parcel = () => file("image/png"),
  }: Files & { role?: string; tab?: string; act?: () => Response } = {},
) {
  const calls = serve((url, request) => {
    if (request.method === "POST") return act!();
    if (url.pathname.includes("/parcel-photo")) return parcel();
    if (url.pathname.includes("/file")) return rx();
    if (url.pathname.includes("/staff/role-guide")) return json(guide);
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    return json(typeof body === "function" ? body() : body);
  });
  const page = openPage(
    `/orders/${orderId}${tab && `?tab=${tab}`}`,
    { "/orders/:orderId": <OrderDetailPage /> },
    role,
  );
  return { ...page, calls, sent: () => calls.filter(([line]) => line.startsWith("POST")) };
}

const guide = {
  roles: [
    { key: "pharmacist", label: "Pharmacist" },
    { key: "admin", label: "Admin" },
  ],
  rights: [{ key: "prescriptions:act", area: "Prescriptions", roles: ["pharmacist", "admin"] }],
};

const withOrder = (
  order: Partial<Record<keyof typeof detail.order, unknown>> & object,
  more = {},
) => ({
  ...detail,
  ...more,
  order: { ...detail.order, ...order },
});
const picture = { prescriptionFileName: "rx.png", prescriptionContentType: "image/png" };
const openTab = (name: string) => fireEvent.click(screen.getByRole("link", { name }));
const button = (name: string) => screen.findByRole("button", { name });

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OrderDetailPage", () => {
  // 01 AC-1 and 05 rule 9
  it.each(["pharmacist", "finance", "compliance"])(
    "shows an order without actions or the delivery code to %s",
    async (role) => {
      show(withOrder({ status: "PLACED" }), { role });
      expect(await screen.findByText("Timeline")).toBeTruthy();
      expect(screen.queryByText("Delivery code")).toBeNull();
      expect(screen.queryByText("4821")).toBeNull();
      expect(screen.queryByRole("button")).toBeNull();
    },
  );

  it("shows the order, its people and its money", async () => {
    show(detail);
    expect(await screen.findByRole("heading", { level: 1, name: "Order 000000" })).toBeTruthy();
    expect(screen.getAllByText("Delivered")).toHaveLength(2);
    expect(screen.getAllByRole("link", { name: "Care Pharmacy" })[0]!.getAttribute("href")).toBe(
      `/pharmacies/${pharmacyId}`,
    );
    expect(screen.getByText("Dr Kim")).toBeTruthy();
    expect(screen.getByText("Paracetamol")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Rider One" })).toBeTruthy();
    expect(screen.getByText("919800000001")).toBeTruthy();
    expect(screen.getByText("Call on arrival")).toBeTruthy();
    expect(screen.getByText("Wallet balance")).toBeTruthy();
    expect(screen.getByText("20–35 min · 1.2 km")).toBeTruthy();
    expect(screen.getByText("4821")).toBeTruthy();
    // 05: a delivered order cannot change.
    expect(screen.queryByRole("button", { name: "Cancel order" })).toBeNull();
    openTab("Money");
    expect(screen.getByText("Platform fee")).toBeTruthy();
    expect(screen.getByText("₹2.00")).toBeTruthy();
    expect(screen.getByRole("rowheader", { name: "ONL-1" })).toBeTruthy();
    expect(screen.getByText("cf-1")).toBeTruthy();
    openTab("Files");
    expect(screen.getByText("No sealed parcel photo on this order.")).toBeTruthy();
    expect(screen.getByText("No prescription file on this order.")).toBeTruthy();
  });

  // 04 rule 2
  it("shows the rider as text to a role that cannot open riders", async () => {
    show(withOrder({ eta: null }), { role: "support" });
    expect(await screen.findByText("Rider One")).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Rider One" })).toBeNull();
  });

  it("waits for the order, and shows why it could not load", async () => {
    serve(() => json({ detail: "Order was not found" }, 404));
    openPage("/bare", { "/bare": <OrderDetailPage /> });
    expect(screen.getByText("Loading order")).toBeTruthy();
    cleanup();
    openPage(`/orders/${orderId}`, { "/orders/:orderId": <OrderDetailPage /> });
    expect(await screen.findByText("Order was not found")).toBeTruthy();
  });

  it("shows an order with no customer, address, rider, bills, or pharmacies", async () => {
    const empty = withOrder(
      {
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
      { rider: null, bills: [], parcelPhoto: null },
    );
    show(empty);
    expect(await screen.findByText("No status events yet.")).toBeTruthy();
    expect(screen.getByText(/^Placed /)).toBeTruthy();
    expect(screen.getByText("No delivery address on this order.")).toBeTruthy();
    expect(screen.getByText("No rider assigned yet.")).toBeTruthy();
    expect(screen.getByText("No pharmacy split on this order.")).toBeTruthy();
    openTab("Money");
    expect(screen.getByText("No online bills linked yet.")).toBeTruthy();
    expect(screen.getByText("No online payment session on this order (UPI).")).toBeTruthy();
  });

  it("shows a pending order with its warnings and missing fields", async () => {
    const pending = withOrder(
      {
        ...picture,
        status: "PRESCRIPTION_PENDING",
        statusNote: "Awaiting a clearer photo",
        customer: null,
        lines: [
          {
            ...detail.order.lines[0],
            pharmacyId: "missing-pharmacy",
            image: "https://cdn.example/med.png",
            unitPrice: "15.00",
            requiresPrescription: true,
          },
        ],
        pharmacies: [
          {
            ...detail.order.pharmacies[0],
            name: null,
            distanceKm: null,
            drugLicenceNo: null,
            pharmacistName: null,
          },
        ],
        address: {
          ...detail.order.address,
          label: "",
          line2: "Floor 2",
          landmark: "Near park",
          receiverName: "Neel",
          receiverPhone: "919811111111",
        },
        eta: { distanceKm: null, minutesLow: null, minutesHigh: null },
      },
      {
        rider: { accountId: "rider", phone: null, displayName: null },
        bills: [{ ...detail.bills[0], pharmacyId: "gone" }],
        parcelPhoto: { fileName: "seal.png", contentType: "image/png" },
      },
    );
    show(pending);
    expect(await screen.findByText("Awaiting a clearer photo")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Review the prescription" }).getAttribute("href")).toBe(
      `/order-prescriptions/${orderId}`,
    );
    expect(screen.getByText("₹15.00 each · Rx required")).toBeTruthy();
    expect(screen.getByRole("link", { name: "missing-pharmacy" })).toBeTruthy();
    expect(screen.getByText("Pharmacist unknown")).toBeTruthy();
    expect(screen.getByText("No licence on file")).toBeTruthy();
    expect(screen.getByText(/Floor 2, Near park/)).toBeTruthy();
    expect(screen.getByText(/^Neel · 919811111111 · Placed/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open rider" })).toBeTruthy();
    expect(document.querySelector("img[src='https://cdn.example/med.png']")).toBeTruthy();
    openTab("Money");
    expect(screen.getByText("gone")).toBeTruthy();
    openTab("Files");
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    expect(await screen.findByRole("img", { name: "seal.png" })).toBeTruthy();
  });

  // 01 AC-8: the server refuses the file to a role without the right, so the page never asks for it.
  it.each([
    ["finance", false],
    ["support", false],
    ["compliance", false],
    ["pharmacist", true],
    ["admin", true],
  ])("opens the prescription file for %s: %s", async (role, opens) => {
    const { calls } = show(withOrder(picture), { role, tab: "files" });
    if (opens) {
      expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    } else {
      expect(
        await screen.findByText(
          /This order has a prescription\. The file is for Pharmacist or Admin\./,
        ),
      ).toBeTruthy();
    }
    expect(calls.some(([line]) => line.includes("/file/"))).toBe(opens);
    expect(calls.some(([line]) => line.includes("/staff/role-guide"))).toBe(!opens);
  });

  it("shows every page of the prescription", async () => {
    const { calls } = show(withOrder({ ...picture, prescriptionPages: 2 } as object), {
      tab: "files",
    });
    expect(await screen.findByRole("img", { name: "rx.png, page 2" })).toBeTruthy();
    expect(screen.getByText("Page 2 of 2")).toBeTruthy();
    expect(calls.some(([line]) => line.endsWith("/file/1"))).toBe(true);
  });

  it("says when a file cannot be opened or previewed", async () => {
    const parcelPhoto = { fileName: "seal.png", contentType: "image/png" };
    show(withOrder(picture, { parcelPhoto }), {
      tab: "files",
      rx: () => json({ detail: "Missing rx" }, 500),
      parcel: () => json({ detail: "Missing photo" }, 500),
    });
    expect(await screen.findByText("Missing rx")).toBeTruthy();
    expect(await screen.findByText("Missing photo")).toBeTruthy();
    cleanup();
    show(withOrder({ prescriptionFileName: "rx.txt", prescriptionContentType: "text/plain" }), {
      tab: "files",
    });
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
  });

  // 04 AC-8: with the keyboard only, and the focus comes back to the order.
  it("cancels an order after a confirmation and loads it again", async () => {
    let status = "RIDER_ASSIGNED";
    const page = show(() => withOrder({ status, events: [] }), {
      act: () => {
        status = "CANCELLED";
        return json({});
      },
    });
    const opener = await button("Cancel order");
    opener.focus();
    fireEvent.click(opener);
    const dialog = within(await screen.findByRole("dialog", { name: "Cancel this order?" }));
    expect(dialog.getByText(/Ria gets back the ₹58\.00 they paid/)).toBeTruthy();
    const yes = dialog.getByRole("button", { name: "Cancel order" });
    fireEvent.click(yes);
    expect(dialog.getByRole("alert").textContent).toBe("Choose a reason first.");
    // 03 AC-9
    expect(dialog.getByText(/fixed text of the reason, never your note/)).toBeTruthy();
    expect(dialog.queryByText(/^The customer reads: /)).toBeNull();
    await dialog.findByRole("option", { name: "Suspected fraud" });
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "fraud" } });
    expect(dialog.getByText("The customer reads: We could not accept this order.")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Note"), { target: { value: "  Stolen card " } });
    fireEvent.click(yes);
    fireEvent.click(yes);
    expect(await screen.findByText("The order is cancelled.")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(page.sent()).toEqual([
      [`POST /api/v1/admin/orders/${orderId}/cancel`, { reasonCode: "fraud", note: "Stolen card" }],
    ]);
    expect(screen.getByText("Cancelled")).toBeTruthy();
    expect(screen.queryByRole("group", { name: "Actions" })).toBeNull();
  });

  it("shows why the server refused another rider and lets staff go back", async () => {
    const refused = { success: false, data: null, message: "Order cannot move", code: "X" };
    let rider: unknown = detail.rider;
    show(
      () =>
        withOrder({ status: "RIDER_ARRIVED_PHARMACY", payment: null, customer: null }, { rider }),
      {
        act: () => json(refused, 409),
      },
    );
    fireEvent.click(await button("Find another rider"));
    const dialog = within(await screen.findByRole("dialog"));
    expect(dialog.getByText(/^Rider One loses this order\./)).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Late" } });
    fireEvent.click(dialog.getByRole("button", { name: "Find another rider" }));
    expect(await dialog.findByText("Order cannot move")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(await button("Cancel order"));
    expect(await screen.findByText(/^The customer gets back what they paid,/)).toBeTruthy();
    expect(screen.queryByText("Order cannot move")).toBeNull();
    cleanup();
    rider = null;
    show(() => withOrder({ status: "RIDER_ARRIVED_PHARMACY" }, { rider }));
    fireEvent.click(await button("Find another rider"));
    expect(await screen.findByText(/^If a rider has this order, they lose it\./)).toBeTruthy();
  });

  it("makes a new delivery code and hides another rider once the parcel has left", async () => {
    let deliveryOtp = "4821";
    const page = show(() => withOrder({ status: "RIDER_ON_THE_WAY", deliveryOtp }), {
      act: () => {
        deliveryOtp = "7001";
        return json({});
      },
    });
    fireEvent.click(await button("New delivery code"));
    expect(screen.queryByRole("button", { name: "Find another rider" })).toBeNull();
    fireEvent.click(await button("Make new code"));
    await waitFor(() => expect(screen.getByText("7001")).toBeTruthy());
    expect(page.sent()).toHaveLength(1);
    expect(page.sent()[0]![0]).toContain("/delivery-code");
  });

  it("shows the full ids of the order and of its rider, also without a link to the rider", async () => {
    show(detail, { role: "pharmacist" });
    expect(await screen.findByText(orderId)).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Rider One" })).toBeNull();
    expect(screen.getByText(detail.rider.accountId)).toBeTruthy();
  });

  it("names the currency only when it is not the rupee", async () => {
    show(detail, { tab: "money" });
    expect(await screen.findByText("Amounts")).toBeTruthy();
    expect(screen.queryByText(/not in rupees/)).toBeNull();
    cleanup();
    show(withOrder({ currency: "USD" }), { tab: "money" });
    expect(await screen.findByText("This order is in USD, not in rupees.")).toBeTruthy();
  });

  it("keeps its title and its way back when the order cannot be loaded", async () => {
    serve(() => json({ detail: "Order was not found" }, 404));
    openPage(`/orders/${orderId}`, { "/orders/:orderId": <OrderDetailPage /> }, "support");
    expect(await screen.findByText("Order was not found")).toBeTruthy();
    expect(screen.getByRole("heading", { level: 1, name: "Order" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "Orders" })).toBeTruthy();
    expect(document.title).toBe("Order · MedMate admin");
  });
});
