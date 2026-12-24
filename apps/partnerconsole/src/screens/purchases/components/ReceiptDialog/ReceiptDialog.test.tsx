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
    interstate: false,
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
        discount: "0.00",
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
    expect(screen.getAllByText("—")).toHaveLength(2);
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

  it("shows the trade discount and names the tax", () => {
    const receipt = (patch: Partial<PurchaseDocument>) => (
      <MemoryRouter>
        <ReceiptDialog
          document={document(patch)}
          canCreateReturn={false}
          onClose={vi.fn()}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>
    );
    const { rerender } = render(receipt({}));
    expect(screen.getByText("Taxable ₹21.00 · CGST + SGST ₹0.00")).toBeTruthy();
    rerender(
      receipt({
        interstate: true,
        taxable: "900.00",
        gst: "108.00",
        lines: [{ ...document().lines[0], discount: "10.00" }],
      }),
    );
    expect(screen.getByText("10%")).toBeTruthy();
    expect(screen.getByText("Taxable ₹900.00 · IGST ₹108.00")).toBeTruthy();
  });

  it("prints a label for each pack kept, with the batches of a product together", () => {
    const line = { ...document().lines[0], productId: "DR100", name: "Crocin" };
    const receipt = (type: PurchaseDocument["type"]) => (
      <MemoryRouter>
        <ReceiptDialog
          document={document({
            type,
            lines: [
              { ...line, qty: 10, freeQty: 2, returnedQty: 3, returnedFree: 1 },
              { ...line, position: 1, batchNo: "B2", qty: 5, freeQty: 0 },
              document().lines[0],
            ],
          })}
          canCreateReturn={false}
          onClose={vi.fn()}
          onCreateReturn={vi.fn()}
        />
      </MemoryRouter>
    );
    const { rerender } = render(receipt("purchase"));
    fireEvent.click(screen.getByRole("button", { name: "Print labels" }));
    expect((screen.getByLabelText("Copies of Crocin") as HTMLInputElement).value).toBe("13");
    expect(screen.getByText("Code cannot be printed")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.getByRole("dialog", { name: "PUR-1 receipt" })).toBeTruthy();
    rerender(receipt("return"));
    expect(screen.queryByRole("button", { name: "Print labels" })).toBeNull();
  });
});
