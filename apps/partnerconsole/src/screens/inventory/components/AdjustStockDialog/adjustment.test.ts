import { describe, expect, it } from "vitest";
import { adjustPayload, adjustProblem, type AdjustLine } from "./adjustment";

const today = new Date("2026-12-23T06:00:00Z");

function line(patch: Partial<AdjustLine> = {}): AdjustLine {
  return {
    key: "k",
    productId: "p1",
    name: "Crocin",
    batchNo: "B1",
    expiry: "2027-03",
    qty: "5",
    freeQty: "",
    looseQty: "",
    loose: true,
    rate: "10.00",
    discount: "",
    mrp: "18.00",
    gst: "12",
    batches: [{ batchNo: "B1", expiry: "2027-03", qty: 7, rate: "10.00", mrp: "18.00", gst: 12 }],
    ...patch,
  };
}

describe("adjustProblem", () => {
  it("asks for a medicine, a batch and one line per batch", () => {
    expect(adjustProblem("count", [])).toBe("Add at least one medicine.");
    expect(adjustProblem("count", [line({ batchNo: " " })])).toBe("Enter the batch for Crocin.");
    expect(adjustProblem("count", [line(), line({ batchNo: "b1 " })])).toBe(
      "Batch b1 of Crocin is on two lines.",
    );
  });

  it("checks the opening stock fields and expiry", () => {
    expect(adjustProblem("opening", [line({ gst: "" })], today)).toBe(
      "Enter the expiry, quantity, rate, MRP and GST for Crocin.",
    );
    expect(adjustProblem("opening", [line({ expiry: "2026-11" })], today)).toBe(
      "Batch is expired. Enter an expiry of this month or later.",
    );
    expect(adjustProblem("opening", [line({ expiry: "2026-12" })], today)).toBeNull();
  });

  it("allows a zero count but not a zero loss", () => {
    expect(adjustProblem("count", [line({ qty: "0" })])).toBeNull();
    expect(adjustProblem("count", [line({ qty: "" })])).toBe("Enter the quantity for Crocin.");
    expect(adjustProblem("count", [line({ looseQty: "x" })])).toBe(
      "Enter the loose count for Crocin.",
    );
    expect(adjustProblem("lost", [line({ qty: "0" })])).toBe("Enter the quantity for Crocin.");
    expect(adjustProblem("damaged", [line({ qty: "1.5" })])).toBe("Enter the quantity for Crocin.");
    expect(adjustProblem("expired", [line()])).toBeNull();
  });

  it("wants a real change in a correction and allows a past expiry", () => {
    expect(adjustProblem("correction", [line()], today)).toBe("Change something for Crocin.");
    expect(adjustProblem("correction", [line({ mrp: "" })], today)).toBe(
      "Check the expiry, rate and MRP for Crocin.",
    );
    expect(adjustProblem("correction", [line({ expiry: "2026-01" })], today)).toBeNull();
    const old = line({ gst: "" });
    old.batches = [{ ...old.batches[0]!, gst: null }];
    expect(adjustProblem("correction", [old], today)).toBe("Change something for Crocin.");
  });
});

describe("adjustPayload", () => {
  it("sends only the fields of each reason", () => {
    expect(adjustPayload("opening", " Go live ", [line({ batchNo: " B1 " })])).toEqual({
      reason: "opening",
      note: "Go live",
      lines: [
        {
          productId: "p1",
          batchNo: "B1",
          expiry: "2027-03",
          qty: 5,
          freeQty: 0,
          rate: 10,
          mrp: 18,
          gst: 12,
        },
      ],
    });
    expect(adjustPayload("count", "", [line({ looseQty: "3" })])).toEqual({
      reason: "count",
      lines: [{ productId: "p1", batchNo: "B1", qty: 5, looseQty: 3 }],
    });
    expect(adjustPayload("count", "", [line()]).lines[0]).toEqual({
      productId: "p1",
      batchNo: "B1",
      qty: 5,
    });
    expect(adjustPayload("damaged", "", [line({ looseQty: "3" })]).lines[0]).toEqual({
      productId: "p1",
      batchNo: "B1",
      qty: 5,
    });
    expect(
      adjustPayload("correction", "", [
        line({ expiry: "2028-01", rate: "11", mrp: "19", gst: "5" }),
      ]).lines[0],
    ).toEqual({ productId: "p1", batchNo: "B1", expiry: "2028-01", rate: 11, mrp: 19, gst: 5 });
  });
});
