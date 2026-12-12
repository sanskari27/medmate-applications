import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { SaleDocument } from "@/libs/utils/salesUtils/model";
import { ReturnDialog } from ".";

function sale(patch: Partial<SaleDocument> = {}): SaleDocument {
  return {
    type: "sale",
    id: "INV-1",
    invoiceNumber: "INV-1",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: null,
    prescriptionNumber: null,
    payMode: "cash",
    recordedAt: "2026-11-12T05:00:00Z",
    subtotal: "48.00",
    discount: "0.00",
    payable: "48.00",
    extraType: null,
    extraValue: null,
    extraAmount: null,
    amount: "48.00",
    lines: [
      {
        position: 0,
        productId: "med-a",
        name: "Crocin",
        composition: null,
        batchNo: "B1",
        expiry: "2027-06",
        qty: 2,
        returnedQty: null,
        mrp: "30.00",
        unitPrice: "24.00",
        gst: 12,
        amount: "48.00",
      },
      {
        position: 1,
        productId: null,
        name: "Finished",
        composition: null,
        batchNo: "B2",
        expiry: "2027-07",
        qty: 1,
        returnedQty: 1,
        mrp: null,
        unitPrice: null,
        gst: null,
        amount: "0.00",
      },
    ],
    ...patch,
  };
}

describe("ReturnDialog", () => {
  afterEach(() => cleanup());
  it("saves a partial return and explains a quantity that is too high", () => {
    const onClose = vi.fn();
    const onReturn = vi.fn();
    render(
      <ReturnDialog
        sale={sale()}
        saving={false}
        error={null}
        onClose={onClose}
        onReturn={onReturn}
      />,
    );
    expect(screen.getByText("Enter a return quantity")).toBeTruthy();
    expect(screen.getByText("0")).toBeTruthy();
    expect((screen.getByLabelText("Return Finished") as HTMLInputElement).disabled).toBe(true);
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Return Crocin"), { target: { value: "9" } });
    expect(screen.getByText("Return qty is more than sold")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Return Crocin"), { target: { value: "1" } });
    expect(screen.queryByText("Enter a return quantity")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(onReturn).toHaveBeenCalledWith([{ position: 0, qty: 1 }]);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it("shows an error and hides the hint while saving", () => {
    render(
      <ReturnDialog
        sale={sale({ extraAmount: "1.00" })}
        saving
        error="Could not save this return"
        onClose={vi.fn()}
        onReturn={vi.fn()}
      />,
    );
    expect(screen.getByText("Could not save this return")).toBeTruthy();
    expect(screen.queryByText("Enter a return quantity")).toBeNull();
    expect(
      (screen.getByRole("button", { name: "Save return" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("renders a line the draft does not know", () => {
    let reads = 0;
    const shifting = { ...sale().lines[0]! };
    Object.defineProperty(shifting, "position", {
      get() {
        reads += 1;
        return reads < 3 ? 0 : 9;
      },
    });
    render(
      <ReturnDialog
        sale={sale({ lines: [shifting] })}
        saving={false}
        error={null}
        onClose={vi.fn()}
        onReturn={vi.fn()}
      />,
    );
    expect(screen.getByLabelText("Return Crocin")).toBeTruthy();
  });
});
