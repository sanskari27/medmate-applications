import { describe, expect, it } from "vitest";
import {
  canSellLoose,
  isLow,
  isOut,
  hsnProblem,
  onlinePriceProblem,
  reorderProblem,
  quantityLabel,
  tableComposition,
  cost,
  type InventoryProduct,
} from "./model";

function product(batches: InventoryProduct["batches"], reorderLevel = 20): InventoryProduct {
  return {
    productId: "P",
    name: "Name",
    marketer: null,
    composition: null,
    form: null,
    pack: null,
    type: null,
    reorderLevel,
    rack: null,
    rackAlt: null,
    batches,
  };
}

describe("inventory stock rules", () => {
  it("marks stock at or under the reorder level as low", () => {
    expect(
      isLow(
        product([{ batchNo: "B", expiry: "2027-03", qty: 50, rate: "10.00", mrp: "12.00" }], 5),
      ),
    ).toBe(false);
    expect(
      isLow(product([{ batchNo: "B", expiry: "2027-03", qty: 4, rate: "300.00", mrp: "400.00" }])),
    ).toBe(true);
    expect(
      isLow(product([{ batchNo: "B", expiry: "2027-03", qty: 1, rate: "999.49", mrp: "1.00" }])),
    ).toBe(true);
    expect(
      isLow(product([{ batchNo: "B", expiry: "2027-03", qty: 20, rate: "999.50", mrp: "1.00" }])),
    ).toBe(true);
    expect(
      isLow(product([{ batchNo: "B", expiry: "2027-03", qty: 21, rate: "1.00", mrp: "1.00" }])),
    ).toBe(false);
  });

  it("keeps a zero quantity out of the low-stock rule", () => {
    const empty = product([]);
    expect(isOut(empty)).toBe(true);
    expect(isLow(empty)).toBe(false);
  });

  it("cuts composition at 50 characters", () => {
    const full = "Paracetamol 500 mg, Phenylephrine hydrochloride 10 mg, extra";
    expect(full.length).toBeGreaterThan(50);
    expect(tableComposition(full)).toBe(full.slice(0, 50));
    expect(tableComposition(full)?.endsWith("…")).toBe(false);
    expect(tableComposition("Paracetamol 500 mg")).toBe("Paracetamol 500 mg");
    expect(tableComposition(null)).toBeNull();
  });

  it("accepts a whole reorder level of zero or more", () => {
    expect(reorderProblem("0")).toBeNull();
    expect(reorderProblem("2")).toBeNull();
    expect(reorderProblem("20")).toBeNull();
    expect(reorderProblem("")).toBe("Reorder level must be zero or more");
    expect(reorderProblem("-1")).toBe("Reorder level must be zero or more");
    expect(reorderProblem("2.5")).toBe("Reorder level must be zero or more");
  });

  it("accepts a 4, 6, or 8 digit HSN and a blank clear", () => {
    expect(hsnProblem("3004")).toBeNull();
    expect(hsnProblem("300490")).toBeNull();
    expect(hsnProblem("30049011")).toBeNull();
    expect(hsnProblem("")).toBeNull();
    expect(hsnProblem("30049")).toBe("Enter an HSN of 4, 6, or 8 digits, or leave it blank.");
    expect(hsnProblem("3004901")).toBe("Enter an HSN of 4, 6, or 8 digits, or leave it blank.");
  });

  it("accepts an online price at or under the online MRP", () => {
    expect(onlinePriceProblem("120.00", "99")).toBeNull();
    expect(onlinePriceProblem("90", "99")).toBe(
      "Online price cannot be higher than online MRP. Enter MRP or less.",
    );
    expect(onlinePriceProblem("", "10")).toBe("Enter a valid online MRP in rupees.");
  });

  it("allows sell loose only when the catalog pack size is set", () => {
    expect(canSellLoose({ looselySellable: true, unitsPerPack: 10 })).toBe(true);
    expect(canSellLoose({ looselySellable: true, unitsPerPack: 1 })).toBe(false);
    expect(canSellLoose({ looselySellable: true, unitsPerPack: null })).toBe(false);
    expect(canSellLoose({ looselySellable: false, unitsPerPack: 10 })).toBe(false);
    expect(quantityLabel({ qtyAmount: "10", qtyUnit: "count", pack: "Strip" })).toBe("10 count");
    expect(quantityLabel({ qtyAmount: "10", qtyUnit: null, pack: "Strip" })).toBe("10");
    expect(quantityLabel({ qtyAmount: null, qtyUnit: null, pack: "Strip" })).toBe("Strip");
    expect(quantityLabel({ qtyAmount: null, qtyUnit: null, pack: null })).toBe("—");
  });

  it("values paid packs and paid loose units and ignores free stock", () => {
    expect(
      cost({
        ...product([
          {
            batchNo: "B",
            expiry: "2027-03",
            qty: 5,
            paidQty: 3,
            rate: "10.00",
            mrp: "12.00",
            looseQty: 4,
            loosePaid: true,
          },
        ]),
        unitsPerPack: 10,
      }),
    ).toBe(34);
    expect(
      cost(
        product([
          {
            batchNo: "B",
            expiry: "2027-03",
            qty: 2,
            rate: "10.00",
            mrp: "12.00",
            looseQty: 4,
            loosePaid: false,
          },
        ]),
      ),
    ).toBe(20);
    expect(
      cost({
        ...product([
          {
            batchNo: "B",
            expiry: "2027-03",
            qty: 2,
            rate: "10.00",
            mrp: "12.00",
            looseQty: 4,
            loosePaid: true,
          },
        ]),
        unitsPerPack: 0,
      }),
    ).toBe(20);
    expect(
      cost({
        ...product([
          {
            batchNo: "B",
            expiry: "2027-03",
            qty: 2,
            rate: "10.00",
            mrp: "12.00",
            loosePaid: true,
          },
        ]),
        unitsPerPack: 10,
      }),
    ).toBe(20);
  });
});
