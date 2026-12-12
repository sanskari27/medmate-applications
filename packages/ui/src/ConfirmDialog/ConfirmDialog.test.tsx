import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ConfirmDialog } from "./ConfirmDialog";

describe("ConfirmDialog", () => {
  it("shows the title, sentence, and confirm, and dismisses from cancel or the overlay", () => {
    const onClose = vi.fn();
    render(
      <ConfirmDialog title="Block this account?" body="The owner is restricted." onClose={onClose}>
        <button type="button" onClick={onClose}>
          Cancel
        </button>
        <button type="button">Block account</button>
      </ConfirmDialog>,
    );

    expect(screen.getByRole("dialog", { name: "Block this account?" })).toBeTruthy();
    expect(screen.getByText("The owner is restricted.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Block account" })).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(document.querySelector("[data-slot=modal-overlay]") as Element);
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it("closes on escape, stays while busy, and shows each tone", () => {
    const onClose = vi.fn();
    const view = render(
      <ConfirmDialog title="Saved" body="The note is stored." tone="positive" onClose={onClose} />,
    );
    fireEvent.keyDown(document, { key: "Enter" });
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.keyDown(document, { key: "Escape" });
    expect(onClose).toHaveBeenCalledTimes(1);
    view.unmount();

    const busyClose = vi.fn();
    const busy = render(
      <ConfirmDialog
        title="Working"
        body="Wait."
        tone="info"
        busy
        error="Try again."
        onClose={busyClose}
      />,
    );
    expect(screen.getByText("Try again.")).toBeTruthy();
    fireEvent.keyDown(document, { key: "Escape" });
    fireEvent.click(document.querySelector("[data-slot=modal-overlay]") as Element);
    expect(busyClose).not.toHaveBeenCalled();
    busy.unmount();

    render(
      <ConfirmDialog title="Edit the note?" body="Change it." tone="caution" onClose={vi.fn()} />,
    );
    expect(screen.getByRole("dialog", { name: "Edit the note?" })).toBeTruthy();
  });
});
