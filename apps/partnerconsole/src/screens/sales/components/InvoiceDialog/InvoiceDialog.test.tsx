import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import type { SaleDocument, SaleLine } from "@/libs/utils/salesUtils/model";
import { InvoiceDialog } from ".";

const pharmacy = {
  name: "Care Pharmacy",
  address: "12 Market Road",
  phone: "+919876543210",
  email: "owner@example.com",
  gstin: "29ABCDE1234F1Z5",
  drugLicenceNo: "DL-1",
  pharmacistName: "Asha Rao",
};

function settings(patch: Partial<InvoiceSettingsView> = {}): InvoiceSettingsView {
  return {
    template: "classic",
    accent: "#1B3D29",
    title: "TAX INVOICE",
    prefix: "INV-",
    signatory: "Asha",
    bankLine: "",
    showBank: false,
    terms: "",
    showLogo: false,
    showStamp: false,
    logo: null,
    signature: null,
    pharmacy,
    ...patch,
  };
}

function line(patch: Partial<SaleLine> = {}): SaleLine {
  return {
    position: 0,
    productId: "med-a",
    name: "Crocin",
    composition: "Paracetamol",
    batchNo: "B1",
    expiry: "2027-06",
    qty: 2,
    returnedQty: 0,
    mrp: "30.00",
    unitPrice: "24.00",
    gst: 12,
    hsn: "3004",
    amount: "48.00",
    ...patch,
  };
}

function sale(patch: Partial<SaleDocument> = {}): SaleDocument {
  return {
    number: "INV-1",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: "Rao",
    prescriptionNumber: "RX-1",
    tender: "cash",
    billedBy: "Neha Shah",
    channel: "counter",
    soldAt: "2026-11-12T05:00:00Z",
    subtotal: "90.00",
    discount: "18.00",
    fee: "0.00",
    payable: "72.00",
    extraType: "flat",
    extraValue: "2.00",
    extraAmount: "2.00",
    lines: [
      line(),
      line({
        position: 1,
        productId: null,
        name: "Loose",
        hsn: null,
        mrp: null,
        unitPrice: null,
        gst: null,
        returnedQty: null,
      }),
    ],
    ...patch,
  };
}

describe("InvoiceDialog", () => {
  it("prints the buyer GSTIN and IGST of a saved bill", () => {
    render(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale({ channel: "hospital", buyerGstin: "27ABCDE1234F1Z5", interstate: true })}
          settings={settings()}
          canReturn={false}
          onClose={vi.fn()}
          onReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("27ABCDE1234F1Z5")).toBeTruthy();
    expect(screen.getByText("IGST 12%")).toBeTruthy();
    expect(screen.queryByText(/CGST/)).toBeNull();
  });

  afterEach(() => cleanup());
  it("prints a classic invoice and returns what is still sold", () => {
    const onClose = vi.fn();
    const onReturn = vi.fn();
    const print = vi.spyOn(window, "print").mockImplementation(() => {});
    render(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale()}
          settings={settings({
            showLogo: true,
            showStamp: true,
            logo: { contentType: "image/png", url: "https://example.com/logo.png" },
            signature: { contentType: "image/png", url: "https://example.com/stamp.png" },
          })}
          canReturn
          onClose={onClose}
          onReturn={onReturn}
        />
      </MemoryRouter>,
    );
    expect(document.querySelector(".invoice-a4-frame")).toBeTruthy();
    expect(screen.getByText("Neha Shah")).toBeTruthy();
    expect(screen.queryByText("Asha")).toBeNull();
    expect(screen.getByRole("link", { name: "Crocin" }).getAttribute("href")).toBe(
      "/inventory?q=med-a",
    );
    expect(screen.getByRole("link", { name: "Loose" }).getAttribute("href")).toBe(
      "/inventory?q=Loose",
    );
    fireEvent.click(screen.getByRole("button", { name: "Return" }));
    fireEvent.click(screen.getByRole("button", { name: "Print" }));
    expect(onReturn).toHaveBeenCalled();
    expect(print).toHaveBeenCalled();
    const ignored = new KeyboardEvent("keydown", { key: "Enter", cancelable: true });
    window.dispatchEvent(ignored);
    expect(onClose).not.toHaveBeenCalled();
    const escape = new KeyboardEvent("keydown", { key: "Escape", cancelable: true });
    window.dispatchEvent(escape);
    expect(escape.defaultPrevented).toBe(true);
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(2);
    print.mockRestore();
  });

  it("uses a thermal sheet, an online adjustment, or the bare number", () => {
    const { rerender } = render(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale({
            channel: "online",
            payable: "80.00",
            extraAmount: null,
            lines: [
              line({ looseQty: 3, looseUnitPrice: "3.00", mrp: null }),
              line({ qty: 1, unitPrice: null, looseQty: 1, looseUnitPrice: "1.00" }),
            ],
          })}
          settings={settings({ template: "thermal", showLogo: true, logo: null, showStamp: false })}
          canReturn={false}
          onClose={vi.fn()}
          onReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(document.querySelector(".print-area.mx-auto, .mx-auto.print-area")).toBeTruthy();
    expect(screen.getByText(/2 \+ 3/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Return" })).toBeNull();

    rerender(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale({
            channel: "online",
            payable: "72.00",
            lines: [line({ qty: 1, returnedQty: 1 })],
          })}
          settings={settings({
            showLogo: false,
            showStamp: true,
            logo: { contentType: "image/png" } as InvoiceSettingsView["logo"],
            signature: null,
          })}
          canReturn
          onClose={vi.fn()}
          onReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.queryByRole("button", { name: "Return" })).toBeNull();

    rerender(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale()}
          settings={null}
          canReturn
          onClose={vi.fn()}
          onReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("INV-1")).toBeTruthy();
    expect(document.querySelector(".print-area")).toBeNull();
  });

  it("prices a counter bill that has no extra amount", () => {
    render(
      <MemoryRouter>
        <InvoiceDialog
          sale={sale({ extraAmount: null, lines: [line({ returnedQty: null })] })}
          settings={settings()}
          canReturn={false}
          onClose={vi.fn()}
          onReturn={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("INV-1")).toBeTruthy();
  });
});
