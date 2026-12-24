import { createContext, useContext, useEffect, useLayoutEffect, useRef } from "react";

const DialogClose = createContext<() => void>(() => {});

export function useDialogClose() {
  return useContext(DialogClose);
}

export { DialogClose };

/** The browser drops the focus when a dialog leaves the page while it is open. */
function returnFocus(opener: Element | null) {
  if (document.activeElement !== document.body) return;
  if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
  // The action can remove or disable its own button. Then the page itself gets the focus.
  if (document.activeElement === document.body) document.getElementById("content")?.focus();
}

export function useModalDialog(
  onClose: () => void,
  /** Nothing closes the dialog, because a request is on its way. */
  locked = false,
) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;
  const lockedRef = useRef(locked);
  lockedRef.current = locked;

  useLayoutEffect(() => {
    const opener = document.activeElement;
    return () => void window.setTimeout(() => returnFocus(opener), 0);
  }, []);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    const node: HTMLDialogElement = dialog;
    let active = true;

    function onDialogClose() {
      if (active) onCloseRef.current();
    }
    function onCancel(event: Event) {
      if (lockedRef.current) event.preventDefault();
    }

    node.addEventListener("close", onDialogClose);
    node.addEventListener("cancel", onCancel);
    const openDialog = window.setTimeout(() => {
      if (!active || node.open) return;
      node.setAttribute("closedby", "closerequest");
      try {
        node.showModal();
      } catch {
        node.setAttribute("open", "");
      }
    }, 0);

    return () => {
      active = false;
      window.clearTimeout(openDialog);
      node.removeEventListener("close", onDialogClose);
      node.removeEventListener("cancel", onCancel);
    };
  }, []);

  return dialogRef;
}
