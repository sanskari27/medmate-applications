import { describe, expect, it } from "vitest";
import {
  batchExpired,
  canOpenPurchases,
  draftProblem,
  lineReturnReason,
  purchaseAccess,
  inr,
  inr2,
  rateOverMrp,
  type DraftLine,
} from "./model";

describe("model", () => {
  it("exports its helpers", () => {
    expect(canOpenPurchases).toBeDefined();
    expect(purchaseAccess).toBeDefined();
    expect(inr).toBeDefined();
    expect(inr2).toBeDefined();
  });

  it("names the first missing purchase field", () => {
    const empty = { distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] };
    expect(draftProblem(empty)).toBe("Choose the distributor for this purchase.");
    expect(draftProblem({ ...empty, distributorId: "d" })).toBe(
      "Enter the supplier invoice number.",
    );
    expect(draftProblem({ ...empty, distributorId: "d", invoiceNo: "INV" })).toBe(
      "Enter the invoice date as YYYY-MM-DD.",
    );
    expect(
      draftProblem({
        ...empty,
        distributorId: "d",
        invoiceNo: "INV",
        invoiceDate: "2026-01-15",
      }),
    ).toBe("Add at least one complete line with product, batch, quantity, and prices.");
  });

  it("blocks an expired batch and warns when the rate is above MRP", () => {
    const today = new Date("2026-12-22T00:00:00+05:30");
    const ready = {
      distributorId: "d",
      invoiceNo: "INV",
      invoiceDate: "2026-12-22",
      lines: [completeLine()],
    };
    expect(draftProblem(ready, today)).toBeNull();
    expect(
      draftProblem({ ...ready, lines: [completeLine({ expiry: "2026-12" })] }, today),
    ).toBeNull();
    expect(draftProblem({ ...ready, lines: [completeLine({ expiry: "2026-11" })] }, today)).toBe(
      "Batch is expired. Enter an expiry of this month or later.",
    );
    expect(batchExpired("nope", today)).toBe(false);
    expect(rateOverMrp(ready)).toBeNull();
    expect(rateOverMrp({ ...ready, lines: [completeLine({ rate: "18", mrp: "18" })] })).toBeNull();
    expect(rateOverMrp({ ...ready, lines: [completeLine({ rate: "", mrp: "18" })] })).toBeNull();
    expect(rateOverMrp({ ...ready, lines: [completeLine({ rate: "20", mrp: "no" })] })).toBeNull();
    expect(rateOverMrp({ ...ready, lines: [completeLine({ rate: "20", mrp: "18" })] })).toBe(
      "Purchase rate is higher than MRP. Check the rate before you save.",
    );
  });

  it("keeps a line reason and skips a blank one", () => {
    expect(lineReturnReason("Damaged", "Near expiry")).toBe("Near expiry");
    expect(lineReturnReason("Damaged", "  ")).toBeUndefined();
    expect(lineReturnReason("Damaged", undefined)).toBeUndefined();
  });
});

function completeLine(patch: Partial<DraftLine> = {}): DraftLine {
  return {
    key: "k1",
    productId: "DR100",
    name: "Crocin",
    batchNo: "B1",
    expiry: "2027-06",
    qty: "2",
    freeQty: "0",
    rate: "10",
    mrp: "18",
    gst: "12",
    ...patch,
  };
}
