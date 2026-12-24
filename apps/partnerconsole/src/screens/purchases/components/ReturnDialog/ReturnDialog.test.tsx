import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PurchaseDocument, PurchaseLine } from "@/libs/utils/purchasesUtils/model";
import { ReturnDialog } from ".";

function line(patch: Partial<PurchaseLine> = {}): PurchaseLine {
  return {
    position: 0,
    productId: "DR100",
    name: "Crocin",
    batchNo: "B1",
    expiry: "2027-06",
    qty: 4,
    freeQty: 2,
    rate: "10.00",
    discount: "0.00",
    mrp: "18.00",
    gst: 12,
    amount: "40.00",
    returnedQty: 1,
    returnedFree: 1,
    onHand: 4,
    ...patch,
  };
}

const document: PurchaseDocument = {
  id: "PUR-1",
  type: "purchase",
  purchaseId: null,
  distributorId: "DST-1",
  distributorName: "Bengaluru Pharma",
  invoiceNo: "INV-1",
  invoiceDate: "2026-11-01",
  recordedAt: "2026-11-12T04:00:00Z",
  taxable: "40.00",
  gst: "0.00",
  interstate: false,
  total: "40.00",
  ledgerAmount: 40,
  units: 4,
  lines: [
    line(),
    line({
      position: 1,
      name: "Same batch",
      productId: "DR200",
      batchNo: "B2",
      qty: 2,
      freeQty: 0,
      returnedQty: 0,
      returnedFree: 0,
      onHand: 1,
      rate: "nope",
    }),
    line({
      position: 2,
      name: "Finished",
      productId: "DR9",
      batchNo: "B9",
      qty: 1,
      freeQty: 0,
      returnedQty: 1,
      returnedFree: 0,
      onHand: 0,
    }),
  ],
};

describe("ReturnDialog", () => {
  afterEach(() => cleanup());
  it("rejects a return that is not a whole number or is more than stock", () => {
    const onClose = vi.fn();
    const onReturn = vi.fn();
    render(
      <ReturnDialog
        document={document}
        saving={false}
        error="Could not save this return"
        onClose={onClose}
        onReturn={onReturn}
      />,
    );
    expect(screen.getByText("1 + 1 free")).toBeTruthy();
    expect(screen.getByText("Could not save this return")).toBeTruthy();
    expect((screen.getByLabelText("Return billed Finished") as HTMLInputElement).disabled).toBe(
      true,
    );
    expect((screen.getByLabelText("Return free Finished") as HTMLInputElement).disabled).toBe(true);
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Return billed Crocin"), { target: { value: "x" } });
    expect(
      screen.getByText("Return is more than the quantity received or the stock on hand."),
    ).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save return" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Return billed Crocin"), { target: { value: "2" } });
    fireEvent.change(screen.getByLabelText("Return free Crocin"), { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Return billed Same batch"), { target: { value: "2" } });
    expect(
      screen.getByText("Return is more than the quantity received or the stock on hand."),
    ).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Return billed Same batch"), { target: { value: "" } });
    expect(
      (screen.getByRole("button", { name: "Save return" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Return reason"), { target: { value: "Damaged" } });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(onReturn).toHaveBeenCalledWith(
      {
        reason: "Damaged",
        lines: [{ position: 0, qty: 2, freeQty: 1 }],
      },
      expect.any(String),
    );
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(onReturn.mock.calls[1][1]).toBe(onReturn.mock.calls[0][1]);
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it("sends a line preset when one is chosen", () => {
    const onReturn = vi.fn();
    render(
      <ReturnDialog
        document={document}
        saving={false}
        error={null}
        onClose={vi.fn()}
        onReturn={onReturn}
      />,
    );
    fireEvent.change(screen.getByLabelText("Return billed Crocin"), { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Return reason"), { target: { value: "Damaged" } });
    fireEvent.change(screen.getByLabelText("Return reason Crocin"), {
      target: { value: "Expired" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(onReturn).toHaveBeenCalledWith(
      {
        reason: "Damaged",
        lines: [{ position: 0, qty: 1, freeQty: 0, reason: "Expired" }],
      },
      expect.any(String),
    );
  });

  it("gives back the price after the trade discount", () => {
    render(
      <ReturnDialog
        document={{ ...document, lines: [line({ discount: "10.00" })] }}
        saving={false}
        error={null}
        onClose={vi.fn()}
        onReturn={vi.fn()}
      />,
    );
    expect(screen.getByText("10%")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Return billed Crocin"), { target: { value: "2" } });
    // 2 packs at 9.00 with 12% GST.
    expect(screen.getAllByText("₹20.16").length).toBeGreaterThan(0);
  });

  it("disables save while the return is posting", () => {
    render(
      <ReturnDialog document={document} saving error={null} onClose={vi.fn()} onReturn={vi.fn()} />,
    );
    fireEvent.change(screen.getByLabelText("Return billed Crocin"), { target: { value: "1" } });
    expect(
      (screen.getByRole("button", { name: "Save return" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("renders a line whose position is not in the draft", () => {
    let reads = 0;
    const shifting = line();
    Object.defineProperty(shifting, "position", {
      get() {
        reads += 1;
        return reads < 5 ? 0 : 9;
      },
    });
    render(
      <ReturnDialog
        document={{ ...document, lines: [shifting] }}
        saving={false}
        error={null}
        onClose={vi.fn()}
        onReturn={vi.fn()}
      />,
    );
    expect(screen.getByLabelText("Return billed Crocin")).toBeTruthy();
  });
});
