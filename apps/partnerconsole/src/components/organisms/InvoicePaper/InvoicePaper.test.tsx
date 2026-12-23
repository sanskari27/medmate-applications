import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { InvoiceLine } from "@/libs/utils/invoiceSettingsUtils/invoice";
import type { InvoicePharmacy, InvoiceTemplate } from "@/libs/utils/invoiceSettingsUtils/model";
import { InvoicePaper, type InvoiceSale } from "./InvoicePaper";

const pharmacy: InvoicePharmacy = {
  name: "Care Pharmacy",
  address: "12 Market Road",
  phone: "9886012345",
  email: "a@b.c",
  gstin: "29ABCDE1234F1Z5",
  drugLicenceNo: "DL-1",
  pharmacistName: "Asha",
};

const line = (patch: Partial<InvoiceLine> = {}): InvoiceLine => ({
  name: "Crocin",
  hsn: "3004",
  batchNo: "B1",
  expiry: "2027-01",
  qty: 2,
  mrp: 20,
  price: 10,
  gst: 12,
  ...patch,
});

const bill = (patch: Partial<InvoiceSale> = {}): InvoiceSale => ({
  number: "INV-1",
  soldAt: Date.UTC(2026, 10, 13),
  patientName: "Ada",
  patientPhone: "9886012345",
  prescribedBy: "Dr. Rao",
  tender: "upi",
  billDiscount: 5,
  charges: 15,
  payable: 30,
  lines: [line(), line({ name: "Plain", hsn: "" })],
  ...patch,
});

function paper(template: InvoiceTemplate, extra: Partial<Parameters<typeof InvoicePaper>[0]> = {}) {
  return (
    <InvoicePaper
      template={template}
      accent="#1B3D29"
      title="TAX INVOICE"
      prefix="CARE"
      signatory="Owner"
      bankLine=""
      showBank={false}
      terms=""
      showLogo={false}
      showStamp={false}
      logoUrl={null}
      stampUrl={null}
      pharmacy={pharmacy}
      {...extra}
    />
  );
}

describe("InvoicePaper", () => {
  afterEach(() => cleanup());
  it("prints the buyer GSTIN and IGST on a sale to another state", () => {
    const other = bill({ buyerGstin: "27ABCDE1234F1Z5", interstate: true });
    const view = render(paper("classic", { bill: other }));
    expect(screen.getByText("Buyer GSTIN:")).toBeTruthy();
    expect(screen.getByText("27ABCDE1234F1Z5")).toBeTruthy();
    expect(screen.getByText("IGST 12%")).toBeTruthy();
    expect(screen.queryByText(/CGST/)).toBeNull();
    view.rerender(paper("thermal", { bill: other }));
    expect(screen.getByText("Buyer GSTIN 27ABCDE1234F1Z5")).toBeTruthy();
    expect(screen.getByText("IGST 12%")).toBeTruthy();
    view.rerender(
      paper("classic", { bill: bill({ buyerGstin: "29ZZZZZ1234F1Z5", interstate: false }) }),
    );
    expect(screen.getByText("29ZZZZZ1234F1Z5")).toBeTruthy();
    expect(screen.getByText("CGST 6% + SGST 6%")).toBeTruthy();
    view.rerender(paper("classic", { bill: bill({ buyerGstin: null }) }));
    expect(screen.queryByText("Buyer GSTIN:")).toBeNull();
  });

  it("renders every template, payment, and optional block", () => {
    const view = render(paper("classic"));
    expect(screen.getByText("14 Residency Road, Bengaluru")).toBeTruthy();
    expect(screen.getByText("UPI")).toBeTruthy();

    for (const template of ["modern", "minimal", "thermal"] as const) {
      view.rerender(paper(template, { className: "sheet" }));
    }
    view.rerender(
      paper("classic", {
        bill: bill({
          tender: "udhaar",
          prescribedBy: null,
          billDiscount: undefined,
          charges: undefined,
        }),
        showLogo: true,
        logoUrl: "https://example.com/logo.png",
        showStamp: true,
        stampUrl: "https://example.com/stamp.png",
        showBank: true,
        bankLine: "HDFC 123",
        terms: "No return",
      }),
    );
    expect(screen.getByText("Udhaar")).toBeTruthy();
    expect(screen.getByText("No return")).toBeTruthy();
    expect(screen.getByText("HDFC 123")).toBeTruthy();
    fireEvent.error(screen.getByRole("img", { name: "logo" }));
    expect(screen.queryByRole("img", { name: "logo" })).toBeNull();

    view.rerender(
      paper("thermal", {
        bill: bill({ tender: "card" }),
        showLogo: true,
        logoUrl: "https://example.com/logo.png",
        showStamp: true,
        stampUrl: "https://example.com/stamp.png",
        showBank: true,
        bankLine: "HDFC 123",
        terms: "No return",
      }),
    );
    expect(screen.getByText("Card")).toBeTruthy();
    view.rerender(
      paper("thermal", {
        bill: bill({ tender: "cash", billDiscount: 0, charges: 0, payable: undefined }),
        showLogo: true,
        logoUrl: null,
        showStamp: false,
        stampUrl: "https://example.com/stamp.png",
        showBank: false,
        bankLine: "HDFC 123",
        terms: "",
      }),
    );

    view.rerender(
      paper("minimal", { bill: bill({ tender: "cash", charges: -2, payable: undefined }) }),
    );
    expect(screen.getByText("Cash")).toBeTruthy();
    view.rerender(paper("classic", { bill: bill({ tender: "upi" }) }));
    expect(screen.getByText("UPI")).toBeTruthy();
    view.rerender(paper("classic", { bill: bill({ tender: "cod" }) }));
    expect(screen.getByText("Cash on delivery")).toBeTruthy();
    view.rerender(paper("classic", { bill: bill({ tender: null }) }));
    expect(screen.getAllByText("Cash").length).toBeGreaterThan(0);
  });

  it("hides a zero MRP saving and prints the biller once", () => {
    const view = render(
      paper("classic", {
        bill: bill({
          billedBy: "Neha Shah",
          billDiscount: 0,
          charges: 0,
          payable: 40,
          lines: [line({ mrp: 20, price: 20 })],
        }),
      }),
    );
    expect(screen.queryByText(/You saved/)).toBeNull();
    expect(screen.getByText("Neha Shah")).toBeTruthy();
    expect(screen.queryByText("Owner")).toBeNull();
    expect(screen.queryByText("Asha")).toBeNull();

    view.rerender(
      paper("thermal", {
        bill: bill({
          billedBy: "Neha Shah",
          billDiscount: 0,
          charges: 0,
          payable: 40,
          lines: [line({ mrp: 20, price: 20 })],
        }),
      }),
    );
    expect(screen.queryByText(/You saved/)).toBeNull();
    expect(screen.getAllByText("Neha Shah")).toHaveLength(1);

    view.rerender(paper("classic", { bill: bill({ billedBy: "  " }) }));
    expect(screen.getByText("Asha")).toBeTruthy();
    expect(screen.getAllByText(/You saved/).length).toBeGreaterThan(0);

    view.rerender(
      paper("classic", {
        pharmacy: { ...pharmacy, pharmacistName: "" },
        bill: bill({ billedBy: null }),
      }),
    );
    expect(screen.getByText("Owner")).toBeTruthy();
    view.rerender(
      paper("classic", {
        pharmacy: { ...pharmacy, pharmacistName: null },
        bill: bill({ billedBy: null }),
      }),
    );
    expect(screen.getByText("Owner")).toBeTruthy();
  });
});
