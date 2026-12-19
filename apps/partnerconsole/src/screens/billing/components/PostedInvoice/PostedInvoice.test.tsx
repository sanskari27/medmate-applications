import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import { PostedInvoice } from ".";

const posted: PostedBill = {
  number: "INV-0001",
  patientName: "Ada",
  patientPhone: "9886012345",
  prescribedBy: null,
  prescriptionNumber: null,
  tender: "cash",
  billedBy: "Neha Shah",
  soldAt: "2026-11-12T05:00:00Z",
  subtotal: "30.00",
  discount: "0.00",
  payable: "30.00",
  lines: [
    {
      productId: "med-a",
      name: "Crocin",
      composition: null,
      batchNo: "B1",
      expiry: "2027-06",
      qty: 1,
      looseQty: 3,
      looseUnitPrice: "3.00",
      mrp: "30.00",
      unitPrice: "30.00",
      gst: 12,
      offerId: null,
      offerTitle: null,
      discount: "0.00",
    },
    {
      productId: "med-b",
      name: "Salt",
      composition: null,
      batchNo: "B2",
      expiry: "2027-07",
      qty: 1,
      looseQty: 1,
      looseUnitPrice: "1.00",
      mrp: "10.00",
      unitPrice: "0.00",
      gst: 5,
      hsn: "3004",
      offerId: null,
      offerTitle: null,
      discount: "0.00",
    },
  ],
};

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
    signatory: "Authorised signatory",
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

describe("PostedInvoice", () => {
  afterEach(() => cleanup());
  it("prints, starts a new bill, and closes from the keyboard", () => {
    const onNew = vi.fn();
    const print = vi.spyOn(window, "print").mockImplementation(() => {});
    render(
      <MemoryRouter>
        <PostedInvoice
          posted={{ ...posted, extraAmount: "2.00", tender: "udhaar" }}
          settings={settings({
            showLogo: true,
            showStamp: true,
            logo: { contentType: "image/png", url: "https://example.com/logo.png" },
            signature: { contentType: "image/png", url: "https://example.com/stamp.png" },
          })}
          onNew={onNew}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(screen.getByText("1 + 3")).toBeTruthy();
    expect(screen.getByText("Neha Shah")).toBeTruthy();
    expect(screen.queryByText("Authorised signatory")).toBeNull();
    expect(screen.queryByText("Asha Rao")).toBeNull();
    expect(document.querySelector(".print-area")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print" }));
    expect(print).toHaveBeenCalled();
    const ignored = new KeyboardEvent("keydown", { key: "Enter", cancelable: true });
    window.dispatchEvent(ignored);
    expect(onNew).not.toHaveBeenCalled();
    const escape = new KeyboardEvent("keydown", { key: "Escape", cancelable: true });
    window.dispatchEvent(escape);
    expect(escape.defaultPrevented).toBe(true);
    expect(onNew).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole("button", { name: "New bill" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onNew).toHaveBeenCalledTimes(3);
    print.mockRestore();
  });

  it("falls back to the bill number when settings or artwork are missing", () => {
    const { rerender } = render(
      <MemoryRouter>
        <PostedInvoice posted={posted} settings={null} onNew={vi.fn()} />
      </MemoryRouter>,
    );
    expect(screen.getByRole("dialog", { name: "Invoice" }).textContent).toContain("INV-0001");
    expect(document.querySelector(".print-area")).toBeNull();
    rerender(
      <MemoryRouter>
        <PostedInvoice
          posted={posted}
          settings={settings({
            showLogo: true,
            showStamp: false,
            logo: null,
            signature: { contentType: "image/png", url: "https://example.com/stamp.png" },
          })}
          onNew={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(document.querySelector(".print-area")).toBeTruthy();
    rerender(
      <MemoryRouter>
        <PostedInvoice
          posted={posted}
          settings={settings({
            showLogo: false,
            showStamp: true,
            logo: { contentType: "image/png" } as InvoiceSettingsView["logo"],
            signature: null,
          })}
          onNew={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(document.querySelector(".print-area")).toBeTruthy();
    rerender(
      <MemoryRouter>
        <PostedInvoice
          posted={posted}
          settings={settings({ template: "thermal" })}
          onNew={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(document.querySelector(".print-area.mx-auto, .mx-auto.print-area")).toBeTruthy();
  });
});
