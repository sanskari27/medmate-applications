import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { useDialogClose } from "@/libs/hooks/useDialog";
import { ModalDialog } from "./ModalDialog";

function Closer() {
  const close = useDialogClose();
  return (
    <button type="button" onClick={() => close()}>
      Close
    </button>
  );
}

afterEach(() => {
  cleanup();
});

describe("ModalDialog", () => {
  it("renders the dialog title", async () => {
    render(
      <ModalDialog title="Edit row" titleId="edit-row" onClose={() => {}}>
        <p>Row fields</p>
      </ModalDialog>,
    );
    expect(await screen.findByRole("heading", { name: "Edit row" })).toBeTruthy();
  });

  it("closes through the dialog element and falls back when close is missing", () => {
    const onClose = vi.fn();
    render(
      <ModalDialog title="Edit row" titleId="edit-row" onClose={onClose}>
        <Closer />
      </ModalDialog>,
    );
    const dialog = document
      .querySelectorAll("dialog")
      .item(document.querySelectorAll("dialog").length - 1);
    const button = dialog.querySelector("button")!;
    const close = vi.fn();
    dialog.close = close;
    Object.defineProperty(dialog, "open", { configurable: true, get: () => true });
    fireEvent.click(button);
    expect(close).toHaveBeenCalled();
    expect(onClose).toHaveBeenCalled();

    onClose.mockClear();
    Object.defineProperty(dialog, "open", { configurable: true, get: () => false });
    fireEvent.click(button);
    expect(onClose).not.toHaveBeenCalled();

    delete (dialog as { close?: () => void }).close;
    fireEvent.click(button);
    expect(onClose).toHaveBeenCalled();
  });
});
