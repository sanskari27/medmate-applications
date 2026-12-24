import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { Link } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { OrdersPage } from "./OrdersPage";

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

const sparse = {
  ...order,
  id: "00000000-0000-4000-8000-0000000000bb",
  customerPhone: null,
  customerName: null,
  city: null,
  pincode: null,
  pharmacyNames: [],
  lineCount: 1,
  requiresPrescription: false,
  riderAssigned: false,
  couponCode: null,
};

function show(address = "/orders", orders: unknown[] = [order], total = orders.length) {
  const calls = serve((url) =>
    json({
      orders,
      page: Number(url.searchParams.get("page")),
      size: 25,
      total,
      counts: { CONFIRMATION_PENDING: 3 },
    }),
  );
  const page = openPage(address, {
    "/orders": <OrdersPage />,
    "/orders/:orderId": <Link to="/orders?status=DELIVERED&page=2">Back</Link>,
  });
  return {
    ...page,
    calls,
    sent: () => new URLSearchParams(calls.at(-1)![0].split("?")[1]),
  };
}

const pressed = (name: string | RegExp) =>
  screen.getByRole("button", { name }).getAttribute("aria-pressed");

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OrdersPage", () => {
  it("lists order rows and opens the order", async () => {
    const page = show("/orders", [order, sparse], 312);
    expect(await screen.findAllByRole("link", { name: "000000" })).toHaveLength(2);
    expect(screen.getByText("312 orders")).toBeTruthy();
    expect(screen.getByText("1–25 of 312")).toBeTruthy();
    expect(screen.getByText("919800000000 · Bengaluru 560001")).toBeTruthy();
    expect(screen.getByText("Instant · 2 items · Rx · Rider")).toBeTruthy();
    expect(screen.getByText("Paid · SAVE10")).toBeTruthy();
    expect(screen.getAllByText("₹90.00")).toHaveLength(2);
    expect(screen.getByText("Unknown customer")).toBeTruthy();
    expect(screen.getByText("Instant · 1 item")).toBeTruthy();
    fireEvent.click(screen.getByText("Care Pharmacy"));
    expect(page.address()).toBe(`/orders/${order.id}`);
  });

  // 04 AC-5
  it("keeps the filters and the page in the address, so a shared address shows the same list", async () => {
    const page = show("/orders?q=ria&status=DELIVERED&paymentMethod=UPI&page=2", [order], 40);
    await screen.findByRole("link", { name: "000000" });
    expect(Object.fromEntries(page.sent())).toMatchObject({
      q: "ria",
      status: "DELIVERED",
      paymentMethod: "UPI",
      page: "2",
    });
    expect((screen.getByLabelText("Search orders") as HTMLInputElement).value).toBe("ria");
    expect(screen.getByRole("button", { name: "More filters (1)" })).toBeTruthy();
    // The layout cannot be measured here: the button stands on the line of the inputs.
    expect(screen.getByRole("button", { name: "More filters (1)" }).className).toContain(
      "self-end",
    );
    expect((screen.getByLabelText("Payment") as HTMLSelectElement).value).toBe("UPI");
    fireEvent.click(screen.getByRole("link", { name: "000000" }));
    fireEvent.click(screen.getByRole("link", { name: "Back" }));
    expect(await screen.findByText("Page 2 of 2")).toBeTruthy();
    expect(pressed("Delivered 0")).toBe("true");
  });

  it("changes one filter at a time, starts at page 1 again, and clears all", async () => {
    const page = show("/orders?page=2", [order], 40);
    await screen.findByRole("link", { name: "000000" });
    fireEvent.click(screen.getByRole("button", { name: "Confirmation pending 3" }));
    expect(page.address()).toBe("/orders?status=CONFIRMATION_PENDING");
    fireEvent.change(screen.getByLabelText("Search orders"), { target: { value: " ria " } });
    fireEvent.submit(screen.getByLabelText("Search orders").closest("form")!);
    fireEvent.change(screen.getByLabelText("Sort orders"), { target: { value: "oldest" } });
    fireEvent.click(screen.getByRole("button", { name: "More filters" }));
    const change = (label: string, value: string) =>
      fireEvent.change(screen.getByLabelText(label), { target: { value } });
    change("Payment", "UPI");
    change("Payment status", "PAID");
    change("Delivery", "INSTANT");
    change("Prescription", "required");
    change("From", "2026-03-01T10:00");
    change("To", "2026-03-02T10:00");
    await waitFor(() =>
      expect(Object.fromEntries(page.sent())).toMatchObject({
        page: "1",
        q: "ria",
        status: "CONFIRMATION_PENDING",
        sort: "oldest",
        paymentMethod: "UPI",
        paymentStatus: "PAID",
        deliveryType: "INSTANT",
        prescription: "required",
        // India time, whatever zone the computer uses.
        from: "2026-03-01T04:30:00.000Z",
        to: "2026-03-02T04:30:00.000Z",
      }),
    );
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    // The fields stay open. Only the button closes them.
    expect(screen.getByLabelText("Payment")).toHaveProperty("value", "");
    fireEvent.click(screen.getByRole("button", { name: "More filters" }));
    expect(screen.queryByLabelText("Payment")).toBeNull();
    // The status tab and the sort say how the list is shown. They are not filters.
    expect(page.address()).toBe("/orders?status=CONFIRMATION_PENDING&sort=oldest");
  });

  it("shows stuck orders oldest first with their age, without a count", async () => {
    const page = show();
    await screen.findByRole("link", { name: "000000" });
    fireEvent.click(screen.getByRole("button", { name: "Stuck" }));
    expect(page.address()).toBe("/orders?status=STUCK&sort=oldest");
    expect(pressed("Stuck")).toBe("true");
    expect(await screen.findByRole("columnheader", { name: "Open for" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /^Delivered/ }));
    expect(page.address()).toBe("/orders?status=DELIVERED");
  });

  it("shows an empty list and why a list did not load", async () => {
    show("/orders?q=zzz", []);
    expect(await screen.findByText("No orders match these filters")).toBeTruthy();
    cleanup();
    serve(() => json({ detail: "Orders are unavailable" }, 500));
    openPage("/orders", { "/orders": <OrdersPage /> });
    expect(await screen.findByText("Orders are unavailable")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Delivered" })).toBeTruthy();
  });
});
