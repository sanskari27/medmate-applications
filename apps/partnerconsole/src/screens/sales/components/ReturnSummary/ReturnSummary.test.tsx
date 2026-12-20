import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { SaleReturn } from "@/libs/utils/salesUtils/model";
import { ReturnSummary } from ".";

const saleReturn: SaleReturn = {
  number: "RET-001",
  billNumber: "INV-1",
  patientName: "Ada",
  patientPhone: "9876543210",
  amount: "10.00",
  lines: [
    {
      position: 0,
      billPosition: 0,
      productId: "p",
      name: "Crocin",
      batchNo: "B1",
      qty: 1,
      looseQty: 2,
      amount: "10.00",
    },
  ],
};

describe("ReturnSummary", () => {
  it("lists the returned lines and closes", () => {
    const onClose = vi.fn();
    render(<ReturnSummary saleReturn={saleReturn} onClose={onClose} />);
    expect(screen.getByRole("dialog", { name: "Return summary" })).toBeTruthy();
    expect(screen.getByText("RET-001")).toBeTruthy();
    expect(screen.getByText(/INV-1/)).toBeTruthy();
    expect(screen.getByText(/1 \+ 2/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });
});
