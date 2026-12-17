import { describe, expect, it } from "vitest";
import { canOpenPurchases, draftProblem, purchaseAccess, inr, inr2 } from "./model";

describe("model", () => {
  it("exports its helpers", () => {
    expect(canOpenPurchases).toBeDefined();
    expect(purchaseAccess).toBeDefined();
    expect(inr).toBeDefined();
    expect(inr2).toBeDefined();
  });

  it("names the first missing purchase field", () => {
    const empty = { distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] };
    expect(draftProblem(empty)).toBe("Choose a distributor");
    expect(draftProblem({ ...empty, distributorId: "d" })).toBe("Enter invoice number");
    expect(draftProblem({ ...empty, distributorId: "d", invoiceNo: "INV" })).toBe(
      "Enter invoice date",
    );
    expect(
      draftProblem({
        ...empty,
        distributorId: "d",
        invoiceNo: "INV",
        invoiceDate: "2026-01-15",
      }),
    ).toBe("Add at least one complete line");
  });
});
