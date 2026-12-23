import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { ProfileDocument, ProfileForm } from "@/libs/utils/profileUtils/model";
import { TaxCard } from "./TaxCard";

function draft(patch: Partial<ProfileForm> = {}): ProfileForm {
  return {
    name: "",
    tagline: "",
    email: "",
    address: "",
    city: "",
    state: "",
    pincode: "",
    latitude: null,
    longitude: null,
    businessTypes: [],
    industry: "",
    registrationType: "",
    pharmacyType: "pharmacy",
    gstin: "29abc",
    pan: "abcde",
    drugLicenceNo: "",
    fssaiNo: "",
    tradeLicenceNo: "",
    enableTds: false,
    enableTcs: true,
    eInvoicing: false,
    pharmacistName: "",
    extraDetails: [],
    openingHours: [],
    includeOpeningHours: false,
    removeLogo: false,
    removeBanner: false,
    files: {},
    ...patch,
  };
}

const extras = {
  terms: "Goods once sold",
  invoicePrefix: "CARE",
  features: {
    acceptOnlineOrders: true,
    selfOrderKiosk: false,
    looseSelling: true,
    lowStockAlerts: false,
  },
};

describe("TaxCard", () => {
  it("uppercases tax ids, toggles the flags, and attaches a certificate", () => {
    const onChange = vi.fn();
    const documents: ProfileDocument[] = [
      { slot: "gst", contentType: "application/pdf", url: "https://example.com/gst.pdf" },
      {
        slot: "pharmacist-certificate",
        contentType: "image/png",
        url: "https://example.com/cert.png",
      },
      { slot: "signature", contentType: "image/png", url: "https://example.com/sign.png" },
    ];
    const view = render(
      <TaxCard draft={draft()} documents={documents} onChange={onChange} {...extras} />,
    );
    expect((screen.getByLabelText("Invoice number prefix") as HTMLInputElement).value).toBe("CARE");
    expect((screen.getByLabelText("Terms & Conditions") as HTMLTextAreaElement).value).toBe(
      "Goods once sold",
    );
    expect(screen.getByText(/Online orders On/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("GSTIN *"), { target: { value: "29abd" } });
    expect(onChange).toHaveBeenCalledWith({ gstin: "29ABD" });
    fireEvent.change(screen.getByLabelText("PAN Number"), { target: { value: "abcdf" } });
    expect(onChange).toHaveBeenCalledWith({ pan: "ABCDF" });
    fireEvent.change(screen.getByLabelText("Drug Licence No. (D.L.)"), {
      target: { value: "dl-1" },
    });
    expect(onChange).toHaveBeenCalledWith({ drugLicenceNo: "dl-1" });
    fireEvent.click(screen.getByRole("switch", { name: /Enable e-Invoicing/ }));
    fireEvent.click(screen.getByRole("switch", { name: "Enable TDS" }));
    fireEvent.click(screen.getByRole("switch", { name: "Enable TCS" }));
    expect(onChange).toHaveBeenCalledWith({ eInvoicing: true });
    expect(onChange).toHaveBeenCalledWith({ enableTds: true });
    expect(onChange).toHaveBeenCalledWith({ enableTcs: false });
    fireEvent.change(screen.getByLabelText("Registered pharmacist (on invoice)"), {
      target: { value: "Asha" },
    });
    const file = new File(["x"], "cert.png", { type: "image/png" });
    for (const input of view.container.querySelectorAll("input[type='file']")) {
      fireEvent.change(input, { target: { files: [file] } });
    }
    expect(onChange).toHaveBeenCalledWith({ files: { "pharmacist-certificate": file } });

    view.rerender(
      <TaxCard
        draft={draft({ files: { gst: file, pan: undefined } })}
        documents={[]}
        onChange={onChange}
        {...extras}
      />,
    );
    expect(screen.getByLabelText("GSTIN *")).toBeTruthy();
    expect(screen.getByText("Enter a 15-character GSTIN, such as 29ABCDE1234F1Z5.")).toBeTruthy();
    expect(screen.getByText("Enter a 10-character PAN, such as ABCDE1234F.")).toBeTruthy();

    view.rerender(
      <TaxCard
        draft={draft({ gstin: "29ABCDE1234F1Z5", pan: "ABCDE1234F" })}
        documents={[]}
        onChange={onChange}
        {...extras}
      />,
    );
    expect(screen.queryByText("Enter a 15-character GSTIN, such as 29ABCDE1234F1Z5.")).toBeNull();
    expect(screen.queryByText("Enter a 10-character PAN, such as ABCDE1234F.")).toBeNull();
  });
});
