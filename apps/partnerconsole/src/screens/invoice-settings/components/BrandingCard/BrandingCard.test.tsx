import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { InvoiceDraft, InvoiceFile } from "@/libs/utils/invoiceSettingsUtils/model";
import { BrandingCard } from "./BrandingCard";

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
  showStamp: false,
};

const stored: InvoiceFile = { contentType: "image/png", url: "https://example.com/logo.png" };

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("BrandingCard", () => {
  it("shows a stored logo and stamp", () => {
    const view = render(
      <BrandingCard draft={draft} logo={stored} signature={stored} onChange={vi.fn()} />,
    );
    expect(
      [...view.container.querySelectorAll("img")].map((img) => img.getAttribute("src")),
    ).toEqual(["https://example.com/logo.png", "https://example.com/logo.png"]);
  });

  it("uploads a logo and a stamp", () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:logo");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const onChange = vi.fn();
    const file = new File(["a"], "logo.png", { type: "image/png" });
    const view = render(
      <BrandingCard draft={draft} logo={null} signature={null} onChange={onChange} />,
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Upload" })[0]);
    fireEvent.click(screen.getAllByRole("button", { name: "Upload" })[1]);
    const inputs = screen.getAllByLabelText(/Brand logo|Signature/);
    fireEvent.change(inputs[0], { target: { files: [] } });
    fireEvent.change(inputs[0], { target: { files: [file] } });
    fireEvent.change(inputs[1], { target: { files: [file] } });
    expect(onChange).toHaveBeenCalledWith({ logoFile: file });
    expect(onChange).toHaveBeenCalledWith({ signatureFile: file });
    fireEvent.click(screen.getByRole("switch", { name: "Show logo on invoice" }));
    fireEvent.click(screen.getByRole("switch", { name: "Show stamp on invoice" }));
    expect(onChange).toHaveBeenCalledWith({ showLogo: false });
    expect(onChange).toHaveBeenCalledWith({ showStamp: true });

    view.rerender(
      <BrandingCard
        draft={{ ...draft, logoFile: file, signatureFile: file }}
        logo={stored}
        signature={stored}
        disabled
        onChange={onChange}
      />,
    );
    expect(view.container.querySelector("img")?.getAttribute("src")).toBe("blob:logo");
    vi.restoreAllMocks();
  });
});
