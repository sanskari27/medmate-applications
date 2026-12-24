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

  it("takes the focus, keeps it, and gives it back", () => {
    render(<button type="button">Open</button>);
    const opener = screen.getByRole("button", { name: "Open" });
    opener.focus();
    const view = render(
      <ConfirmDialog title="Cancel this order?" body="It cannot be undone." onClose={vi.fn()}>
        <button type="button">Go back</button>
        <button type="button">Cancel order</button>
      </ConfirmDialog>,
    );
    const dialog = screen.getByRole("dialog");
    const first = screen.getByRole("button", { name: "Go back" });
    const last = screen.getByRole("button", { name: "Cancel order" });
    expect(document.activeElement).toBe(dialog);

    fireEvent.keyDown(dialog, { key: "Tab", shiftKey: true });
    expect(document.activeElement).toBe(last);
    fireEvent.keyDown(last, { key: "a" });
    fireEvent.keyDown(last, { key: "Tab" });
    expect(document.activeElement).toBe(first);
    // Between the edges the browser moves the focus.
    expect(fireEvent.keyDown(first, { key: "Tab" })).toBe(true);
    fireEvent.keyDown(first, { key: "Tab", shiftKey: true });
    expect(document.activeElement).toBe(last);

    view.unmount();
    expect(document.activeElement).toBe(opener);
  });

  it("keeps the focus when it has no button, and leaves a field with autoFocus alone", () => {
    const empty = render(<ConfirmDialog title="Wait" body="Working." onClose={vi.fn()} />);
    const dialog = screen.getByRole("dialog");
    expect(fireEvent.keyDown(dialog, { key: "Tab" })).toBe(false);
    expect(document.activeElement).toBe(dialog);
    empty.unmount();

    render(
      <ConfirmDialog title="Reason" body="Say why." onClose={vi.fn()}>
        <input aria-label="Reason" autoFocus />
      </ConfirmDialog>,
    );
    expect(document.activeElement).toBe(screen.getByRole("textbox"));
  });

  it("keeps the focus when its pressed button is disabled while it works", () => {
    const dialog = (busy: boolean) => (
      <ConfirmDialog title="Save this list?" body="It has changes." busy={busy} onClose={vi.fn()}>
        <button type="button" disabled={busy}>
          Save
        </button>
      </ConfirmDialog>
    );
    const view = render(dialog(false));
    screen.getByRole("button", { name: "Save" }).focus();
    view.rerender(dialog(true));
    expect(document.activeElement).toBe(screen.getByRole("dialog"));
    view.rerender(dialog(false));
    expect(document.activeElement).toBe(screen.getByRole("dialog"));
  });
});
