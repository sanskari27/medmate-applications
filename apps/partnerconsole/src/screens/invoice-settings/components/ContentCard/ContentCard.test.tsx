import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { InvoiceDraft } from "@/libs/utils/invoiceSettingsUtils/model";
import { ContentCard } from "./ContentCard";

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

describe("ContentCard", () => {
  it("edits every content field", () => {
    const onChange = vi.fn();
    const view = render(<ContentCard draft={draft} onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("Document title"), { target: { value: "Bill" } });
    fireEvent.change(screen.getByLabelText("Invoice number prefix"), { target: { value: "RX" } });
    fireEvent.change(screen.getByLabelText("Signatory label"), { target: { value: "Cashier" } });
    fireEvent.change(screen.getByLabelText("Bank details line"), { target: { value: "HDFC" } });
    fireEvent.change(screen.getByLabelText("Terms & conditions"), { target: { value: "None" } });
    fireEvent.click(screen.getByRole("switch", { name: "Print bank details" }));
    expect(onChange).toHaveBeenCalledWith({ title: "Bill" });
    expect(onChange).toHaveBeenCalledWith({ prefix: "RX" });
    expect((screen.getByLabelText("Invoice number prefix") as HTMLInputElement).maxLength).toBe(10);
    expect(onChange).toHaveBeenCalledWith({ signatory: "Cashier" });
    expect(onChange).toHaveBeenCalledWith({ bankLine: "HDFC" });
    expect(onChange).toHaveBeenCalledWith({ terms: "None" });
    expect(onChange).toHaveBeenCalledWith({ showBank: true });

    view.rerender(
      <ContentCard draft={{ ...draft, showBank: true }} disabled onChange={onChange} />,
    );
    expect((screen.getByLabelText("Document title") as HTMLInputElement).disabled).toBe(true);
  });
});
