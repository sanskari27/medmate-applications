import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ExpenseDialog } from "./ExpenseDialog";

describe("ExpenseDialog", () => {
  it("records a taxed expense and shows a save error", () => {
    const onClose = vi.fn();
    const onSave = vi.fn();
    const view = render(
      <ExpenseDialog
        today="2026-12-12"
        categories={[]}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Create expense" }));
    expect(onSave).not.toHaveBeenCalled();
    expect(screen.getByText("Enter who was paid, such as the vendor or landlord.")).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Create expense" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Date"), { target: { value: "2026-12-01" } });
    fireEvent.change(screen.getByLabelText("Paid to (party)"), { target: { value: "Landlord" } });
    fireEvent.change(screen.getByLabelText("Category"), { target: { value: "Miscellaneous" } });
    fireEvent.change(screen.getByLabelText("Or a new category"), { target: { value: "Tea" } });
    expect(
      [...(screen.getByLabelText("Payment mode") as HTMLSelectElement).options].map(
        (option) => option.value,
      ),
    ).toEqual(["cash", "upi", "card"]);
    fireEvent.change(screen.getByLabelText("Payment mode"), { target: { value: "upi" } });
    fireEvent.change(screen.getByLabelText("Amount ₹ (incl. GST)"), { target: { value: "118" } });
    fireEvent.change(screen.getByLabelText("GST %"), { target: { value: "18" } });
    fireEvent.change(screen.getByLabelText("Note (optional)"), { target: { value: "Rent" } });
    expect(screen.getByText(/Taxable/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Create expense" }));
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining({
        party: "Landlord",
        customCategory: "Tea",
        gst: 18,
        paymentMode: "upi",
      }),
      expect.any(String),
    );
    fireEvent.click(screen.getByRole("button", { name: "Create expense" }));
    expect(onSave.mock.calls[1][1]).toBe(onSave.mock.calls[0][1]);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalledTimes(2);

    view.rerender(
      <ExpenseDialog
        today="2026-12-12"
        categories={["Rent Expense"]}
        saving
        error="Could not record the expense"
        onClose={onClose}
        onSave={onSave}
      />,
    );
    expect(screen.getByText("Could not record the expense")).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Create expense" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });
});
