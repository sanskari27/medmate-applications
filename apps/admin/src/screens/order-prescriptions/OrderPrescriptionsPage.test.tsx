import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation, useNavigate, useParams } from "react-router-dom";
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

function list(orders: unknown[], total = orders.length) {
  return Response.json({ orders, page: 1, size: 25, total });
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function Opened() {
  const { orderId } = useParams();
  const navigate = useNavigate();
  return <button onClick={() => navigate(-1)}>Opened {orderId}</button>;
}

function Address() {
  return <output>{useLocation().search}</output>;
}

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/order-prescriptions"]}>
        <Address />
        <Routes>
          <Route path="/order-prescriptions" element={<OrderPrescriptionsPage />} />
          <Route path="/order-prescriptions/:orderId" element={<Opened />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

describe("OrderPrescriptionsPage", () => {
  it("shows the empty pending queue", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => list([])),
    );
    renderPage();
    expect(await screen.findByText("No order prescriptions are waiting")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Pending" }).getAttribute("aria-pressed")).toBe(
      "true",
    );
  });

  // 04 AC-5
  it("lists customers, filters by status in the address, and pages", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = input instanceof Request ? input.url : String(input);
        if (url.includes("status=all")) return Response.json({ detail: "down" }, { status: 500 });
        if (url.includes("status=forwarded")) return list([]);
        if (url.includes("status=rejected")) {
          return list([order({ id: "only", status: "CANCELLED" })]);
        }
        return list(
          [
            order({ id: "a" }),
            order({ id: "b", customer: null, prescriptionFileName: null, lines: [] }),
            order({ id: "c", customer: null, address: null, lines: [{}, {}] }),
          ],
          40,
        );
      }),
    );
    renderPage();
    expect(await screen.findByText("Ria")).toBeTruthy();
    expect(screen.getByText("Door")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Unknown customer" })).toBeTruthy();
    expect(screen.getByText("No file")).toBeTruthy();
    expect(screen.getByText("40 orders")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Forwarded" }));
    expect(await screen.findByText("No order prescriptions here")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Rejected" }));
    expect(await screen.findByText("1 order")).toBeTruthy();
    expect(document.querySelector("output")!.textContent).toContain("status=rejected");
    fireEvent.click(screen.getByRole("link", { name: "919800000000" }).closest("tr")!);
    fireEvent.click(await screen.findByRole("button", { name: "Opened only" }));
    expect(
      (await screen.findByRole("button", { name: "Rejected" })).getAttribute("aria-pressed"),
    ).toBe("true");
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect((await screen.findAllByText(/down/)).length).toBeGreaterThan(0);
  });
});
