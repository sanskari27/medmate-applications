import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Modal } from "./Modal";

describe("Modal", () => {
  it("labels the dialog", () => {
    render(
      <Modal label="Add expense" onClose={() => undefined}>
        Amount
      </Modal>,
    );
    expect(screen.getByRole("dialog", { name: "Add expense" }).textContent).toContain("Amount");
  });

  it("closes from the backdrop and keeps clicks inside", () => {
    const onClose = vi.fn();
    render(
      <Modal label="Add expense" onClose={onClose} closeOnBackdrop>
        Amount
      </Modal>,
    );
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    const overlay = screen.getByRole("dialog").parentElement;
    if (!overlay) throw new Error("missing overlay");
    fireEvent.click(overlay);
    expect(onClose).toHaveBeenCalledOnce();
  });
});
