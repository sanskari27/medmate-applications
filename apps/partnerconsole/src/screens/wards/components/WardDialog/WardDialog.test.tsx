import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { WardDialog } from "./WardDialog";

describe("WardDialog", () => {
  const restore: Array<() => void> = [];

  afterEach(() => {
    while (restore.length) restore.pop()?.();
    cleanup();
  });

  it("opens with showModal and closes from the backdrop, cancel, and the button", () => {
    const proto = HTMLDialogElement.prototype;
    const previousShow = proto.showModal;
    const previousClose = proto.close;
    proto.showModal = function showModal() {
      this.setAttribute("open", "");
    };
    proto.close = function close() {
      this.removeAttribute("open");
    };
    restore.push(() => {
      proto.showModal = previousShow;
      proto.close = previousClose;
    });
    const onClose = vi.fn();
    const view = render(
      <WardDialog
        title="Admit patient"
        subtitle="UHID-1"
        error="Bed taken"
        onClose={onClose}
        footer={<button type="button">Done</button>}
      >
        <p>Body</p>
      </WardDialog>,
    );
    const dialog = screen.getByRole("dialog", { name: "Admit patient" });
    expect(screen.getByText("UHID-1")).toBeTruthy();
    expect(screen.getByText("Bed taken")).toBeTruthy();
    fireEvent.click(screen.getByRole("heading", { name: "Admit patient" }));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(dialog);
    fireEvent(dialog, new Event("cancel", { cancelable: true }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(3);
    view.unmount();
  });

  it("returns early when the dialog is already open", () => {
    const proto = HTMLDialogElement.prototype;
    const previous = Object.getOwnPropertyDescriptor(proto, "open");
    Object.defineProperty(proto, "open", { configurable: true, get: () => true });
    restore.push(() => {
      if (previous) Object.defineProperty(proto, "open", previous);
    });
    render(
      <WardDialog title="Plain" wide flush onClose={vi.fn()}>
        <p>Only body</p>
      </WardDialog>,
    );
    expect(screen.getByText("Only body", { hidden: true } as never)).toBeTruthy();
  });

  it("paints an error in a wide dialog and falls back when showModal is missing", () => {
    const proto = HTMLDialogElement.prototype;
    const previousShow = proto.showModal;
    const previousClose = proto.close;
    // @ts-expect-error missing dialog API
    proto.showModal = undefined;
    // @ts-expect-error missing dialog API
    proto.close = undefined;
    restore.push(() => {
      proto.showModal = previousShow;
      proto.close = previousClose;
    });
    const view = render(
      <WardDialog title="Fallback" wide flush error="Closed" onClose={vi.fn()}>
        <p>Body</p>
      </WardDialog>,
    );
    const dialog = screen.getByRole("dialog", { name: "Fallback" });
    expect(dialog.hasAttribute("open")).toBe(true);
    expect(screen.getByText("Closed")).toBeTruthy();
    view.unmount();
  });
});
