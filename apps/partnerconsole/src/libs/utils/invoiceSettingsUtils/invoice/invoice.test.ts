import { describe, expect, it } from "vitest";
import { SAMPLE_LINES, computeInvoice, formatInr, formatInr2, onlineAdjustments } from "./invoice";

describe("computeInvoice", () => {
  it("backs GST out of the sample lines", () => {
    const totals = computeInvoice(SAMPLE_LINES);
    expect(formatInr2(totals.gross)).toBe("₹63.00");
    expect(totals.payable).toBe(63);
    expect(formatInr(totals.payable)).toBe("₹63.00");
    expect(totals.lines.map((line) => line.gst)).toEqual([5, 12]);
  });

  it("keeps the customer payable, including the coupon and delivery fees", () => {
    const adjustments = onlineAdjustments("270.00", "20.00", "265.40");
    const totals = computeInvoice(
      [
        {
          name: "Crocin",
          hsn: "300490",
          batchNo: "B1",
          expiry: "2099-01",
          qty: 3,
          mrp: 100,
          price: 90,
          gst: 12,
        },
      ],
      adjustments.discount,
      adjustments,
    );
    expect(totals.discount).toBe(20);
    expect(totals.charges).toBe(15.4);
    expect(totals.payable).toBe(265.4);
    expect(totals.exact).toBe(true);
    expect(formatInr2(totals.payable)).toBe("₹265.40");
  });

  it("rounds an empty bill and treats missing online amounts as zero", () => {
    const totals = computeInvoice([], -5);
    expect(totals.gross).toBe(0);
    expect(totals.discount).toBe(0);
    expect(totals.payable).toBe(0);
    expect(totals.exact).toBe(false);
    const huge = computeInvoice(SAMPLE_LINES, 10_000);
    expect(huge.discount).toBe(huge.gross);
    expect(onlineAdjustments(null, null, null)).toEqual({
      discount: 0,
      charges: 0,
      payable: 0,
    });
  });
});
