import { describe, expect, it } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import {
  addProduct,
  chooseBatch,
  billDiscountProblem,
  chargeBlockReason,
  chargeReady,
  collectedAmount,
  settleBlockReason,
  discountAmount,
  includedGst,
  lineDiscountProblem,
  priceLine,
  searchResults,
  sellableBatches,
  setLineRate,
  setQuantity,
  setPart,
  stockWarning,
  winningOffer,
  type CartLine,
} from "./model";

const today = new Date("2026-11-12T10:00:00+05:30");

function product(overrides: Partial<InventoryProduct> = {}): InventoryProduct {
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
    batches: [
      { batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10.00", mrp: "30.00", gst: 12 },
      { batchNo: "B0", expiry: "2026-10", qty: 4, rate: "10.00", mrp: "30.00", gst: 12 },
    ],
    ...overrides,
  };
}

function offer(overrides: Partial<Offer>): Offer {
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
    ...overrides,
  };
}

describe("chargeBlockReason", () => {
  const empty = {
    lines: [] as CartLine[],
    products: [product()],
    patientName: "Ada",
    patientPhone: "9876543210",
  };

  it("returns the first checkout blocker", () => {
    expect(chargeBlockReason({ ...empty, lines: [] })).toBe(
      "Add at least one product to this bill.",
    );
    expect(
      chargeBlockReason({
        ...empty,
        lines: [
          {
            key: "line-1",
            productId: "med-a",
            batchNo: "B1",
            qty: 1,
            discountType: "none",
            discountValue: 0,
          },
        ],
        patientName: "",
      }),
    ).toBe("Enter the customer's name.");
    expect(
      chargeBlockReason({
        ...empty,
        basis: "cost",
        lines: [
          {
            key: "line-1",
            productId: "med-a",
            batchNo: "B1",
            qty: 1,
            discountType: "none",
            discountValue: 0,
          },
        ],
        patientName: "",
      }),
    ).toBe("Choose a hospital for this bill.");
    const free = product();
    free.batches = [{ ...free.batches[0]!, rate: "0.00" }];
    expect(
      chargeBlockReason({
        ...empty,
        basis: "cost",
        products: [free],
        lines: [
          {
            key: "line-1",
            productId: "med-a",
            batchNo: "B1",
            qty: 1,
            discountType: "none",
            discountValue: 0,
          },
        ],
      }),
    ).toBe("This batch has no purchase rate. Choose another batch or set the rate first.");
    expect(chargeReady({ ...empty, lines: [] })).toBe(false);
    expect(collectedAmount("", 30)).toBe(30);
    expect(collectedAmount("10", 30)).toBe(10);
    expect(collectedAmount("40", 30)).toBe(30);
    expect(
      settleBlockReason({ walkIn: true, tender: "udhaar", cashReceived: "", payable: 30 }),
    ).toBe("Walk-in bills cannot go on udhaar.");
    expect(
      settleBlockReason({ walkIn: true, tender: "cash", cashReceived: "10", payable: 30 }),
    ).toBe("Walk-in bills must be paid in full.");
    expect(
      settleBlockReason({ walkIn: false, tender: "cash", cashReceived: "10", payable: 30 }),
    ).toBeNull();
    expect(
      chargeReady({
        ...empty,
        lines: [
          {
            key: "line-1",
            productId: "med-a",
            batchNo: "B1",
            qty: 1,
            discountType: "none",
            discountValue: 0,
          },
        ],
      }),
    ).toBe(true);
  });
});

describe("billing counter math", () => {
  it("searches by composition and puts an exact product id first", () => {
    const dolo = product({ productId: "med-b", name: "Dolo 650", composition: "Paracetamol" });
    const hits = searchResults([dolo, product()], "para");
    expect(hits.map((item) => item.productId)).toEqual(["med-b", "med-a"]);
    expect(searchResults([dolo, product()], "med-b")[0]?.productId).toBe("med-b");
  });

  it("increments a scanned line and caps a flat offer at MRP", () => {
    const item = product();
    const first = addProduct([], item, today);
    expect(first.lines).toEqual([
      {
        key: "line-1",
        productId: "med-a",
        batchNo: "B1",
        qty: 0,
        discountType: "none",
        discountValue: 0,
      },
    ]);
    const chosen = [{ ...first.lines[0], batchNo: "B1", qty: 1 }];
    const second = addProduct(chosen, item, today);
    expect(second.lines[0]?.qty).toBe(2);
    expect(second.error).toBeNull();
    const full = addProduct(
      [
        {
          key: "line-1",
          productId: "med-a",
          batchNo: "B1",
          qty: 5,
          discountType: "none",
          discountValue: 0,
        },
      ],
      item,
      today,
    );
    expect(full.error).toBe("Only 5 left");

    const priced = priceLine(
      [offer({ type: "flat", value: "40.00", title: "Too big" })],
      "med-a",
      30,
      2,
    );
    expect(priced.unitPrice).toBe(0);
    expect(priced.discount).toBe(60);
  });

  it("keeps the offer that saves the most, then the product offer, then the higher number", () => {
    const offers = [
      offer({ id: "OFR-001", type: "pct", value: "10.00", title: "Ten percent" }),
      offer({
        id: "OFR-002",
        type: "flat",
        value: "6.00",
        scope: "product",
        target: "med-a",
        title: "Six off",
      }),
    ];
    expect(winningOffer(offers, "med-a", 30)?.id).toBe("OFR-002");
    expect(priceLine(offers, "med-a", 30, 2).discount).toBe(12);

    const tied = [
      offer({ id: "OFR-010", type: "flat", value: "6.00", title: "Storewide" }),
      offer({
        id: "OFR-002",
        type: "flat",
        value: "6.00",
        scope: "product",
        target: "med-a",
        title: "This medicine",
      }),
    ];
    expect(winningOffer(tied, "med-a", 30)?.id).toBe("OFR-002");

    const newer = [
      offer({ id: "OFR-002", type: "flat", value: "6.00", scope: "product", target: "med-a" }),
      offer({
        id: "OFR-010",
        type: "flat",
        value: "6.00",
        scope: "product",
        target: "med-a",
        title: "Newer",
      }),
    ];
    expect(winningOffer(newer, "med-a", 30)?.id).toBe("OFR-010");
  });

  it("applies a percent on the line after the offer and caps a flat bill discount", () => {
    const priced = priceLine([offer({})], "med-a", 30, 1, { type: "percent", value: 10 });
    expect(priced.unitPrice).toBe(24.3);
    expect(priced.offerDiscount).toBe(3);
    expect(priced.extraDiscount).toBe(2.7);
    expect(discountAmount({ type: "flat", value: 100 }, priced.net)).toBe(24.3);
    expect(priceLine([], "med-a", 30, 1, { type: "flat", value: 40 }).unitPrice).toBe(0);
    expect(priceLine([offer({ value: "nope" })], "med-a", 30, 1).unitPrice).toBe(30);
    expect(includedGst(27, 12)).toEqual({ gst: 2.89, cgst: 1.45, sgst: 1.44 });
    expect(includedGst(0, 12)).toEqual({ gst: 0, cgst: 0, sgst: 0 });
  });

  it("rejects a discount above the role cap or below the batch cost", () => {
    expect(lineDiscountProblem("staff", "percent", 150, 30, 10)).toBe(
      "Staff can give up to 10% off. Enter 10 or less.",
    );
    expect(lineDiscountProblem("staff", "percent", 100, 30, 10)).toBe(
      "Staff can give up to 10% off. Enter 10 or less.",
    );
    expect(lineDiscountProblem("staff", "flat", 5, 30, 10)).toBe(
      "Staff can give up to ₹3.00 off this amount (10%). Enter ₹3.00 or less.",
    );
    expect(lineDiscountProblem("staff", "percent", 10, 30, 10)).toBeNull();
    expect(lineDiscountProblem("owner", "percent", 100, 30, 10)).toBe(
      "This discount would bring the selling price below cost. Enter a smaller amount.",
    );
    expect(lineDiscountProblem("owner", "percent", 50, 30, 20)).toBe(
      "This discount would bring the selling price below cost. Enter a smaller amount.",
    );
    expect(lineDiscountProblem("owner", "percent", 20, 30, 10)).toBeNull();
    expect(lineDiscountProblem("owner", "percent", 10, 10, 10, true)).toBeNull();
    expect(lineDiscountProblem("owner", "percent", 100, 10, 10, true)).toBe(
      "This discount would bring the selling price below cost. Enter a smaller amount.",
    );
    expect(billDiscountProblem("owner", "percent", 50, 20, 20)).toBe(
      "This discount would bring the selling price below cost. Enter a smaller amount.",
    );
    expect(billDiscountProblem("owner", "percent", 50, 20, 20, true)).toBeNull();
    expect(billDiscountProblem("staff", "percent", 100, 27, 10)).toBe(
      "Staff can give up to 10% off. Enter 10 or less.",
    );
    expect(billDiscountProblem("owner", "percent", 100, 27, 10)).toBe(
      "This discount would bring the selling price below cost. Enter a smaller amount.",
    );
    expect(billDiscountProblem("owner", "percent", 10, 27, 10)).toBeNull();
    expect(lineDiscountProblem("owner", "percent", 101, 30, 10)).toBe(
      "Discount cannot be more than 100%.",
    );
    expect(billDiscountProblem("staff", "percent", 10, 90, 10, false, 10)).toBe(
      "Row and bill discounts together cannot be more than 10%. Enter a smaller amount.",
    );
    expect(billDiscountProblem("staff", "flat", 5, 95, 10, false, 5)).toBeNull();
    expect(billDiscountProblem("staff", "none", 0, 90, 10, false, 10)).toBeNull();
    expect(billDiscountProblem("owner", "percent", 10, 90, 10, false, 10)).toBeNull();
    expect(billDiscountProblem("owner", "flat", 30, 20, 0)).toBe(
      "Discount cannot be more than ₹20.00 (100% of this amount). Enter ₹20.00 or less.",
    );
  });

  it("keeps a quantity past the batch and offers the rest from the next batch", () => {
    const dolo = product({
      productId: "dolo",
      name: "Dolo 650",
      batches: [
        { batchNo: "UI-TODAY", expiry: "2027-06", qty: 22, rate: "10.00", mrp: "30.00", gst: 12 },
        {
          batchNo: "MLB24D0650",
          expiry: "2027-01",
          qty: 18,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
        },
      ],
    });
    const line: CartLine = {
      key: "line-1",
      productId: "dolo",
      batchNo: "MLB24D0650",
      qty: 1,
      discountType: "none",
      discountValue: 0,
    };
    const typed = setQuantity([line], "line-1", 25);
    expect(typed[0]?.qty).toBe(25);
    expect(setQuantity([line], "line-1", 0)[0]?.qty).toBe(0);
    expect(setQuantity([{ ...line, looseQty: 2 }], "line-1", 0)[0]?.qty).toBe(0);
    expect(stockWarning(typed, [dolo], today)).toEqual({
      key: "line-1",
      message: "Only 18 in this batch — add 7 from UI-TODAY?",
      lines: [
        { ...line, qty: 18 },
        {
          key: "line-2",
          productId: "dolo",
          batchNo: "UI-TODAY",
          qty: 7,
          discountType: "none",
          discountValue: 0,
        },
      ],
    });
    const over = setQuantity([line], "line-1", 100);
    expect(stockWarning(over, [dolo], today)).toEqual({
      key: "line-1",
      message: "Only 40 in stock",
      lines: null,
    });
    expect(chooseBatch(over, "line-1", "UI-TODAY", dolo, today)[0]?.qty).toBe(100);
    const held: CartLine = {
      key: "line-2",
      productId: "dolo",
      batchNo: "UI-TODAY",
      qty: 20,
      discountType: "none",
      discountValue: 0,
    };
    expect(stockWarning([...typed, held], [dolo], today)?.message).toBe("Only 20 in stock");
  });
});

describe("loose cart", () => {
  it("carries a full strip of tablets into the strip count", () => {
    const line: CartLine = {
      key: "line-1",
      productId: "med-a",
      batchNo: "B1",
      qty: 2,
      looseQty: 0,
      discountType: "none",
      discountValue: 0,
    };
    expect(setPart([line], "line-1", 2, 10, 10)[0]).toMatchObject({ qty: 3, looseQty: 0 });
    expect(setPart([line], "line-1", 2, 3, 10)[0]).toMatchObject({ qty: 2, looseQty: 3 });
    expect(setPart([line], "line-1", Number.NaN, 0, 0)[0]?.qty).toBe(0);
    expect(setPart([line], "line-1", 0, 0, 10)[0]).toMatchObject({ qty: 0, looseQty: 0 });
    expect(setPart([{ ...line, key: "other" }], "line-1", 1, 1, 10)[0]?.key).toBe("other");
    const loose = product({
      sellLoose: true,
      unitsPerPack: 10,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 1,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
          looseQty: 4,
        },
      ],
    });
    const base = {
      lines: [line],
      products: [loose],
      patientName: "Ada",
      patientPhone: "9876543210",
      today,
    };
    expect(chargeBlockReason({ ...base, lines: [{ ...line, qty: 0, looseQty: 0 }] })).toBe(
      "Enter a quantity of at least 1 that is still in stock.",
    );
    expect(chargeBlockReason({ ...base, lines: [{ ...line, qty: 1, looseQty: 10 }] })).toBe(
      "Enter a loose quantity below one strip, or sell full strips instead.",
    );
    expect(
      chargeBlockReason({
        ...base,
        products: [product()],
        lines: [{ ...line, looseQty: 2 }],
      }),
    ).toBe("Enter a loose quantity below one strip, or sell full strips instead.");
    expect(chargeBlockReason({ ...base, lines: [{ ...line, qty: 1, looseQty: 5 }] })).toBe(
      "Quantity is more than stock for this batch. Enter a lower quantity or split across batches.",
    );
    expect(chargeBlockReason({ ...base, lines: [{ ...line, qty: 0, looseQty: 3 }] })).toBeNull();
    expect(
      sellableBatches(
        product({
          sellLoose: true,
          batches: [
            {
              batchNo: "Z",
              expiry: "2027-01",
              qty: 0,
              rate: "1",
              mrp: "1",
              gst: 12,
            },
            {
              batchNo: "B1",
              expiry: "2027-06",
              qty: 0,
              rate: "1",
              mrp: "1",
              gst: 12,
              looseQty: 2,
            },
          ],
        }),
        today,
      ).map((batch) => batch.batchNo),
    ).toEqual(["B1"]);
    const full = product({
      sellLoose: true,
      unitsPerPack: 10,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 1,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
          looseQty: 0,
        },
      ],
    });
    expect(
      addProduct(addProduct(addProduct([], full, today).lines, full, today).lines, full, today)
        .error,
    ).toBe("Only 1 left");
    const unpacked = product({
      sellLoose: true,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 2,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
        },
      ],
    });
    expect(
      chargeBlockReason({
        ...base,
        products: [unpacked],
        lines: [{ ...line, qty: -1, looseQty: 1 }],
      }),
    ).toBe("Enter a loose quantity below one strip, or sell full strips instead.");
    const tabletsOnly = product({
      sellLoose: true,
      unitsPerPack: 10,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 0,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
          looseQty: 4,
        },
      ],
    });
    expect(addProduct([], tabletsOnly, today).lines[0]).toMatchObject({ qty: 0 });
    const open = product({
      sellLoose: true,
      unitsPerPack: 10,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 1,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
          looseQty: 4,
        },
      ],
    });
    expect(setPart([line], "line-1", 1, Number.NaN, 10)[0]).toMatchObject({ qty: 1, looseQty: 0 });
    const once = addProduct([], open, today);
    const withOther = [
      ...once.lines,
      { ...once.lines[0]!, key: "keep", qty: 1, discountType: "none" as const, discountValue: 0 },
    ];
    const twice = addProduct(withOther, open, today);
    expect(twice.lines.find((row) => row.key === "keep")).toMatchObject({ looseQty: 1 });
    expect(
      addProduct(twice.lines, open, today).lines.find((row) => row.key === "keep"),
    ).toMatchObject({
      looseQty: 2,
    });
    const bare = product({
      sellLoose: true,
      unitsPerPack: 10,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 1,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
        },
      ],
    });
    expect(
      addProduct(addProduct(addProduct([], bare, today).lines, bare, today).lines, bare, today)
        .error,
    ).toBe("Only 1 left");
    const unpackedFull = product({
      sellLoose: true,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 1,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
        },
      ],
    });
    expect(
      addProduct(
        addProduct(addProduct([], unpackedFull, today).lines, unpackedFull, today).lines,
        unpackedFull,
        today,
      ).error,
    ).toBe("Only 1 left");
  });

  it("clears a line discount when hospital rate switches to purchase", () => {
    const lines: CartLine[] = [
      {
        key: "line-1",
        productId: "med-a",
        batchNo: "B1",
        qty: 1,
        discountType: "percent",
        discountValue: 10,
        rate: "mrp",
      },
    ];
    expect(setLineRate(lines, "line-1", "purchase")[0]).toMatchObject({
      rate: "purchase",
      discountType: "none",
      discountValue: 0,
    });
    expect(setLineRate(lines, "missing", "mrp")[0]?.discountType).toBe("percent");
    expect(setLineRate(lines, "line-1", "mrp")[0]?.discountValue).toBe(10);
  });
});
