import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { DialogClose, useDialogClose, useModalDialog } from "./useDialog";

function Closer() {
  const close = useDialogClose();
  return (
    <button type="button" onClick={() => close()}>
      Dismiss
    </button>
  );
}

function Harness({ onClose }: { onClose: () => void }) {
  const ref = useModalDialog(onClose);
  return (
    <DialogClose.Provider value={onClose}>
      <dialog ref={ref} />
      <Closer />
    </DialogClose.Provider>
  );
}

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("useModalDialog", () => {
  it("opens the dialog, and only Escape or a button closes it", async () => {
    const proto = window.HTMLDialogElement.prototype;
    const showModal = vi.fn();
    proto.showModal = showModal;
    const onClose = vi.fn();
    vi.useFakeTimers();
    render(<Harness onClose={onClose} />);
    const dialog = document.querySelector("dialog")!;
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    expect(showModal).toHaveBeenCalled();
    // "closerequest": a press outside would lose typed text.
    expect(dialog.getAttribute("closedby")).toBe("closerequest");
    fireEvent.pointerDown(dialog, { clientX: 0, clientY: 0 });
    fireEvent.pointerUp(dialog, { clientX: 0, clientY: 0 });
    expect(onClose).not.toHaveBeenCalled();
    dialog.dispatchEvent(new Event("close"));
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole("button", { name: "Dismiss" }));
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it("skips showModal when the dialog is already open", async () => {
    const proto = window.HTMLDialogElement?.prototype;
    const showModal = vi.fn();
    if (proto) proto.showModal = showModal;
    vi.useFakeTimers();
    const view = render(<Harness onClose={vi.fn()} />);
    document.querySelector("dialog")!.setAttribute("open", "");
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    if (proto) expect(showModal).not.toHaveBeenCalled();
    view.unmount();
  });

  it("marks the dialog open when showModal throws", async () => {
    const proto = window.HTMLDialogElement?.prototype;
    if (proto) {
      proto.showModal = () => {
        throw new Error("unsupported");
      };
    }
    vi.useFakeTimers();
    render(<Harness onClose={vi.fn()} />);
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    expect(document.querySelector("dialog")?.hasAttribute("open")).toBe(true);
  });

  it("gives the focus back to its button, or to the page when the button is gone", async () => {
    vi.useFakeTimers();
    const opener = document.body.appendChild(document.createElement("button"));
    const page = document.body.appendChild(document.createElement("main"));
    page.id = "content";
    page.tabIndex = -1;
    opener.focus();
    const before = render(<Harness onClose={vi.fn()} />);
    screen.getByRole("button", { name: "Dismiss" }).focus();
    before.unmount();
    await vi.runAllTimersAsync();
    expect(document.activeElement).toBe(opener);

    const first = render(<Harness onClose={vi.fn()} />);
    const cancel = new Event("cancel", { cancelable: true });
    document.querySelector("dialog")!.dispatchEvent(cancel);
    expect(cancel.defaultPrevented).toBe(false);
    opener.remove();
    first.unmount();
    await vi.runAllTimersAsync();
    expect(document.activeElement).toBe(page);

    page.remove();
    render(<Harness onClose={vi.fn()} />).unmount();
    await vi.runAllTimersAsync();
    expect(document.activeElement).toBe(document.body);
  });

  it("does nothing when the hook is not attached to a dialog", async () => {
    function Bare() {
      useModalDialog(vi.fn());
      return null;
    }
    vi.useFakeTimers();
    const view = render(<Bare />);
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    view.unmount();
  });

  it("ignores a close event after the dialog unmounts", async () => {
    const proto = window.HTMLDialogElement.prototype;
    const original = proto.addEventListener;
    const saved: { close: EventListener | null } = { close: null };
    proto.addEventListener = function (
      type: string,
      listener: EventListenerOrEventListenerObject,
      options?: boolean | AddEventListenerOptions,
    ) {
      if (type === "close" && typeof listener === "function") saved.close = listener;
      return original.call(this, type, listener, options);
    };
    vi.useFakeTimers();
    const view = render(<Harness onClose={vi.fn()} />);
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    view.unmount();
    saved.close?.(new Event("close"));
    proto.addEventListener = original;
  });

  it("uses the default close outside a dialog, and hears no close while it leaves", async () => {
    function BareClose() {
      const close = useDialogClose();
      return (
        <button type="button" onClick={() => close()}>
          Bare
        </button>
      );
    }
    render(<BareClose />);
    fireEvent.click(screen.getByRole("button", { name: "Bare" }));

    const onClose = vi.fn();
    const view = render(<Harness onClose={onClose} />);
    const dialog = document.querySelector("dialog")!;
    const original = dialog.removeEventListener.bind(dialog);
    dialog.removeEventListener = ((type: string, listener: EventListener) => {
      if (type === "close") dialog.dispatchEvent(new Event("close"));
      return original(type, listener);
    }) as typeof dialog.removeEventListener;
    view.unmount();
    expect(onClose).not.toHaveBeenCalled();
  });
});
