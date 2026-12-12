import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { TicketDialog } from "./TicketDialog";

describe("TicketDialog", () => {
  it("submits the category and details", () => {
    const onClose = vi.fn();
    const onSubmit = vi.fn();
    render(<TicketDialog onClose={onClose} onSubmit={onSubmit} />);
    fireEvent.change(screen.getByPlaceholderText("Briefly describe the issue"), {
      target: { value: "  Printer  " },
    });
    fireEvent.change(screen.getByLabelText("Category"), { target: { value: "Payments" } });
    fireEvent.change(screen.getByLabelText("Details"), { target: { value: "It jammed" } });
    fireEvent.click(screen.getByRole("button", { name: "Submit ticket" }));
    expect(onSubmit).toHaveBeenCalledWith("Printer", "Payments", "It jammed");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalledOnce();
  });
});
