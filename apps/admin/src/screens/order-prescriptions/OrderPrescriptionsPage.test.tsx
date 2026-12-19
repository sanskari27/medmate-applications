import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { OrderPrescriptionsPage } from "./OrderPrescriptionsPage";

function order(partial: Record<string, unknown>) {
  return {
    id: "order-1",
    customer: { phone: "919800000000", displayName: "Ria" },
    address: { receiverPhone: "919811111111", receiverName: "Door" },
    prescriptionFileName: "rx.pdf",
    deliveryType: "INSTANT",
    paymentMethod: "UPI",
    lines: [{}],
    payable: "90.00",
    status: "PRESCRIPTION_PENDING",
    createdAt: "2026-03-01T10:00:00Z",
    ...partial,
  };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <OrderPrescriptionsPage />
      </MemoryRouter>
    </Provider>,
  );
}

describe("OrderPrescriptionsPage", () => {
  it("shows the queue and the pending filter", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        Response.json({ orders: [], page: 1, size: 25, total: 0 }, { status: 200 }),
      ),
    );
    renderPage();
    expect(await screen.findByRole("button", { name: "Pending" })).toBeTruthy();
    expect(await screen.findByText("No order prescriptions are waiting.")).toBeTruthy();
  });

  it("lists named, address-only, and unknown customers", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = input instanceof Request ? input.url : String(input);
        if (url.includes("status=all")) return Response.json({ detail: "down" }, { status: 500 });
        if (url.includes("status=forwarded")) {
          return Response.json({ orders: [], page: 1, size: 25, total: 0 });
        }
        if (url.includes("status=rejected")) {
          return Response.json({ orders: [order({ id: "only" })], page: 1, size: 25, total: 1 });
        }
        return Response.json({
          orders: [
            order({ id: "a" }),
            order({
              id: "b",
              customer: null,
              prescriptionFileName: null,
              lines: [],
            }),
            order({ id: "c", customer: null, address: null, lines: [{}, {}] }),
          ],
          page: 1,
          size: 25,
          total: 3,
        });
      }),
    );
    renderPage();
    expect(await screen.findByText("Ria")).toBeTruthy();
    expect(screen.getByText("Door")).toBeTruthy();
    expect(screen.getByText("Unknown customer")).toBeTruthy();
    expect(screen.getByText("No file")).toBeTruthy();
    expect(screen.getByText("3 orders in this view")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Forwarded" }));
    expect(await screen.findByText("No order prescriptions match this filter.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Rejected" }));
    expect(await screen.findByText("1 order in this view")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect(await screen.findByText("down")).toBeTruthy();
    cleanup();
    renderPage();
    expect(await screen.findByText("Ria")).toBeTruthy();
    fireEvent.click(screen.getByText("Ria"));
  });
});
