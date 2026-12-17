import { describe, expect, it } from "vitest";
import {
  canOpenPurchases,
  draftProblem,
  draftReady,
  inr,
  inr2,
  purchaseAccess,
  type DraftLine,
  type PurchaseDraft,
} from "./model";

describe("model", () => {
  it("exports its helpers", () => {
    expect(canOpenPurchases).toBeDefined();
    expect(purchaseAccess).toBeDefined();
    expect(inr).toBeDefined();
    expect(inr2).toBeDefined();
  });
});

const line: DraftLine = {
  key: "line-1",
  productId: "med-a",
  name: "Crocin",
  batchNo: "B1",
  expiry: "2027-06",
  qty: "2",
  freeQty: "0",
  rate: "10.00",
  mrp: "12.00",
  gst: "12",
};

function draft(overrides: Partial<PurchaseDraft> = {}): PurchaseDraft {
  return {
    distributorId: "d1",
    invoiceNo: "INV-1",
    invoiceDate: "2026-01-15",
    lines: [line],
    ...overrides,
  };
}

describe("draftProblem", () => {
  it("names the first missing field", () => {
    expect(draftProblem(draft({ distributorId: "" }))).toBe("Choose a distributor");
    expect(draftProblem(draft({ invoiceNo: "  " }))).toBe("Invoice number is required");
    expect(draftProblem(draft({ invoiceDate: "15-01-2026" }))).toBe("Invoice date is required");
    expect(draftProblem(draft({ lines: [] }))).toBe("Choose a medicine");
    expect(draftProblem(draft({ lines: [{ ...line, productId: "" }] }))).toBe("Choose a medicine");
    expect(draftProblem(draft({ lines: [{ ...line, batchNo: "" }] }))).toBe("Enter a batch number");
    expect(draftProblem(draft({ lines: [{ ...line, expiry: "2027-13" }] }))).toBe(
      "Enter a valid expiry",
    );
    expect(draftProblem(draft({ lines: [{ ...line, qty: "0", freeQty: "0" }] }))).toBe(
      "Enter a quantity",
    );
    expect(draftProblem(draft({ lines: [{ ...line, qty: "0", freeQty: "" }] }))).toBe(
      "Enter a quantity",
    );
    expect(draftProblem(draft({ lines: [{ ...line, qty: "-1" }] }))).toBe("Enter a quantity");
    expect(draftProblem(draft({ lines: [{ ...line, qty: "1.5" }] }))).toBe("Enter a quantity");
    expect(draftProblem(draft({ lines: [{ ...line, freeQty: "-1" }] }))).toBe("Enter a quantity");
    expect(draftProblem(draft({ lines: [{ ...line, rate: "-1" }] }))).toBe(
      "Rate must be zero or more",
    );
    expect(draftProblem(draft({ lines: [{ ...line, mrp: "nope" }] }))).toBe(
      "MRP must be zero or more",
    );
    expect(draftProblem(draft({ lines: [{ ...line, gst: "9" }] }))).toBe("Choose a GST rate");
    expect(draftProblem(draft({ lines: [{ ...line, sellLoose: true, unitsPerPack: "1" }] }))).toBe(
      "Units per pack must be 2 or more",
    );
    expect(draftProblem(draft())).toBeNull();
    expect(draftReady(draft())).toBe(true);
    expect(draftReady(draft({ distributorId: "" }))).toBe(false);
  });
});
