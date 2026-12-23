import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ReasonDialog } from ".";

afterEach(cleanup);

describe("ReasonDialog", () => {
  it("needs a reason, trims it, and shows the server message", () => {
    const onConfirm = vi.fn();
    const onClose = vi.fn();
    const props = {
      title: "Void expense",
      body: "It stays in the list.",
      action: "Void",
      saving: false,
      error: null,
      onClose,
      onConfirm,
    };
    const view = render(<ReasonDialog {...props} />);
    const confirm = screen.getByRole("button", { name: "Void" }) as HTMLButtonElement;
    fireEvent.change(screen.getByLabelText("Reason"), { target: { value: "  " } });
    expect(confirm.disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Reason"), { target: { value: " Typed twice " } });
    fireEvent.click(confirm);
    expect(onConfirm).toHaveBeenCalledWith("Typed twice");
    view.rerender(<ReasonDialog {...props} saving error="This expense is already voided" />);
    expect(confirm.disabled).toBe(true);
    expect(screen.getByRole("alert").textContent).toBe("This expense is already voided");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalled();
  });
});
