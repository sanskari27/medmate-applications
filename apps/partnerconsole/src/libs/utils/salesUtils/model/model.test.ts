import { describe, expect, it } from "vitest";
import {
  canOpenSales,
  canReturnSale,
  channelLabel,
  channelTone,
  filterSales,
  inr2,
  payLabel,
  tenderTone,
  refundAmount,
  returnBlockReason,
  returnDraft,
  saleDate,
  salePeriod,
  salePeriodRange,
  shiftDay,
  visibleBills,
  type SaleLine,
  type SaleRow,
} from "./model";

const line = (position: number, qty: number, unitPrice: string, returnedQty = 0) => ({
  position,
  qty,
  unitPrice,
  returnedQty,
});

describe("sale refund", () => {
  it("gives the extra paisa to the earliest units and the remainder to the last line", () => {
    expect(refundAmount([line(0, 3, "4.00")], "2.00", [{ position: 0, qty: 1 }])).toBe("3.34");
    expect(refundAmount([line(0, 3, "4.00", 1)], "2.00", [{ position: 0, qty: 2 }])).toBe("6.66");
    expect(
      refundAmount([line(0, 3, "10.00"), line(1, 1, "20.00")], "5.00", [
        { position: 0, qty: 3 },
        { position: 1, qty: 1 },
      ]),
    ).toBe("45.00");
    expect(refundAmount([line(0, 2, "0.00")], "1.00", [{ position: 0, qty: 2 }])).toBe("0.00");
  });
});

describe("sale labels", () => {
  it("reads role, channel, and payment", () => {
    expect(canOpenSales("owner", undefined)).toBe(true);
    expect(canOpenSales("staff", undefined)).toBe(false);
    expect(canOpenSales("staff", ["sales:read"])).toBe(true);
    expect(canOpenSales(null, [])).toBe(false);
    expect(canReturnSale("owner", undefined)).toBe(true);
    expect(canReturnSale("staff", undefined)).toBe(false);
    expect(canReturnSale("staff", ["sales:return"])).toBe(true);
    expect(channelLabel("online")).toBe("Online");
    expect(channelLabel("hospital")).toBe("Hospital");
    expect(channelLabel("counter")).toBe("Counter");
    expect(channelLabel(null)).toBe("Counter");
    expect(channelLabel(undefined)).toBe("Counter");
    expect(channelTone("online")).toBe("blue");
    expect(channelTone("hospital")).toBe("teal");
    expect(channelTone("counter")).toBe("gray");
    expect(channelTone(null)).toBe("gray");
    expect(tenderTone("cash")).toBe("gray");
    expect(tenderTone("udhaar")).toBe("amber");
    expect(tenderTone("card")).toBe("blue");
    expect(tenderTone("upi")).toBe("blue");
    expect(tenderTone("cod")).toBe("teal");
    expect(tenderTone("return")).toBe("rose");
    expect(tenderTone(null)).toBe("gray");
    expect(payLabel("cash")).toBe("Cash");
    expect(payLabel("udhaar")).toBe("Udhaar");
    expect(payLabel("upi")).toBe("UPI");
    expect(payLabel("card")).toBe("Card");
    expect(payLabel("cod")).toBe("Cash on delivery");
    expect(payLabel("return")).toBe("Return");
    expect(payLabel("credit")).toBe("—");
    expect(payLabel(null)).toBe("—");
    expect(payLabel(undefined)).toBe("—");
    expect(inr2("1000.5")).toBe("₹1,000.50");
    expect(inr2("-10")).toBe("-₹10.00");
    expect(saleDate("2026-11-13T09:00:00Z")).toEqual(expect.any(String));
    expect(shiftDay("2026-12-01", -1)).toBe("2026-11-30");
    expect(salePeriodRange(1, "2026-12-19")).toEqual({ from: "2026-12-19", to: "2026-12-19" });
    expect(salePeriodRange(2, "2026-12-19")).toEqual({ from: "2026-12-18", to: "2026-12-19" });
    expect(salePeriod("2026-12-19", "2026-12-19", "2026-12-19")).toBe("1");
    expect(salePeriod("2026-12-13", "2026-12-19", "2026-12-19")).toBe("7");
    expect(salePeriod("2026-12-01", "2026-12-19", "2026-12-19")).toBe("custom");
  });
});

const saleLine = (patch: Partial<SaleLine> = {}): SaleLine => ({
  position: 0,
  productId: null,
  name: "Crocin",
  composition: null,
  batchNo: "B1",
  expiry: "2027-01",
  qty: 3,
  returnedQty: 0,
  mrp: "10.00",
  unitPrice: "4.00",
  gst: 12,
  amount: "12.00",
  ...patch,
});

describe("sale return draft", () => {
  it("rejects a blank, a word, and a qty above what is left", () => {
    const lines = [
      saleLine(),
      saleLine({ position: 1, qty: 1, unitPrice: null, returnedQty: null }),
    ];
    expect(returnBlockReason(lines, {}, "0")).toBe("Enter how many units to return.");
    expect(returnBlockReason(lines, { 0: "9" }, "0")).toBe(
      "Return quantity cannot be more than what was sold on this bill.",
    );
    expect(returnBlockReason(lines, { 0: "2a" }, "0")).toBe(
      "Return quantity cannot be more than what was sold on this bill.",
    );
    expect(returnDraft(lines, { 0: "", 1: "0" }, "0").ready).toBe(false);
    const ready = returnDraft(lines, { 0: "1" }, "0.00");
    expect(ready.ready).toBe(true);
    expect(ready.amount).not.toBe("0.00");
    expect(returnBlockReason(lines, { 0: "1" }, "0")).toBeNull();
    expect(returnBlockReason([saleLine({ qty: 1, returnedQty: 2 })], {}, "0")).toBe(
      "Enter how many units to return.",
    );
  });

  it("refunds a mixed strip and tablet line by price weight", () => {
    const mixed = saleLine({
      qty: 2,
      looseQty: 3,
      unitPrice: "30.00",
      looseUnitPrice: "3.00",
      amount: "69.00",
    });
    expect(refundAmount([mixed], "0.00", [{ position: 0, qty: 2, looseQty: 3 }])).toBe("69.00");
    expect(refundAmount([mixed], "0.00", [{ position: 0, qty: 0, looseQty: 3 }])).toBe("9.00");
    expect(refundAmount([mixed], "0.00", [{ position: 0, qty: 1 }])).toBe("30.00");
    expect(
      refundAmount(
        [saleLine({ qty: 1, looseQty: 2, unitPrice: "0.00", looseUnitPrice: "0.00" })],
        "0.00",
        [{ position: 0, qty: 0, looseQty: 2 }],
      ),
    ).toBe("0.00");
    expect(refundAmount([saleLine({ looseQty: 2 })], "0.00", [{ position: 0, qty: 1 }])).toBe(
      "4.00",
    );
    expect(
      refundAmount(
        [
          saleLine({
            qty: 1,
            unitPrice: null,
            looseQty: 2,
            looseUnitPrice: "3.00",
            amount: "6.00",
          }),
        ],
        "0.00",
        [{ position: 0, qty: 0, looseQty: 2 }],
      ),
    ).toBe("6.00");
    expect(
      refundAmount(
        [
          saleLine({
            qty: 2,
            looseQty: 3,
            unitPrice: "30.00",
            looseUnitPrice: "3.00",
            returnedQty: null,
          }),
        ],
        "0.00",
        [{ position: 0, qty: 1 }],
      ),
    ).not.toBe("0.00");
    expect(returnDraft([saleLine({ looseQty: 2 })], {}, "0", { 0: "no" }).rows[0]?.ok).toBe(false);
  });

  it("skips unknown lines, zero qty, and a bill with nothing to share", () => {
    expect(
      refundAmount([saleLine({ unitPrice: null, returnedQty: null })], "0", [
        { position: 9, qty: 1 },
        { position: 0, qty: 0 },
      ]),
    ).toBe("0.00");
    expect(
      refundAmount([saleLine({ qty: 1, unitPrice: "10.00", returnedQty: null })], "0", [
        { position: 0, qty: 1 },
      ]),
    ).toBe("10.00");
    expect(
      refundAmount([saleLine({ unitPrice: "1.00", qty: 1 })], "20.00", [{ position: 0, qty: 1 }]),
    ).toContain("-");
    expect(
      refundAmount(
        [
          saleLine({ qty: 1, unitPrice: "1.00" }),
          saleLine({ position: 1, qty: 1, unitPrice: "1.00" }),
        ],
        "0.01",
        [{ position: 0, qty: 1 }],
      ),
    ).toContain(".");
    expect(
      refundAmount([saleLine({ unitPrice: "0.00" }), saleLine({ position: 1 })], "-1.00", []),
    ).toBe("0.00");
    expect(
      refundAmount(
        [
          saleLine({ qty: 2, unitPrice: "10.00" }),
          saleLine({ position: 1, qty: 2, unitPrice: "10.00" }),
        ],
        "-1.00",
        [
          { position: 0, qty: 1 },
          { position: 1, qty: 1 },
        ],
      ),
    ).toContain(".");
  });
});

const rows: SaleRow[] = [
  {
    type: "sale",
    number: "INV-0001",
    patientName: "Ada",
    patientPhone: "",
    tender: "cash",
    channel: "counter",
    soldAt: "2026-11-12T05:00:00Z",
    items: 2,
    payable: "72.00",
  },
  {
    type: "sale",
    number: "INV-0002",
    patientName: "Bea",
    patientPhone: "",
    tender: "udhaar",
    channel: "online",
    soldAt: "2026-11-12T06:00:00Z",
    items: 1,
    payable: "24.00",
  },
  {
    type: "return",
    number: "RET-001",
    patientName: "Ada",
    patientPhone: "",
    tender: "return",
    channel: "counter",
    soldAt: "2026-11-12T07:00:00Z",
    items: 1,
    payable: "3.00",
  },
];

describe("sale search", () => {
  it("matches invoice, patient, phone, and tender", () => {
    expect(filterSales(rows, "  ").map((row) => row.number)).toEqual([
      "INV-0001",
      "INV-0002",
      "RET-001",
    ]);
    expect(filterSales(rows, "ret").map((row) => row.number)).toEqual(["RET-001"]);
    expect(filterSales(rows, "inv-0001").map((row) => row.number)).toEqual(["INV-0001"]);
    expect(filterSales(rows, "INV 0001").map((row) => row.number)).toEqual(["INV-0001"]);
    expect(filterSales(rows, "inv0001").map((row) => row.number)).toEqual(["INV-0001"]);
    expect(filterSales(rows, "---")).toEqual([]);
    expect(filterSales(rows, "bea").map((row) => row.number)).toEqual(["INV-0002"]);
    expect(
      filterSales([{ ...rows[0], patientName: "Mary-Ann" }], "mary ann").map((row) => row.number),
    ).toEqual(["INV-0001"]);
    expect(filterSales(rows, "udhaar").map((row) => row.number)).toEqual(["INV-0002"]);
    expect(filterSales(rows, "return").map((row) => row.number)).toEqual(["RET-001"]);
    expect(
      filterSales([{ ...rows[0], tender: "cod" }], "delivery").map((row) => row.number),
    ).toEqual(["INV-0001"]);
    expect(filterSales([{ ...rows[0]!, tender: null }], "cash")).toEqual([]);
    expect(filterSales(rows, "nobody")).toEqual([]);
    expect(visibleBills(rows, "", "counter", "", "").map((row) => row.number)).toEqual([
      "INV-0001",
      "RET-001",
    ]);
    const hospital = { ...rows[0]!, number: "INV-H", channel: "hospital" as const };
    expect(visibleBills([...rows, hospital], "", "", "", "").map((row) => row.number)).toEqual([
      "INV-0001",
      "INV-0002",
      "RET-001",
      "INV-H",
    ]);
    expect(
      visibleBills([...rows, hospital], "", "hospital", "", "").map((row) => row.number),
    ).toEqual(["INV-H"]);
    expect(visibleBills(rows, "", "", "2026-11-13", "").map((row) => row.number)).toEqual([]);
    expect(visibleBills(rows, "", "", "", "2026-11-01").map((row) => row.number)).toEqual([]);
    expect(visibleBills(rows, "", "", "2026-11-01", "2026-11-30").map((row) => row.number)).toEqual(
      ["INV-0001", "INV-0002", "RET-001"],
    );
    expect(
      filterSales([{ ...rows[0], patientPhone: "9886012345" }], "9886012345").map(
        (row) => row.number,
      ),
    ).toEqual(["INV-0001"]);
    expect(
      filterSales([{ ...rows[0], patientPhone: "+91 98860-12345" }], "98860 12345").map(
        (row) => row.number,
      ),
    ).toEqual(["INV-0001"]);
  });
});
