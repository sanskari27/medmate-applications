import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PurchaseDocument } from "@/libs/utils/purchasesUtils/model";
import { ReceiptDialog } from ".";

function document(patch: Partial<PurchaseDocument> = {}): PurchaseDocument {
  return {
    id: "PUR-1",
    type: "purchase",
    purchaseId: null,
    distributorId: "DST-1",
    distributorName: "Bengaluru Pharma",
    invoiceNo: "INV-1",
    invoiceDate: "2026-11-01",
    recordedAt: "not-a-date",
    taxable: "21.00",
    gst: "0.00",
    total: "21.00",
    ledgerAmount: 21,
    units: 2,
    lines: [
      {
        position: 0,
        productId: "",
        name: "Loose Item",
        batchNo: "B1",
        expiry: "2027-06",
        qty: 2,
        freeQty: 2,
        rate: "10.50",
        mrp: "18.00",
        gst: 0,
        amount: "21.00",
        returnedQty: 0,
        returnedFree: 0,
        onHand: 2,
      },
    ],
    ...patch,
  };
}

describe("ReceiptDialog", () => {
  afterEach(() => cleanup());
  it("links a nameless product and offers a return", () => {
    const onClose = vi.fn();
    const onCreateReturn = vi.fn();
    render(
      <MemoryRouter>
        <ReceiptDialog
          document={document()}
          canCreateReturn
          onClose={onClose}
          onCreateReturn={onCreateReturn}
        />
      </MemoryRouter>,
    );
    const link = screen.getByRole("link", { name: "Loose Item" });
    expect(link.getAttribute("href")).toBe("/inventory?q=Loose%20Item");
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Create return" }));
    expect(onCreateReturn).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it("hides the return when the bill is a return, the role cannot, or nothing is left", () => {
    const onClose = vi.fn();
    const { rerender } = render(
      <MemoryRouter>
        <ReceiptDialog
          document={document({ type: "return", id: "RET-1" })}
          canCreateReturn
          onClose={onClose}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.queryByRole("button", { name: "Create return" })).toBeNull();
    rerender(
      <MemoryRouter>
        <ReceiptDialog
          document={document({
            lines: [
              {
                ...document().lines[0],
                productId: "DR100",
                freeQty: 0,
                qty: 1,
                returnedQty: 1,
                onHand: 0,
              },
            ],
          })}
          canCreateReturn
          onClose={onClose}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole("link", { name: "Loose Item" }).getAttribute("href")).toBe(
      "/inventory?q=DR100",
    );
    expect(screen.getByText("—")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Create return" })).toBeNull();
    rerender(
      <MemoryRouter>
        <ReceiptDialog
          document={document()}
          canCreateReturn={false}
          onClose={onClose}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.queryByRole("button", { name: "Create return" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("shows a saved return reason on the invoice", () => {
    render(
      <MemoryRouter>
        <ReceiptDialog
          document={document({
            type: "return",
            id: "RET-1",
            reason: "Damaged",
            lines: [{ ...document().lines[0], reason: "Near expiry" }],
          })}
          canCreateReturn
          onClose={vi.fn()}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("Reason · Damaged")).toBeTruthy();
    expect(screen.getByText("Near expiry")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Create return" })).toBeNull();
  });
});
