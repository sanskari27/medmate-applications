import { useEffect, useRef, useState } from "react";
import { Button, ConfirmDialog } from "@medmate/ui";

const LEAVES = "a[href]:not([download], [target=_blank]), [data-slot=app-sidebar] button";

/**
 * Asks before something is lost that is only on this page: on a press on a link or a sidebar
 * button, and on a reload or a closed tab. Up to three answers, so it is not an `ActionDialog`.
 * shortcut: the Back button of the browser is not asked, use `useBlocker` with a data router.
 */
export function LeaveGuard({
  dirty,
  title,
  body,
  busy = false,
  onSave,
}: {
  dirty: boolean;
  title: string;
  body: string;
  busy?: boolean;
  /** Offers to save first. Answers false when the save failed, so the person stays. */
  onSave?: () => Promise<boolean>;
}) {
  const [leaveOpen, setLeaveOpen] = useState(false);
  const skipLeave = useRef(false);
  const pending = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!dirty) return;
    function onLeave(event: BeforeUnloadEvent) {
      event.preventDefault();
      event.returnValue = "";
    }
    function onClick(event: MouseEvent) {
      // With a modifier key the link opens elsewhere, and this page stays.
      if (skipLeave.current || event.metaKey || event.ctrlKey || event.shiftKey) return;
      const target = event.target;
      if (!(target instanceof Element)) return;
      const control = target.closest(LEAVES);
      if (!(control instanceof HTMLElement) || control.closest("[data-slot=modal-overlay]")) return;
      event.preventDefault();
      event.stopPropagation();
      pending.current = control;
      setLeaveOpen(true);
    }
    window.addEventListener("beforeunload", onLeave);
    document.addEventListener("click", onClick, true);
    return () => {
      window.removeEventListener("beforeunload", onLeave);
      document.removeEventListener("click", onClick, true);
    };
  }, [dirty]);

  function leave() {
    const control = pending.current;
    setLeaveOpen(false);
    skipLeave.current = true;
    control?.click();
    skipLeave.current = false;
    pending.current = null;
  }

  if (!leaveOpen) return null;
  return (
    <ConfirmDialog
      title={title}
      body={body}
      tone="caution"
      busy={busy}
      onClose={() => setLeaveOpen(false)}
    >
      <Button type="button" variant="line" onClick={() => setLeaveOpen(false)}>
        Stay
      </Button>
      <Button type="button" variant="line" onClick={leave}>
        Leave
      </Button>
      {onSave ? (
        <Button
          type="button"
          disabled={busy}
          onClick={() => {
            void onSave().then((ok) => {
              if (ok) leave();
            });
          }}
        >
          Save
        </Button>
      ) : null}
    </ConfirmDialog>
  );
}
