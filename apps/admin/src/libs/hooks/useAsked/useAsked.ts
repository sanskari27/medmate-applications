import { useState } from "react";
import { argKey } from "@/libs/types/asyncState";

const CHANGED = "This changed while the question was open, so check it again.";

/**
 * The open dialog of a page, for example "approve" or the row to pay. A page can load its record
 * again under an open dialog: after a refused action, every 30 seconds, or when the connection is
 * back. A press would then decide about something that nobody checked.
 *
 * `seen` names what the person decides about. When it changes, the dialog closes with everything
 * typed in it, and `problem` says so on the page. While the action runs, the dialog stays.
 */
export function useAsked<T>(
  action: { busy: boolean; error: string | null; clear: () => void },
  seen: (value: T) => unknown,
) {
  const [open, setOpen] = useState<{ value: T; seen: string } | null>(null);
  const [moved, setMoved] = useState(false);
  if (open && !action.busy && argKey(seen(open.value)) !== open.seen) {
    setOpen(null);
    setMoved(true);
  }

  return {
    asked: open ? open.value : null,
    ask(value: T) {
      action.clear();
      setMoved(false);
      setOpen({ value, seen: argKey(seen(value)) });
    },
    close() {
      setMoved(false);
      setOpen(null);
    },
    /** The dialog closed by itself, and nobody was asked again since. */
    moved,
    /** For the page: why the last action failed, or that the dialog closed by itself. */
    problem: open ? null : (action.error ?? (moved ? CHANGED : null)),
  };
}
