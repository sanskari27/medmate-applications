import { describe, expect, it, vi } from "vitest";
import { downloadSample, draftFromCsv, parsePurchaseCsv } from ".";

const sample = `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DRS091817,MLB24D0650,2027-08,20,2,18.27,22.84,12
DRS074347,GSK24C0500,2027-11,10,1,15.62,19.53,12
DRS033955,ALB25A0500,2028-01,5,0,101.38,126.73,12
DRS232735,SUN25P0020,2027-09,10,1,103.50,129.38,12
DRS192698,CIP25M0010,2028-03,4,0,212.18,265.22,12
DRS136695,USV24G0250,2027-06,15,0,15.44,19.3,12
DRS280880,TOR25S0250,2028-02,6,1,130.83,163.54,12
DR036431,PFZ24B0020,2027-12,8,0,54.88,68.6,12
DR077268,RBI25D0125,2028-06,12,0,52.56,65.7,18
`;

describe("parsePurchaseCsv", () => {
  it("reads the purchase sample", () => {
    const parsed = parsePurchaseCsv(sample);
    expect(parsed.issues).toEqual([]);
    expect(parsed.lines).toHaveLength(9);
    expect(parsed.lines[0]).toMatchObject({
      productId: "DRS091817",
      batchNo: "MLB24D0650",
      expiry: "2027-08",
      qty: 20,
      freeQty: 2,
      rate: "18.27",
      mrp: "22.84",
      gst: "12",
    });
    expect(parsed.lines[8]).toMatchObject({
      productId: "DR077268",
      mrp: "65.7",
      gst: "18",
    });
  });

  it("accepts english headers and ignores extra columns", () => {
    const parsed =
      parsePurchaseCsv(`Product Id,Batch Number,Expiry Date,Quantity,Free Qty,Purchase Rate,MRP,GST %,Notes
DRS091817,MLB24D0650,2027-08,20,2,18.27,22.84,12,skip this
`);
    expect(parsed.issues).toEqual([]);
    expect(parsed.lines).toEqual([
      expect.objectContaining({
        productId: "DRS091817",
        batchNo: "MLB24D0650",
        expiry: "2027-08",
        qty: 20,
        freeQty: 2,
        rate: "18.27",
        mrp: "22.84",
        gst: "12",
      }),
    ]);
  });

  it("reads the trade discount and allows a sheet without one", () => {
    const parsed = parsePurchaseCsv(`product_id,batch_no,expiry,qty,free,rate,Disc %,mrp,gst
DR100,B1,2027-06,1,0,10,7.5,18,12
DR200,B1,2027-06,1,0,10,,18,12
DR300,B1,2027-06,1,0,10,101,18,12
`);
    expect(parsed.lines.map((line) => line.discount)).toEqual(["7.5", ""]);
    expect(draftFromCsv(parsed.lines[0]!, "Crocin").discount).toBe("7.5");
    expect(parsed.issues).toEqual([
      { line: 4, message: "Enter the trade discount as a percent from 0 to 100." },
    ]);
    expect(parsePurchaseCsv(sample).lines[0]?.discount).toBe("");
  });

  it("rejects a sheet that is missing a required column", () => {
    const parsed = parsePurchaseCsv("Product Id,Notes\nDRS091817,hello\n");
    expect(parsed.lines).toEqual([]);
    expect(parsed.issues).toEqual([
      { line: 1, message: "Use the sample CSV headers so each column can be read." },
    ]);
  });

  it("rejects an empty sheet and each bad cell", () => {
    expect(parsePurchaseCsv("").issues).toEqual([
      { line: 1, message: "Use the sample CSV headers so each column can be read." },
    ]);
    expect(parsePurchaseCsv("\n  \n").issues[0]?.message).toBe(
      "Use the sample CSV headers so each column can be read.",
    );
    const parsed = parsePurchaseCsv(
      `\uFEFFproduct_id,batch_no,qty,quantity,expiry,free,rate,mrp,gst\r
\r
,B1,1,9,2027-01,0,1,1,0\r
P,${"B".repeat(41)},1,9,2027-01,0,1,1,0\r
P,,1,9,2027-01,0,1,1,0\r
P,B1,1,9,2027-13,0,1,1,0\r
P,B1,1.5,9,2027-01,0,1,1,0\r
P,B1,1,9,2027-01,1.5,1,1,0\r
P,B1,0,9,2027-01,0,1,1,0\r
P,B1,1,9,2027-01,0,1.234,1,0\r
P,B1,1,9,2027-01,0,1,no,0\r
P,B1,1,9,2027-01,0,1,1,3\r
P,B1,1,9,2027-01,0,1,1, 0 \r
P
`,
    );
    expect(parsed.issues.map((issue) => issue.message)).toEqual([
      "Enter a product ID for this row.",
      "Enter a batch number of 40 characters or fewer.",
      "Enter a batch number of 40 characters or fewer.",
      "Enter expiry as YYYY-MM, such as 2027-06.",
      "Enter qty and free as whole numbers.",
      "Enter qty and free as whole numbers.",
      "Enter at least one billed or free unit.",
      "Enter a valid purchase rate in rupees.",
      "Enter a valid MRP in rupees.",
      "Enter a recognised GST percent, such as 5, 12, or 18.",
      "Enter a batch number of 40 characters or fewer.",
    ]);
    expect(parsed.lines).toEqual([
      expect.objectContaining({ productId: "P", qty: 1, freeQty: 0, gst: "0" }),
    ]);
  });

  it("downloads the sample csv", () => {
    if (typeof URL.createObjectURL !== "function") {
      Object.defineProperty(URL, "createObjectURL", {
        configurable: true,
        writable: true,
        value: () => "blob:sample",
      });
    }
    if (typeof URL.revokeObjectURL !== "function") {
      Object.defineProperty(URL, "revokeObjectURL", {
        configurable: true,
        writable: true,
        value: () => undefined,
      });
    }
    const create = vi.spyOn(URL, "createObjectURL").mockImplementation(() => "blob:sample");
    const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined);
    downloadSample();
    expect(create).toHaveBeenCalled();
    expect(click).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalledWith("blob:sample");
  });

  it("rejects an expired batch and keeps a current-month expiry", () => {
    const today = new Date("2026-12-22T00:00:00+05:30");
    const expired = parsePurchaseCsv(
      `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2026-11,1,0,10,18,12
`,
      today,
    );
    expect(expired.lines).toEqual([]);
    expect(expired.issues).toEqual([
      { line: 2, message: "Batch is expired. Enter an expiry of this month or later." },
    ]);
    const current = parsePurchaseCsv(
      `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2026-12,1,0,20,18,12
`,
      today,
    );
    expect(current.issues).toEqual([]);
    expect(current.lines[0]).toMatchObject({ expiry: "2026-12", rate: "20", mrp: "18" });
  });

  it("ignores leftover loose columns on an old purchase file", () => {
    const parsed =
      parsePurchaseCsv(`product_id,batch_no,expiry,qty,free,rate,mrp,gst,loose,units_per_pack
DR100,B1,2027-06,1,0,10,12,12,yes,10
`);
    expect(parsed.issues).toEqual([]);
    expect(parsed.lines[0]).toMatchObject({ productId: "DR100", qty: 1, gst: "12" });
    expect(draftFromCsv(parsed.lines[0]!, "Crocin")).toMatchObject({
      productId: "DR100",
      name: "Crocin",
      qty: "1",
    });
  });
});
