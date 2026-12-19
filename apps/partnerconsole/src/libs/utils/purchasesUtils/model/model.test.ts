import { describe, expect, it } from "vitest";
import {
  canOpenPurchases,
  draftProblem,
  lineReturnReason,
  purchaseAccess,
  inr,
  inr2,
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

  it("keeps a line reason and skips a blank one", () => {
    expect(lineReturnReason("Damaged", "Near expiry")).toBe("Near expiry");
    expect(lineReturnReason("Damaged", "  ")).toBeUndefined();
    expect(lineReturnReason("Damaged", undefined)).toBeUndefined();
  });
});
