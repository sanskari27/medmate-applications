import { describe, expect, it } from "vitest";
import { canOpenPurchases, purchaseAccess, inr, inr2 } from "./model";

describe("model", () => {
  it("exports its helpers", () => {
    expect(canOpenPurchases).toBeDefined();
    expect(purchaseAccess).toBeDefined();
    expect(inr).toBeDefined();
    expect(inr2).toBeDefined();
  });
});
