import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Distributor } from "@/libs/utils/distributorsUtils/model";
import { StatementModal } from "./StatementModal";

function distributor(overrides: Partial<Distributor> = {}): Distributor {
  return {
    id: "DST-1",
    name: "City Wholesale",
    contactPerson: null,
    phone: "9886012345",
    email: null,
    gstin: null,
    drugLicenceNumber: null,
    address: null,
    city: null,
    state: null,
    paymentTerms: "Advance",
    openingBalanceRupees: 100,
    outstandingRupees: 80,
    active: true,
    showInPurchases: true,
    transactions: [
      {
        id: "buy",
        type: "purchase",
        amountRupees: 50,
        runningBalanceRupees: 150,
        reference: "BILL-1",
        note: null,
        mode: null,
        recordedAt: "2026-11-01T09:00:00Z",
      },
      {
        id: "pay",
        type: "payment",
        amountRupees: 20,
        runningBalanceRupees: 130,
        reference: null,
        note: "Part",
        mode: "upi",
        recordedAt: "2026-11-02T09:00:00Z",
      },
    ],
    ...overrides,
  };
}

function renderModal(
  row: Distributor,
  extra: Partial<{
    canPay: boolean;
    saving: boolean;
    error: string | null;
    total: number;
    purchaseTotal: number;
    onRange: (from: string, to: string) => void;
    onPage: (page: number) => void;
  }> = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onPay = vi.fn();
  const onReverse = vi.fn();
  const onRange = extra.onRange ?? vi.fn();
  const onPage = extra.onPage ?? vi.fn();
  render(
    <MemoryRouter>
      <StatementModal
        distributor={row}
        canPay={extra.canPay ?? true}
        saving={extra.saving ?? false}
        error={extra.error ?? null}
        total={extra.total}
        purchaseTotal={extra.purchaseTotal}
        onRange={extra.onRange === undefined ? onRange : extra.onRange}
        onPage={"onPage" in extra ? extra.onPage : onPage}
        onClose={onClose}
        onPay={onPay}
        onReverse={onReverse}
      />
    </MemoryRouter>,
  );
  return { onClose, onPay, onReverse, onRange, onPage, dialog: within(screen.getByRole("dialog")) };
}

afterEach(cleanup);

describe("StatementModal", () => {
  it("filters the range, pages, and records a trimmed payment", () => {
    const view = renderModal(distributor(), { error: "Could not record the payment", total: 40 });
    fireEvent.click(view.dialog.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    fireEvent.click(view.dialog.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    fireEvent.click(view.dialog.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-11-30" } });
    expect(view.onRange).toHaveBeenCalledWith("2026-11-01", "");
    expect(view.onRange).toHaveBeenCalledWith("", "2026-11-30");
    expect(view.dialog.getByRole("link", { name: "BILL-1" }).getAttribute("href")).toBe(
      "/purchases?id=BILL-1",
    );
    expect(view.dialog.getByText("Opening balance")).toBeTruthy();
    expect(view.dialog.getByText("+₹50.00")).toBeTruthy();
    expect(view.dialog.getByText("−₹20.00")).toBeTruthy();
    fireEvent.change(view.dialog.getByLabelText("Amount"), { target: { value: "0" } });
    expect(view.dialog.getByRole("button", { name: "Record payment" })).toHaveProperty(
      "disabled",
      true,
    );
    fireEvent.change(view.dialog.getByLabelText("Amount"), { target: { value: "1.5" } });
    fireEvent.change(view.dialog.getByLabelText("Amount"), { target: { value: "20" } });
    fireEvent.change(view.dialog.getByLabelText("Payment mode"), { target: { value: "upi" } });
    fireEvent.change(view.dialog.getByLabelText("Note"), { target: { value: "  part  " } });
    fireEvent.click(view.dialog.getByRole("button", { name: "Record payment" }));
    expect(view.onPay).toHaveBeenCalledWith({ amountRupees: 20, mode: "upi", note: "part" });
    fireEvent.change(view.dialog.getByLabelText("Note"), { target: { value: "   " } });
    fireEvent.click(view.dialog.getByRole("button", { name: "Record payment" }));
    expect(view.onPay).toHaveBeenLastCalledWith({ amountRupees: 20, mode: "upi", note: null });
    expect(view.dialog.getByText("Could not record the payment")).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog"));
    expect(view.onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    fireEvent.click(view.dialog.getByRole("button", { name: "Close" }));
    expect(view.onClose).toHaveBeenCalledTimes(2);
  });

  it("asks before keeping an extra amount as advance", () => {
    const view = renderModal(distributor());
    fireEvent.change(view.dialog.getByLabelText("Amount"), { target: { value: "100" } });
    const record = view.dialog.getByRole("button", { name: "Record payment" });
    expect(record).toHaveProperty("disabled", true);
    fireEvent.click(view.dialog.getByLabelText("Keep ₹20.00 above the outstanding as advance"));
    fireEvent.click(record);
    expect(view.onPay).toHaveBeenCalledWith({
      amountRupees: 100,
      mode: "cash",
      note: null,
      advance: true,
    });
  });

  it("offers a reversal once per payment", () => {
    const paid = distributor();
    const view = renderModal(paid);
    fireEvent.click(view.dialog.getByRole("button", { name: "Reverse pay" }));
    expect(view.onReverse).toHaveBeenCalledWith("pay");
    const reversed = renderModal(
      distributor({
        transactions: [
          ...paid.transactions!,
          {
            id: "undo",
            type: "reversal",
            amountRupees: 20,
            runningBalanceRupees: 150,
            reference: "pay",
            note: "Wrong shop",
            mode: "upi",
            recordedAt: "2026-11-03T09:00:00Z",
          },
        ],
      }),
    );
    expect(reversed.dialog.queryByRole("button", { name: "Reverse pay" })).toBeNull();
    expect(reversed.dialog.getByText("Payment reversed")).toBeTruthy();
    expect(reversed.dialog.getByText("+₹20.00")).toBeTruthy();
    const reader = renderModal(paid, { canPay: false });
    expect(reader.dialog.queryByRole("button", { name: "Reverse pay" })).toBeNull();
  });

  it("falls back when totals, paging, and pay are omitted", () => {
    const view = renderModal(
      distributor({ outstandingRupees: 0, openingBalanceRupees: 0, transactions: undefined }),
      { canPay: false, purchaseTotal: 12 },
    );
    expect(view.dialog.queryByRole("button", { name: "Record payment" })).toBeNull();
    expect(view.dialog.getByText("₹12.00")).toBeTruthy();
    const credit = renderModal(distributor({ outstandingRupees: -20 }), { saving: true });
    fireEvent.change(credit.dialog.getByLabelText("Amount"), { target: { value: "1" } });
    expect(credit.dialog.getByRole("button", { name: "Record payment" })).toHaveProperty(
      "disabled",
      true,
    );
  });

  it("no-ops range and page controls that were not supplied", () => {
    render(
      <MemoryRouter>
        <StatementModal
          distributor={distributor()}
          canPay={false}
          saving={false}
          error={null}
          total={50}
          onClose={vi.fn()}
          onPay={vi.fn()}
          onReverse={vi.fn()}
        />
      </MemoryRouter>,
    );
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-02" } });
    fireEvent.change(screen.getByLabelText("Page"), { target: { value: "2" } });
    fireEvent.blur(screen.getByLabelText("Page"));
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
  });
});
