import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { InvoiceDraft, InvoicePharmacy } from "@/libs/utils/invoiceSettingsUtils/model";
import { InvoicePreview } from "./InvoicePreview";

const draft: InvoiceDraft = {
  template: "classic",
  accent: "#1B3D29",
  title: "TAX INVOICE",
  prefix: "CARE",
  signatory: "Owner",
  bankLine: "",
  showBank: false,
  terms: "",
  showLogo: true,
  showStamp: true,
};

const pharmacy: InvoicePharmacy = {
  name: "Care",
  address: "Road",
  phone: "9886012345",
  email: "a@b.c",
  gstin: "29ABCDE1234F1Z5",
  drugLicenceNo: "DL",
  pharmacistName: "Asha",
};

describe("InvoicePreview", () => {
  it("prints a sample and prefers a picked file over the stored image", () => {
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:invoice");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const file = new File(["a"], "logo.png", { type: "image/png" });
    const view = render(
      <InvoicePreview
        draft={{ ...draft, logoFile: file }}
        logo={{ contentType: "image/png", url: "https://example.com/logo.png" }}
        signature={null}
        pharmacy={pharmacy}
      />,
    );
    expect(screen.getByRole("img", { name: "logo" }).getAttribute("src")).toBe("blob:invoice");
    fireEvent.click(screen.getByRole("button", { name: "Print sample" }));
    expect(print).toHaveBeenCalledOnce();

    view.rerender(
      <InvoicePreview
        draft={{ ...draft, template: "thermal" }}
        logo={null}
        signature={{ contentType: "image/png", url: "https://example.com/stamp.png" }}
        pharmacy={pharmacy}
      />,
    );
    expect(document.querySelector("[data-template='thermal']")).toBeTruthy();
    expect(document.querySelector("img[src='https://example.com/stamp.png']")).toBeTruthy();
    vi.restoreAllMocks();
  });
});
