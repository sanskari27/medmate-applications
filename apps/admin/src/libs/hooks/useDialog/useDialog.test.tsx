import { act, fireEvent, render, screen } from "@testing-library/react";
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

function box(partial: Partial<DOMRect>) {
  return {
    left: 10,
    right: 20,
    top: 10,
    bottom: 20,
    width: 10,
    height: 10,
    x: 10,
    y: 10,
    toJSON() {
      return {};
    },
    ...partial,
  } as DOMRect;
}

afterEach(() => {
  vi.useRealTimers();
});

describe("useModalDialog", () => {
  it("opens the dialog, ignores an inside press, and closes from an outside press", async () => {
    const proto = window.HTMLDialogElement?.prototype;
    if (proto && "closedBy" in proto) delete proto.closedBy;
    const showModal = vi.fn();
    if (proto) proto.showModal = showModal;
    const onClose = vi.fn();
    vi.useFakeTimers();
    const view = render(<Harness onClose={onClose} />);
    const dialog = document.querySelector("dialog");
    expect(dialog).toBeTruthy();
    dialog!.getBoundingClientRect = () => box({});
    dialog!.close = vi.fn(() => {
      dialog!.dispatchEvent(new Event("close"));
    });

    await act(async () => {
      await vi.runAllTimersAsync();
    });
    if (proto) expect(showModal).toHaveBeenCalled();
    else expect(dialog!.hasAttribute("open")).toBe(true);

    fireEvent.pointerDown(dialog!, { clientX: 15, clientY: 15 });
    fireEvent.pointerUp(dialog!, { clientX: 0, clientY: 15 });
    expect(dialog!.close).not.toHaveBeenCalled();

    fireEvent.pointerDown(dialog!, { clientX: 0, clientY: 15 });
    fireEvent.pointerUp(dialog!, { clientX: 15, clientY: 15 });
    expect(dialog!.close).not.toHaveBeenCalled();

    fireEvent.pointerDown(dialog!, { clientX: 30, clientY: 0 });
    fireEvent.pointerUp(dialog!, { clientX: 30, clientY: 0 });
    expect(dialog!.close).toHaveBeenCalled();
    expect(onClose).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole("button", { name: "Dismiss" }));
    expect(onClose).toHaveBeenCalledTimes(2);
    view.unmount();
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

  it("uses the default close and skips pointer tracking when closedBy exists", async () => {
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

    const proto = window.HTMLDialogElement?.prototype;
    if (proto) {
      Object.defineProperty(proto, "closedBy", { configurable: true, value: "none" });
    }
    vi.useFakeTimers();
    const view = render(<Harness onClose={vi.fn()} />);
    await act(async () => {
      await vi.runAllTimersAsync();
    });
    const dialog = document.querySelector("dialog")!;
    const original = dialog.removeEventListener.bind(dialog);
    dialog.removeEventListener = ((type: string, listener: EventListener) => {
      if (type === "close") dialog.dispatchEvent(new Event("close"));
      return original(type, listener);
    }) as typeof dialog.removeEventListener;
    view.unmount();
    if (proto && "closedBy" in proto) delete proto.closedBy;
  });
});
