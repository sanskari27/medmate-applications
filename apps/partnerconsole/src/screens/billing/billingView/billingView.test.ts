import { describe, expect, it } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import type { CartLine } from "@/libs/utils/billingUtils/model";
import { batchLabel, billTotals, lineFigures, rupee, shortComposition } from "./billingView";

function product(): InventoryProduct {
  return {
    productId: "med-a",
    name: "Crocin Advance",
    marketer: "GSK",
    composition: "Paracetamol",
    form: "Tablet",
    pack: "Strip",
    type: "allopathy",
    reorderLevel: 20,
    rack: null,
    rackAlt: null,
    prescriptionRequired: false,
    batches: [{ batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10.00", mrp: "30.00", gst: 12 }],
  };
}

function offer(): Offer {
  return {
    id: "OFR-001",
    title: "Ten percent",
    code: "TEN",
    type: "pct",
    value: "10.00",
    scope: "all",
    target: null,
    active: true,
    itemCount: 1,
  };
}

const line: CartLine = {
  key: "line-1",
  productId: "med-a",
  batchNo: "B1",
  qty: 1,
  discountType: "none",
  discountValue: 0,
};

describe("billing view", () => {
  it("splits GST on a percent offer and applies a flat bill discount", () => {
    const totals = billTotals([line], [product()], [offer()], { type: "flat", value: 2 });
    expect(totals.subtotal).toBe(30);
    expect(totals.offers).toBe(3);
    expect(totals.cgst).toBe(1.45);
    expect(totals.sgst).toBe(1.44);
    expect(totals.payable).toBe(25);
    expect(totals.costFloor).toBe(10);
    expect(rupee(10)).toBe("₹10.00");
    expect(batchLabel(product().batches[0]!)).toContain("B1");
    expect(shortComposition(null)).toBe("No composition");
    expect(shortComposition("  ")).toBe("No composition");
    expect(shortComposition("Paracetamol + Caffeine")).toBe("Paracetamol");
    expect(shortComposition(` ${"A".repeat(30)} `)).toBe(`${"A".repeat(22)}…`);
    expect(shortComposition("Short")).toBe("Short");
    expect(shortComposition("+hidden")).toBe("+hidden");
    expect(lineFigures(line, undefined, null, [])).toBeNull();
    expect(lineFigures(line, product(), null, [])).toBeNull();
    const untaxed = product();
    untaxed.batches = [{ ...untaxed.batches[0]!, gst: null }];
    expect(lineFigures(line, untaxed, untaxed.batches[0]!, [])).toBeNull();
    const missing = billTotals([{ ...line, productId: "missing", batchNo: "" }], [product()], [], {
      type: "none",
      value: 0,
    });
    expect(missing.lines).toBe(1);
    expect(missing.payable).toBe(0);
    const negative = product();
    negative.batches = [{ ...negative.batches[0]!, rate: "-4.00" }];
    expect(billTotals([line], [negative], [], { type: "none", value: 0 }).costFloor).toBe(0);
    const invalid = product();
    invalid.batches = [{ ...invalid.batches[0]!, rate: "nope" }];
    expect(billTotals([line], [invalid], [], { type: "none", value: 0 }).costFloor).toBe(0);
    const loose = product();
    loose.sellLoose = true;
    loose.unitsPerPack = 10;
    loose.batches = [
      {
        ...loose.batches[0]!,
        looseQty: 4,
        qty: 2,
      },
    ];
    const mixed: CartLine = { ...line, qty: 2, looseQty: 3 };
    const figures = lineFigures(mixed, loose, loose.batches[0]!, []);
    expect(figures?.net).toBe(69);
    expect(batchLabel(loose.batches[0]!, false, true)).toContain("2 + 4");
    expect(
      batchLabel({ ...loose.batches[0]!, looseQty: undefined }, false, true).endsWith("₹30.00"),
    ).toBe(true);
    expect(billTotals([mixed], [loose], [], { type: "none", value: 0 }).units).toBe(5);
    const sealedTablets = billTotals([{ ...line, looseQty: 3 }], [product()], [], {
      type: "none",
      value: 0,
    });
    expect(sealedTablets.units).toBe(4);
    const batch = product().batches[0]!;
    expect(batchLabel(batch, true)).toContain("₹11.20");
    expect(batchLabel({ ...batch, gst: null }, true)).toContain("₹10.00");
    const cost = lineFigures(line, product(), batch, [offer()], "cost");
    expect(cost?.offer).toBeNull();
    expect(cost?.unitPrice).toBe(11.2);
    expect(cost?.gst).toBe(1.2);
    expect(lineFigures(line, product(), { ...batch, rate: "0.00" }, [], "cost")).toBeNull();
    expect(
      billTotals([line], [product()], [offer()], { type: "percent", value: 10 }, "cost").payable,
    ).toBe(10.08);
    expect(
      billTotals(
        [{ ...line, rate: "mrp", discountType: "percent", discountValue: 10 }],
        [product()],
        [],
        { type: "none", value: 0 },
        "cost",
        true,
      ).payable,
    ).toBe(27);
  });
});
