import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { billPosted, linesReplaced, patientSet } from "@/store/slices/billing";
import { NewSaleButton } from "./NewSaleButton";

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

const line = {
  key: "med-a",
  productId: "med-a",
  batchNo: "B1",
  qty: 1,
  discountType: "none" as const,
  discountValue: 0,
};

function renderSale(
  path = "/dashboard",
  seed?: (store: ReturnType<typeof createAppStore>) => void,
) {
  const store = createAppStore();
  seed?.(store);
  const view = render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[path]}>
        <NewSaleButton />
        <Routes>
          <Route path="/dashboard" element={<p>Home</p>} />
          <Route path="/billing" element={<p>Billing screen</p>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
  return { store, view };
}

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

describe("NewSaleButton", () => {
  it("hides without billing access and opens billing when the sale is empty", () => {
    writeSession({
      ...session,
      account: { ...session.account, pharmacyRole: "staff", permissions: ["sales:read"] },
    });
    const hidden = renderSale();
    expect(screen.queryByRole("button", { name: "New Sale" })).toBeNull();
    hidden.view.unmount();

    writeSession(session);
    renderSale();
    const button = screen.getByRole("button", { name: "New Sale" });
    expect(button.className).toContain("text-white");
    fireEvent.click(button);
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();

    cleanup();
    const live = renderSale();
    act(() => {
      live.store.dispatch(linesReplaced([line]));
    });
    fireEvent.click(screen.getByRole("button", { name: "New Sale" }));
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(screen.getByRole("dialog", { name: "Discard current bill?" })).toBeTruthy();

    cleanup();
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={[{ pathname: "/billing", state: { confirmNewSale: true } }]}>
          <NewSaleButton />
          <p>Billing screen</p>
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("asks on the billing page before discarding a sale in progress", () => {
    writeSession(session);
    const { store } = renderSale("/dashboard", (next) => next.dispatch(linesReplaced([line])));
    fireEvent.click(screen.getByRole("button", { name: "New Sale" }));
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(screen.queryByText("Home")).toBeNull();
    expect(screen.getByRole("dialog", { name: "Discard current bill?" })).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog"));
    expect(screen.getByRole("dialog")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(store.getState().billing.lines).toHaveLength(1);

    cleanup();
    const again = renderSale("/billing", (next) =>
      next.dispatch(patientSet({ name: "Ada", phone: "9886012345" })),
    );
    fireEvent.click(screen.getByRole("button", { name: "New Sale" }));
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(again.store.getState().billing.patientName).toBe("Ada");

    fireEvent.click(screen.getByRole("button", { name: "New Sale" }));
    fireEvent.click(screen.getByRole("button", { name: "Discard" }));
    expect(again.store.getState().billing.patientName).toBe("");
    expect(again.store.getState().billing.lines).toHaveLength(0);
  });

  it("treats a posted invoice as sale data", () => {
    writeSession(session);
    renderSale("/billing", (store) =>
      store.dispatch(
        billPosted({
          number: "INV-1",
          patientName: "Ada",
          patientPhone: "9886012345",
          prescribedBy: null,
          prescriptionNumber: null,
          tender: "cash",
          soldAt: "2026-12-19T10:00:00Z",
          subtotal: "30.00",
          discount: "0.00",
          payable: "30.00",
          lines: [],
        }),
      ),
    );
    fireEvent.click(screen.getByRole("button", { name: "New Sale" }));
    expect(screen.getByText("Billing screen")).toBeTruthy();
    expect(screen.getByRole("dialog", { name: "Discard current bill?" })).toBeTruthy();
  });
});
