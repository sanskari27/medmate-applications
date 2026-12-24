import { describe, expect, it } from "vitest";
import {
  batchExpired,
  canOpenPurchases,
  discountLabel,
  draftProblem,
  lineComplete,
  lineReturnReason,
  purchaseAccess,
  purchasePayload,
  inr,
  inr2,
  rateOverMrp,
  taxableOf,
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

  it("takes a trade discount from 0 to 100 percent and sends it", () => {
    for (const discount of ["", "0", "12.5", "100"]) {
      expect(lineComplete(completeLine({ discount }))).toBe(true);
    }
    for (const discount of ["100.01", "-1", "2.555", "ten"]) {
      expect(lineComplete(completeLine({ discount }))).toBe(false);
    }
    expect(taxableOf(100, 10, "10")).toBe(900);
    expect(taxableOf(100, 10, "")).toBe(1000);
    expect(discountLabel("10.00")).toBe("10%");
    expect(discountLabel("0.00")).toBe("—");
    const payload = purchasePayload({
      distributorId: "d",
      invoiceNo: "INV",
      invoiceDate: "2026-01-15",
      lines: [completeLine({ discount: "12.5" }), completeLine()],
    });
    expect(payload.lines.map((line) => line.discount)).toEqual([12.5, 0]);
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
    discount: "",
    mrp: "18",
    gst: "12",
    ...patch,
  };
}
