import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { INVOICE_ACCENTS, type InvoiceDraft } from "@/libs/utils/invoiceSettingsUtils/model";
import { TemplateCard } from "./TemplateCard";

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

describe("TemplateCard", () => {
  it("picks a template and a custom colour", () => {
    const onChange = vi.fn();
    const view = render(<TemplateCard draft={draft} onChange={onChange} />);
    fireEvent.click(screen.getByRole("button", { name: /Thermal/ }));
    fireEvent.click(screen.getByRole("button", { name: /Modern/ }));
    fireEvent.click(screen.getByRole("button", { name: /Minimal/ }));
    fireEvent.click(screen.getByRole("button", { name: INVOICE_ACCENTS[0] }));
    fireEvent.change(screen.getByLabelText("Custom colour"), { target: { value: "#abcdef" } });
    expect(onChange).toHaveBeenCalledWith({ template: "thermal" });
    expect(onChange).toHaveBeenCalledWith({ accent: "#abcdef" });

    view.rerender(
      <TemplateCard draft={{ ...draft, accent: "green" }} disabled onChange={onChange} />,
    );
    expect((screen.getByLabelText("Custom colour") as HTMLInputElement).value).toBe("#1b3d29");
  });
});
