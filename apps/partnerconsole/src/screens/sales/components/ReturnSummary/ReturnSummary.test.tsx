import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { SaleDocument } from "@/libs/utils/salesUtils/model";
import { ReturnSummary } from "./ReturnSummary";

const sale: SaleDocument = {
  type: "return",
  id: "RET-1",
  invoiceNumber: "INV-1",
  patientName: "Ada",
  patientPhone: "9876543210",
  prescribedBy: null,
  prescriptionNumber: null,
  payMode: "cash",
  recordedAt: "2026-06-15T10:00:00Z",
  subtotal: "10.00",
  discount: "0.00",
  payable: "10.00",
  extraType: null,
  extraValue: null,
  extraAmount: null,
  amount: "10.00",
  lines: [
    {
      position: 0,
      productId: "p",
      name: "Crocin",
      composition: null,
      batchNo: "B1",
      expiry: "2027-06",
      qty: 1,
      returnedQty: 1,
      mrp: "12",
      unitPrice: "10.00",
      gst: 12,
      amount: "10.00",
    },
  ],
};

describe("ReturnSummary", () => {
  it("lists the returned lines and closes", () => {
    const onClose = vi.fn();
    render(<ReturnSummary sale={sale} onClose={onClose} />);
    expect(screen.getByText(/Crocin/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledOnce();
  });
});
